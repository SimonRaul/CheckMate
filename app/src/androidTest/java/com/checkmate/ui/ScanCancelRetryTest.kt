package com.checkmate.ui

import com.checkmate.text.AndroidStringResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.config.GeminiConfig
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.remote.Candidate
import com.checkmate.data.remote.Content
import com.checkmate.data.remote.GeminiApi
import com.checkmate.data.remote.GeminiJson
import com.checkmate.data.remote.GeminiReceiptParser
import com.checkmate.data.remote.GenerateContentRequest
import com.checkmate.data.remote.GenerateContentResponse
import com.checkmate.data.remote.Part
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.data.session.AppPreferences
import com.checkmate.domain.auth.AccountForm
import com.checkmate.domain.model.ScanError
import com.checkmate.testing.InMemorySession
import com.checkmate.ui.newreceipt.FlowScreen
import com.checkmate.ui.newreceipt.NewReceiptEvent
import com.checkmate.ui.newreceipt.NewReceiptViewModel
import com.checkmate.ui.newreceipt.ScanState
import com.checkmate.util.Clock
import com.checkmate.util.ImageProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** FIX-1 (cancel a running scan) and FIX-2 (Try again re-sends the same photo). */
@RunWith(AndroidJUnit4::class)
class ScanCancelRetryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val receiptsDir = File(context.filesDir, "receipts")
    private lateinit var db: CheckMateDatabase
    private lateinit var photo: Uri

    /** Each call takes the next behaviour; records the image bytes it was sent. */
    private class ScriptedApi(vararg steps: suspend () -> GenerateContentResponse) : GeminiApi {
        private val queue = ArrayDeque(steps.toList())
        val sentImages = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        override suspend fun generateContent(model: String, request: GenerateContentRequest): GenerateContentResponse {
            sentImages += request.contents.single().parts.first().inlineData!!.data
            started.complete(Unit)
            return queue.removeFirst().invoke()
        }
    }

    private fun vm(api: GeminiApi): NewReceiptViewModel {
        val session = InMemorySession()
        val clock = Clock.System
        val auth = AuthRepository(db, db.userDao(), db.settingsDao(), session, clock)
        runBlocking { auth.register(AccountForm("Bianca", "Sava", "bianca", "b@uni.ro", "secret123", "")) }
        val contacts = ContactRepository(db.contactDao(), session, clock)
        val config = GeminiConfig("test-key", "test")
        return NewReceiptViewModel(
            parser = GeminiReceiptParser(api, GeminiJson, config, clock, AndroidStringResolver(context)),
            images = ImageProcessor(context),
            settingsRepository = SettingsRepository(db.settingsDao(), session),
            contactRepository = contacts,
            receiptRepository = ReceiptRepository(db, db.receiptDao(), db.itemDao(), db.mateDao(), contacts, session, clock),
            authRepository = auth,
            appPreferences = AppPreferences(context),
            geminiConfig = config,
            strings = AndroidStringResolver(context),
        )
    }

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(context, inMemory = true)
        receiptsDir.deleteRecursively()
        val file = File(context.cacheDir, "bill.jpg")
        Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            .let { bmp -> file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        photo = Uri.fromFile(file)
    }

    @After
    fun tearDown() {
        db.close()
        receiptsDir.deleteRecursively()
    }

    private fun savedImages() = receiptsDir.listFiles().orEmpty().toList()

    private suspend fun NewReceiptViewModel.awaitScan(predicate: (ScanState) -> Boolean): ScanState =
        withTimeout(10_000) { uiState.first { predicate(it.scan) }.scan }

    @Test
    fun cancelStopsTheRequestAndDeletesThePhoto() = runBlocking {
        val api = ScriptedApi({ awaitCancellation() })
        val vm = vm(api)
        withContext(Dispatchers.Main) { vm.scan(photo) }
        withTimeout(10_000) { api.started.await() }
        assertEquals(1, savedImages().size)

        withContext(Dispatchers.Main) { vm.cancelScan() }

        assertEquals(ScanState.Idle, vm.uiState.value.scan)
        assertTrue(savedImages().isEmpty())
    }

    @Test
    fun tryAgainResendsTheSamePhoto() = runBlocking {
        val answer = """{"items":[{"name":"Pizza","total_price":"40.00"}],"total":"40.00"}"""
        val api = ScriptedApi(
            { throw IOException("offline") },
            { GenerateContentResponse(candidates = listOf(Candidate(Content("model", listOf(Part(text = answer))), "STOP"))) },
        )
        val vm = vm(api)
        withContext(Dispatchers.Main) { vm.scan(photo) }
        val failed = vm.awaitScan { it is ScanState.Failed } as ScanState.Failed
        assertEquals(ScanError.OFFLINE, failed.error)
        assertTrue(failed.canRetry)

        withContext(Dispatchers.Main) { vm.retryScan() }
        withTimeout(10_000) { vm.events(FlowScreen.Scan).map { it.event }.filterIsInstance<NewReceiptEvent.OpenReview>().first() }

        assertEquals(2, api.sentImages.size)
        assertEquals(api.sentImages[0], api.sentImages[1])
        val draft = withTimeout(10_000) { vm.uiState.first { it.draft.items.isNotEmpty() }.draft }
        assertEquals("Pizza", draft.items.single().name)
        assertEquals(1, savedImages().size)
    }

    @Test
    fun errorsARetryCantFixHideTryAgain() {
        for (error in listOf(ScanError.MISSING_API_KEY, ScanError.INVALID_API_KEY, ScanError.NOT_A_RECEIPT, ScanError.IMAGE_ERROR)) {
            assertTrue(error.name, !ScanState.Failed(error, null).canRetry)
        }
        assertTrue(ScanState.Failed(ScanError.TIMEOUT, null).canRetry)
    }
}
