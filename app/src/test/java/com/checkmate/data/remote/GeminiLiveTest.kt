package com.checkmate.data.remote

import com.checkmate.config.GeminiConfig
import com.checkmate.domain.model.ScanResult
import com.checkmate.testing.FakeStringResolver
import com.checkmate.util.Clock
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/**
 * LIVE end-to-end check against the real Gemini API, using the key from .env.
 * Skipped unless run with -Pcheckmate.live=true (so normal test runs cost no quota):
 *
 *     ./gradlew testDebugUnitTest -Pcheckmate.live=true --tests '*GeminiLiveTest*'
 *
 * Draws a simple receipt in-memory, sends it through the same Retrofit/JSON/prompt/
 * schema/mapper code the app uses, and checks the extracted items.
 */
class GeminiLiveTest {

    @Test
    fun realGeminiReadsASyntheticReceipt() = runBlocking {
        assumeTrue("live test disabled", System.getProperty("checkmate.live") == "true")
        System.setProperty("java.awt.headless", "true") // draw the image without a window
        val fromEnv = GeminiConfig.fromBuildConfig()
        // Optional override: -Pcheckmate.model=gemini-3.5-flash
        val config = fromEnv.copy(model = System.getProperty("checkmate.model")?.takeIf { it.isNotBlank() } ?: fromEnv.model)
        assumeTrue("GEMINI_API_KEY not set in .env", config.isConfigured)

        val client = OkHttpClient.Builder()
            .readTimeout(40, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(ApiKeyInterceptor { config.apiKey })
            .build()
        val api = Retrofit.Builder()
            .baseUrl(GeminiApi.BASE_URL)
            .client(client)
            .addConverterFactory(GeminiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GeminiApi::class.java)
        val parser = GeminiReceiptParser(api, GeminiJson, config, Clock.System, FakeStringResolver())

        val started = System.currentTimeMillis()
        val result = parser.parse(drawReceipt(), defaultCurrency = "EUR")
        val seconds = (System.currentTimeMillis() - started) / 1000.0

        println("LIVE model=${config.model} time=${seconds}s result=${describe(result)}")
        assertTrue("Expected success but got ${describe(result)}", result is ScanResult.Success)
        val draft = (result as ScanResult.Success).draft

        assertEquals("RON", draft.currency)
        assertEquals(7450L, draft.subtotalMinor) // 42.50 + 2 × 9.00 + 14.00
        assertTrue(draft.items.any { it.name.contains("Pizza", ignoreCase = true) && it.totalPriceMinor == 4250L })
        assertTrue(draft.items.any { it.quantityMilli == 2000 && it.totalPriceMinor == 1800L })
    }

    private fun describe(result: ScanResult) = when (result) {
        is ScanResult.Failure -> "FAILURE ${result.error} (${result.detail})"
        is ScanResult.Success -> "SUCCESS merchant='${result.draft.merchantName}' currency=${result.draft.currency} " +
            "items=${result.draft.items.map { "${com.checkmate.domain.model.Quantity.format(it.quantityMilli)}x ${it.name}=${it.totalPriceMinor}" }} " +
            "tip=${result.draft.tipMinor} warnings=${result.warnings}"
    }

    /** A plain Romanian-style receipt rendered as a JPEG. */
    private fun drawReceipt(): ByteArray {
        val lines = listOf(
            "TRATTORIA ROMA SRL",
            "Str. Lipscani 12, Bucuresti",
            "Data: 11.11.2026   Ora: 20:41",
            "--------------------------------",
            "Pizza Margherita     1 x 42,50     42,50",
            "Limonada             2 x  9,00     18,00",
            "Tiramisu             1 x 14,00     14,00",
            "--------------------------------",
            "TOTAL                        74,50 LEI",
            "TVA 9%                        6,15",
            "Card                         74,50",
            "Va multumim!",
        )
        val image = BufferedImage(720, 80 + lines.size * 44, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, image.width, image.height)
        g.color = Color.BLACK
        g.font = Font(Font.MONOSPACED, Font.PLAIN, 26)
        lines.forEachIndexed { i, line -> g.drawString(line, 30, 60 + i * 44) }
        g.dispose()
        return ByteArrayOutputStream().use { out -> ImageIO.write(image, "jpg", out); out.toByteArray() }
    }
}
