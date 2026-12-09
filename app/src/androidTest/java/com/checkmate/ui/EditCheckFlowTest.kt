package com.checkmate.ui

import com.checkmate.text.AndroidStringResolver
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.config.GeminiConfig
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.remote.GeminiApi
import com.checkmate.data.remote.GeminiJson
import com.checkmate.data.remote.GeminiReceiptParser
import com.checkmate.data.remote.GenerateContentRequest
import com.checkmate.data.remote.GenerateContentResponse
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.data.session.AppPreferences
import com.checkmate.domain.SplitCalculator
import com.checkmate.domain.auth.AccountForm
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.testing.InMemorySession
import com.checkmate.ui.newreceipt.FlowScreen
import com.checkmate.ui.newreceipt.NewReceiptEvent
import com.checkmate.ui.newreceipt.NewReceiptViewModel
import com.checkmate.util.Clock
import com.checkmate.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** FEAT-1 through the real view model: Edit loads the saved check and Save changes replaces it. */
@RunWith(AndroidJUnit4::class)
class EditCheckFlowTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: CheckMateDatabase
    private lateinit var receipts: ReceiptRepository
    private lateinit var vmFor: (Long) -> NewReceiptViewModel
    private val photo = File(context.filesDir, "receipts/edit-test.jpg")

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(context, inMemory = true)
        val session = InMemorySession()
        val clock = Clock.System
        val auth = AuthRepository(db, db.userDao(), db.settingsDao(), session, clock)
        runBlocking { auth.register(AccountForm("Bianca", "Sava", "bianca", "b@uni.ro", "secret123", "")) }
        val contacts = ContactRepository(db.contactDao(), session, clock)
        receipts = ReceiptRepository(db, db.receiptDao(), db.itemDao(), db.mateDao(), contacts, session, clock)
        val unused = object : GeminiApi {
            override suspend fun generateContent(model: String, request: GenerateContentRequest): GenerateContentResponse =
                error("not used")
        }
        val config = GeminiConfig("", "test")
        vmFor = { id ->
            NewReceiptViewModel(
                parser = GeminiReceiptParser(unused, GeminiJson, config, clock, AndroidStringResolver(context)),
                images = ImageProcessor(context),
                settingsRepository = SettingsRepository(db.settingsDao(), session),
                contactRepository = contacts,
                receiptRepository = receipts,
                authRepository = auth,
                appPreferences = AppPreferences(context),
                geminiConfig = config,
                strings = AndroidStringResolver(context),
                savedStateHandle = SavedStateHandle(mapOf(NewReceiptViewModel.EDIT_RECEIPT_ID to id)),
            )
        }
        photo.parentFile?.mkdirs()
        photo.writeBytes(byteArrayOf(1, 2, 3))
    }

    @After
    fun tearDown() {
        db.close()
        photo.delete()
    }

    private suspend fun savedCheck(): Long {
        val draft = ReceiptDraft(
            merchantName = "Trattoria",
            items = listOf(
                DraftItem(key = "pizza", name = "Pizza", unitPriceMinor = 4000, assignments = mapOf("ana" to 1)),
                DraftItem(key = "wine", name = "Wine", unitPriceMinor = 3000, assignments = mapOf("me" to 1, "bob" to 1)),
            ),
            mates = listOf(
                DraftMate(key = "me", displayName = "You", isPayer = true),
                DraftMate(key = "ana", displayName = "Ana"),
                DraftMate(key = "bob", displayName = "Bob"),
            ),
            imagePath = photo.path,
        )
        val id = receipts.saveReceipt(draft, SplitCalculator.calculate(draft).shares)
        db.receiptDao().getById(1, id)!!.mates.filter { !it.isPayer }.forEach { receipts.setMatePaid(it.id, true) }
        return id
    }

    @Test
    fun editLoadsTheCheckAndSaveChangesNamesWhoIsUnpaidAgain() = runBlocking {
        val id = savedCheck()
        val vm = withContext(Dispatchers.Main) { vmFor(id) }
        val loaded = withTimeout(5_000) { vm.uiState.first { it.draft.items.size == 2 } }
        assertTrue(loaded.editing)
        assertFalse(loaded.hasUnsavedWork) // nothing changed yet

        val wine = loaded.draft.items.first { it.name == "Wine" }
        withContext(Dispatchers.Main) { vm.updateItem(wine.key, unitPriceMinor = 5000) }
        withTimeout(5_000) { vm.uiState.first { it.hasUnsavedWork && it.canSave } }
        withContext(Dispatchers.Main) { vm.save() }

        val saved = withTimeout(5_000) {
            vm.events(FlowScreen.Summary).map { it.event }.filterIsInstance<NewReceiptEvent.Saved>().first()
        }
        assertEquals(id, saved.receiptId)
        assertEquals("Bob's share changed, so Bob is marked unpaid.", saved.notice)
        assertEquals(1L, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM receipts").use { it.moveToFirst(); it.getLong(0) })
    }

    @Test
    fun discardingAnEditKeepsTheCheckAndItsPhoto() = runBlocking {
        val id = savedCheck()
        val vm = withContext(Dispatchers.Main) { vmFor(id) }
        withTimeout(5_000) { vm.uiState.first { it.draft.items.size == 2 } }
        withContext(Dispatchers.Main) { vm.discard() }
        assertTrue(photo.exists())
        assertEquals(2, db.receiptDao().getById(1, id)!!.items.size)
    }
}
