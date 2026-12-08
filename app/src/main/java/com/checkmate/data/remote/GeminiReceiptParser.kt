package com.checkmate.data.remote

import com.checkmate.R
import com.checkmate.config.GeminiConfig
import com.checkmate.domain.model.ScanError
import com.checkmate.domain.model.ScanResult
import com.checkmate.text.StringResolver
import com.checkmate.util.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.time.ZoneId
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends a receipt photo to Gemini and turns the answer into a [ScanResult].
 * Never throws (except cancellation): every failure maps to a [ScanError].
 */
@Singleton
class GeminiReceiptParser @Inject constructor(
    private val api: GeminiApi,
    private val json: Json,
    private val config: GeminiConfig,
    private val clock: Clock,
    /** L10N-1: names the "Tax" item in the app's language. */
    private val strings: StringResolver,
) {
    /** Visible for tests: zone used to turn the printed date into epoch millis. */
    var zone: ZoneId = ZoneId.systemDefault()

    suspend fun parse(
        jpegBytes: ByteArray,
        defaultCurrency: String,
        imagePath: String? = null,
    ): ScanResult {
        if (!config.isConfigured) return ScanResult.Failure(ScanError.MISSING_API_KEY)
        if (jpegBytes.isEmpty()) return ScanResult.Failure(ScanError.IMAGE_ERROR)

        val request = buildRequest(jpegBytes)

        // Second attempt: the fallback model if one is set, otherwise the same model after a pause.
        val attempts = listOf(config.model, config.fallbackModel.ifBlank { config.model })
        var response: GenerateContentResponse? = null
        var lastFailure: ScanResult.Failure? = null
        for ((i, model) in attempts.withIndex()) {
            if (i > 0 && model == attempts[i - 1]) delay(RETRY_DELAY_MS)
            val failure = when (val outcome = callOnce(model, request)) {
                is CallOutcome.Ok -> { response = outcome.response; break }
                is CallOutcome.Failed -> outcome.failure
            }
            lastFailure = failure
            val next = attempts.getOrNull(i + 1) ?: break
            val worthRetrying = failure.error in TRANSIENT_ERRORS &&
                !(failure.error == ScanError.MODEL_UNAVAILABLE && next == model)
            if (!worthRetrying) break
        }
        if (response == null) return checkNotNull(lastFailure)

        response.promptFeedback?.blockReason?.let { return ScanResult.Failure(ScanError.BLOCKED, it) }
        val text = response.firstText
            ?: return ScanResult.Failure(ScanError.UNREADABLE_RESPONSE, response.candidates.firstOrNull()?.finishReason)

        val raw = stripCodeFences(text)
        val ocr = try {
            json.decodeFromString(OcrReceipt.serializer(), raw)
        } catch (e: SerializationException) {
            return ScanResult.Failure(ScanError.UNREADABLE_RESPONSE, e.message)
        } catch (e: IllegalArgumentException) {
            return ScanResult.Failure(ScanError.UNREADABLE_RESPONSE, e.message)
        }

        val mapped = OcrReceiptMapper.map(
            ocr = ocr,
            defaultCurrency = defaultCurrency,
            nowMillis = clock.now(),
            taxItemName = strings.get(R.string.scan_item_tax),
            zone = zone,
            imagePath = imagePath,
            rawJson = raw,
        )
        if (mapped.draft.items.isEmpty()) return ScanResult.Failure(ScanError.NOT_A_RECEIPT)
        return ScanResult.Success(mapped.draft, mapped.warnings, mapped.notes)
    }

    fun buildRequest(jpegBytes: ByteArray) = GenerateContentRequest(
        contents = listOf(
            Content(
                role = "user",
                parts = listOf(
                    Part(inlineData = InlineData("image/jpeg", Base64.getEncoder().encodeToString(jpegBytes))),
                    Part(text = ReceiptPrompt.TEXT),
                ),
            ),
        ),
        generationConfig = GenerationConfig(
            temperature = 0.0,
            responseMimeType = "application/json",
            responseSchema = ReceiptPrompt.RESPONSE_SCHEMA,
        ),
    )

    private sealed interface CallOutcome {
        class Ok(val response: GenerateContentResponse) : CallOutcome
        class Failed(val failure: ScanResult.Failure) : CallOutcome
    }

    /** One request to one model; every exception except cancellation becomes a failure. */
    private suspend fun callOnce(model: String, request: GenerateContentRequest): CallOutcome = try {
        CallOutcome.Ok(api.generateContent(model, request))
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        val message = readErrorMessage(e)
        CallOutcome.Failed(ScanResult.Failure(mapHttpError(e.code(), message), message))
    } catch (e: InterruptedIOException) { // call/read timeout (SocketTimeoutException is a subclass)
        CallOutcome.Failed(ScanResult.Failure(ScanError.TIMEOUT, e.message))
    } catch (e: IOException) {
        CallOutcome.Failed(ScanResult.Failure(ScanError.OFFLINE, e.message))
    } catch (e: SerializationException) {
        CallOutcome.Failed(ScanResult.Failure(ScanError.UNREADABLE_RESPONSE, e.message))
    }

    private fun mapHttpError(code: Int, message: String?): ScanError = when {
        code == 401 || code == 403 -> ScanError.INVALID_API_KEY
        code == 400 && message.orEmpty().contains("API key", ignoreCase = true) -> ScanError.INVALID_API_KEY
        code == 404 -> ScanError.MODEL_UNAVAILABLE
        message.orEmpty().contains("no longer available", ignoreCase = true) -> ScanError.MODEL_UNAVAILABLE
        code == 429 -> ScanError.QUOTA_EXCEEDED
        code >= 500 -> ScanError.SERVER_ERROR
        else -> ScanError.UNREADABLE_RESPONSE
    }

    /** Reads Gemini's {"error":{"message":...}} body (it can only be read once). */
    private fun readErrorMessage(e: HttpException): String? {
        val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull() ?: return e.message()
        return runCatching { json.decodeFromString(GeminiErrorEnvelope.serializer(), body).error?.message }
            .getOrNull() ?: e.message()
    }

    companion object {
        const val RETRY_DELAY_MS = 1_500L

        /** Errors where a second attempt (or the fallback model) may succeed. */
        private val TRANSIENT_ERRORS = setOf(
            ScanError.QUOTA_EXCEEDED, ScanError.SERVER_ERROR, ScanError.TIMEOUT, ScanError.MODEL_UNAVAILABLE,
        )

        /** Models sometimes wrap JSON in ```json fences despite responseMimeType. */
        fun stripCodeFences(text: String): String = text.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```")
            .trim()
    }
}
