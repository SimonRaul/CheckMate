package com.checkmate.data.remote

import com.checkmate.config.GeminiConfig
import com.checkmate.domain.model.ScanError
import com.checkmate.domain.model.ScanResult
import com.checkmate.testing.FakeStringResolver
import com.checkmate.util.Clock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.ZoneOffset
import java.util.Base64

class GeminiReceiptParserTest {

    /** Returns queued answers in order; records every call. */
    private class FakeGeminiApi(vararg answers: () -> GenerateContentResponse) : GeminiApi {
        private val queue = ArrayDeque(answers.toList())
        val calls = mutableListOf<Pair<String, GenerateContentRequest>>()
        override suspend fun generateContent(model: String, request: GenerateContentRequest): GenerateContentResponse {
            calls += model to request
            return queue.removeFirst().invoke()
        }
    }

    private fun textResponse(text: String) = {
        GenerateContentResponse(candidates = listOf(Candidate(Content("model", listOf(Part(text = text))), "STOP")))
    }

    private fun httpError(code: Int, message: String): () -> GenerateContentResponse = {
        val body = """{"error":{"code":$code,"message":"$message","status":"X"}}"""
        throw HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))
    }

    private val receiptJson = """
        {"merchant":"Trattoria","date":"2026-11-11","currency":"RON",
         "items":[{"name":"Pizza","quantity":1,"unit_price":"40.00","total_price":"40.00"},
                  {"name":"Wine","quantity":1,"unit_price":"30.00","total_price":"30.00"}],
         "total":"70.00"}
    """.trimIndent()

    private val image = byteArrayOf(1, 2, 3, 4)

    private fun parser(api: GeminiApi, key: String = "test-key", fallback: String = "") =
        GeminiReceiptParser(api, GeminiJson, GeminiConfig(key, "gemini-test", fallback), Clock { 0L }, FakeStringResolver())
            .apply { zone = ZoneOffset.UTC }

    @Test
    fun successMapsItemsAndKeepsRawJson() = runTest {
        val api = FakeGeminiApi(textResponse(receiptJson))
        val result = parser(api).parse(image, defaultCurrency = "EUR", imagePath = "/x.jpg")

        result as ScanResult.Success
        assertEquals("Trattoria", result.draft.merchantName)
        assertEquals(listOf(4000L, 3000L), result.draft.items.map { it.totalPriceMinor })
        assertEquals("RON", result.draft.currency)
        assertEquals("/x.jpg", result.draft.imagePath)
        assertEquals(receiptJson, result.draft.ocrRawJson)
        assertTrue(result.warnings.isEmpty())
        assertEquals("gemini-test", api.calls.single().first)
    }

    @Test
    fun codeFencesAreStripped() = runTest {
        val result = parser(FakeGeminiApi(textResponse("```json\n$receiptJson\n```"))).parse(image, "RON")
        assertTrue(result is ScanResult.Success)
    }

    @Test
    fun requestCarriesImageSchemaAndNoNulls() = runTest {
        val api = FakeGeminiApi(textResponse(receiptJson))
        parser(api).parse(image, "RON")
        val request = api.calls.single().second

        val parts = request.contents.single().parts
        assertEquals("image/jpeg", parts[0].inlineData!!.mimeType)
        assertEquals(Base64.getEncoder().encodeToString(image), parts[0].inlineData!!.data)
        assertEquals(ReceiptPrompt.TEXT, parts[1].text)
        assertEquals("application/json", request.generationConfig!!.responseMimeType)
        assertEquals(0.0, request.generationConfig.temperature!!, 0.0)

        val encoded = GeminiJson.encodeToString(GenerateContentRequest.serializer(), request)
        assertFalse("nulls must be omitted", encoded.contains("null"))
        val schema = GeminiJson.parseToJsonElement(encoded).jsonObject["generationConfig"]!!.jsonObject["responseSchema"]!!
        assertEquals("OBJECT", schema.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun missingKeyFailsWithoutCallingGemini() = runTest {
        val api = FakeGeminiApi()
        val result = parser(api, key = "").parse(image, "RON")
        assertEquals(ScanResult.Failure(ScanError.MISSING_API_KEY), result)
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun invalidKeyIsReported() = runTest {
        val api = FakeGeminiApi(httpError(400, "API key not valid. Please pass a valid API key."))
        val result = parser(api).parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.INVALID_API_KEY, result.error)
        assertEquals("API key not valid. Please pass a valid API key.", result.detail)
        assertEquals(1, api.calls.size) // 4xx is not retried
    }

    @Test
    fun forbiddenIsInvalidKey() = runTest {
        val result = parser(FakeGeminiApi(httpError(403, "denied"))).parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.INVALID_API_KEY, result.error)
    }

    @Test
    fun retiredModelIsReported() = runTest {
        val gone = parser(FakeGeminiApi(httpError(404, "models/old is not found"))).parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.MODEL_UNAVAILABLE, gone.error)
        val retired = parser(FakeGeminiApi(httpError(400, "This model is no longer available to new users."))).parse(image, "RON")
        assertEquals(ScanError.MODEL_UNAVAILABLE, (retired as ScanResult.Failure).error)
    }

    @Test
    fun rateLimitIsRetriedOnceThenReported() = runTest {
        val api = FakeGeminiApi(httpError(429, "quota"), httpError(429, "quota"))
        val result = parser(api).parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.QUOTA_EXCEEDED, result.error)
        assertEquals(2, api.calls.size)
    }

    @Test
    fun serverErrorThenSuccessRecovers() = runTest {
        val api = FakeGeminiApi(httpError(503, "overloaded"), textResponse(receiptJson))
        assertTrue(parser(api).parse(image, "RON") is ScanResult.Success)
        assertEquals(2, api.calls.size)
    }

    @Test
    fun networkFailureIsOffline() = runTest {
        val api = FakeGeminiApi({ throw IOException("Unable to resolve host") })
        assertEquals(ScanError.OFFLINE, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
    }

    @Test
    fun timeoutIsRetriedAndNotReportedAsOffline() = runTest {
        val timeout: () -> GenerateContentResponse = { throw java.net.SocketTimeoutException("timeout") }
        val api = FakeGeminiApi(timeout, timeout)
        assertEquals(ScanError.TIMEOUT, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
        assertEquals(2, api.calls.size)
    }

    // ---- fallback model ---------------------------------------------------------

    @Test
    fun overloadedModelFallsBackToSecondModel() = runTest {
        val api = FakeGeminiApi(httpError(503, "high demand"), textResponse(receiptJson))
        val result = parser(api, fallback = "gemini-lite").parse(image, "RON")
        assertTrue(result is ScanResult.Success)
        assertEquals(listOf("gemini-test", "gemini-lite"), api.calls.map { it.first })
    }

    @Test
    fun timeoutFallsBackToSecondModel() = runTest {
        val api = FakeGeminiApi({ throw java.net.SocketTimeoutException("timeout") }, textResponse(receiptJson))
        assertTrue(parser(api, fallback = "gemini-lite").parse(image, "RON") is ScanResult.Success)
        assertEquals("gemini-lite", api.calls[1].first)
    }

    @Test
    fun retiredModelFallsBackToSecondModel() = runTest {
        val api = FakeGeminiApi(httpError(404, "not found"), textResponse(receiptJson))
        assertTrue(parser(api, fallback = "gemini-lite").parse(image, "RON") is ScanResult.Success)
    }

    @Test
    fun invalidKeyDoesNotTryFallback() = runTest {
        val api = FakeGeminiApi(httpError(400, "API key not valid."))
        val result = parser(api, fallback = "gemini-lite").parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.INVALID_API_KEY, result.error)
        assertEquals(1, api.calls.size)
    }

    @Test
    fun bothModelsFailingReportsTheLastError() = runTest {
        val api = FakeGeminiApi(httpError(503, "high demand"), httpError(429, "quota"))
        val result = parser(api, fallback = "gemini-lite").parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.QUOTA_EXCEEDED, result.error)
    }

    @Test
    fun retiredModelWithoutFallbackIsNotRetried() = runTest {
        val api = FakeGeminiApi(httpError(404, "not found"))
        assertEquals(ScanError.MODEL_UNAVAILABLE, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
        assertEquals(1, api.calls.size)
    }

    @Test
    fun emptyItemsIsNotAReceipt() = runTest {
        val api = FakeGeminiApi(textResponse("""{"items":[]}"""))
        assertEquals(ScanError.NOT_A_RECEIPT, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
    }

    @Test
    fun garbageAnswerIsUnreadable() = runTest {
        val api = FakeGeminiApi(textResponse("Sorry, I can't help with that."))
        assertEquals(ScanError.UNREADABLE_RESPONSE, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
    }

    @Test
    fun emptyCandidatesIsUnreadable() = runTest {
        val api = FakeGeminiApi({ GenerateContentResponse() })
        assertEquals(ScanError.UNREADABLE_RESPONSE, (parser(api).parse(image, "RON") as ScanResult.Failure).error)
    }

    @Test
    fun blockedPromptIsReported() = runTest {
        val api = FakeGeminiApi({ GenerateContentResponse(promptFeedback = PromptFeedback("SAFETY")) })
        val result = parser(api).parse(image, "RON") as ScanResult.Failure
        assertEquals(ScanError.BLOCKED, result.error)
        assertEquals("SAFETY", result.detail)
    }

    @Test
    fun responseBodyDecodesFromRealApiShape() {
        // Shape of an actual generateContent response (extra fields must be ignored).
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"{\"items\":[]}"}],"role":"model"},
              "finishReason":"STOP","index":0,"safetyRatings":[]}],
             "usageMetadata":{"promptTokenCount":10},"modelVersion":"gemini-2.5-flash"}
        """.trimIndent()
        val response = GeminiJson.decodeFromString(GenerateContentResponse.serializer(), body)
        assertEquals("""{"items":[]}""", response.firstText)
    }
}
