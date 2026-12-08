package com.checkmate.ui

import com.checkmate.text.AndroidStringResolver
import android.content.Context
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import com.checkmate.ui.newreceipt.AssignScreen
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.checkmate.domain.auth.AccountForm
import com.checkmate.testing.InMemorySession
import com.checkmate.ui.newreceipt.FlowScreen
import com.checkmate.ui.newreceipt.NewReceiptEvent
import com.checkmate.ui.newreceipt.NewReceiptViewModel
import com.checkmate.ui.newreceipt.ReviewItemsScreen
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.util.Clock
import com.checkmate.util.ImageProcessor
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** FRND-1/2 and FIX-10 through the real new-check view model. */
@RunWith(AndroidJUnit4::class)
class NewCheckFlowTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: CheckMateDatabase
    private lateinit var contacts: ContactRepository
    private lateinit var vm: NewReceiptViewModel

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(context, inMemory = true)
        val session = InMemorySession()
        val clock = Clock.System
        val auth = AuthRepository(db, db.userDao(), db.settingsDao(), session, clock)
        runBlocking { auth.register(AccountForm("Bianca", "Sava", "bianca", "b@uni.ro", "secret123", "")) }
        contacts = ContactRepository(db.contactDao(), session, clock)
        val offline = object : GeminiApi {
            override suspend fun generateContent(model: String, request: GenerateContentRequest): GenerateContentResponse =
                error("not used")
        }
        val config = GeminiConfig("", "test")
        vm = NewReceiptViewModel(
            parser = GeminiReceiptParser(offline, GeminiJson, config, clock, AndroidStringResolver(context)),
            images = ImageProcessor(context),
            settingsRepository = SettingsRepository(db.settingsDao(), session),
            contactRepository = contacts,
            receiptRepository = ReceiptRepository(db, db.receiptDao(), db.itemDao(), db.mateDao(), contacts, session, clock),
            authRepository = auth,
            appPreferences = AppPreferences(context),
            geminiConfig = config,
            strings = AndroidStringResolver(context),
        )
        runBlocking {
            compose.runOnUiThread { vm.startManual() }
            withTimeout(5_000) { vm.events(FlowScreen.Scan).map { it.event }.filterIsInstance<NewReceiptEvent.OpenReview>().first() }
            withTimeout(5_000) { vm.uiState.first { it.draft.items.isNotEmpty() } }
        }
    }

    @After
    fun tearDown() = db.close()

    private fun count(table: String): Long =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getLong(0) }

    @Test
    fun addingAMateDoesNotSaveAFriend() {
        compose.runOnUiThread { vm.addMate("Bob") }
        compose.waitForIdle()
        assertEquals(0L, count("contacts"))
        assertNull(vm.uiState.value.draft.mates.first { it.displayName == "Bob" }.contactId)
    }

    @Test
    fun saveToFriendsSavesAndUndoRemovesIt() = runBlocking {
        compose.runOnUiThread { vm.addMate("Bob", saveToFriends = true) }
        val event = withTimeout(5_000) { vm.events(FlowScreen.Assign).map { it.event }.filterIsInstance<NewReceiptEvent.FriendSaved>().first() }
        assertTrue(event.created)
        assertEquals(1L, count("contacts"))
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.firstOrNull { it.displayName == "Bob" }?.contactId != null }

        compose.runOnUiThread { vm.undoSaveFriend(event) }
        compose.waitUntil(5_000) { count("contacts") == 0L }
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.firstOrNull { it.displayName == "Bob" }?.let { it.contactId == null } == true }
    }

    @Test
    fun savingAnExistingFriendLinksInsteadOfDuplicating() = runBlocking {
        contacts.findOrCreate("Ana")
        compose.runOnUiThread { vm.addMate("ana") }
        compose.waitForIdle()
        val key = vm.uiState.value.draft.mates.first { it.displayName == "ana" }.key
        compose.runOnUiThread { vm.saveAsFriend(key) }
        val event = withTimeout(5_000) { vm.events(FlowScreen.Assign).map { it.event }.filterIsInstance<NewReceiptEvent.FriendSaved>().first() }
        assertFalse(event.created)
        assertEquals(1L, count("contacts"))
    }

    @Test
    fun cancelOnReviewAsksFirstThenDiscards() {
        nameTheItem("Pizza", 4000) // otherwise the empty row opens its editor
        var discarded = false
        compose.setContent {
            CheckMateTheme { ReviewItemsScreen(vm, onBack = {}, onNext = {}, onDiscard = { discarded = true }) }
        }
        val cancel = compose.onNode(hasText("Cancel") and hasClickAction())

        cancel.performClick()
        compose.onNodeWithText("Discard this check?").assertExists()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Discard this check?").assertDoesNotExist()
        assertFalse(discarded)

        cancel.performClick()
        compose.onNodeWithText("Discard").performClick()
        assertTrue(discarded)
        assertEquals(0L, count("receipts"))
        assertTrue(vm.uiState.value.draft.items.isEmpty())
    }

    private val itemKey get() = vm.uiState.value.draft.items.single().key

    private fun nameTheItem(name: String, price: Long) {
        val key = itemKey
        compose.runOnUiThread { vm.updateItem(key, name = name, unitPriceMinor = price) }
        compose.waitUntil(5_000) { vm.uiState.value.draft.items.single().name == name }
    }

    private fun mateKey(name: String) = vm.uiState.value.draft.mates.first { it.displayName == name }.key

    @Test
    fun removingAMateCanBeUndoneWithTheirItems() = runBlocking {
        nameTheItem("Pizza", 4000)
        compose.runOnUiThread { vm.addMate("Ana") }
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.any { it.displayName == "Ana" } }
        val ana = mateKey("Ana")
        compose.runOnUiThread { vm.toggleAssignment(itemKey, ana) }

        compose.runOnUiThread { vm.removeMate(ana) }
        val event = withTimeout(5_000) {
            vm.events(FlowScreen.Assign).map { it.event }.filterIsInstance<NewReceiptEvent.MateRemoved>().first()
        }
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.none { it.displayName == "Ana" } }

        compose.runOnUiThread { vm.undoRemoveMate(event) }
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.any { it.key == ana } }
        assertEquals(mapOf(ana to 1), vm.uiState.value.draft.items.single().assignments)
    }

    @Test
    fun compactRowOpensTheEditorAndSwipedItemsCanComeBack() = runBlocking {
        nameTheItem("Pizza", 4000)
        compose.setContent {
            CheckMateTheme { ReviewItemsScreen(vm, onBack = {}, onNext = {}, onDiscard = {}) }
        }
        // UI-3: one line per item.
        compose.onNodeWithText("Pizza").assertExists()
        compose.onNodeWithText(" · 1 × 40.00 = ").assertExists()
        compose.onNodeWithText("Pizza").performClick()
        compose.onNodeWithText("Edit item").assertExists()
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Edit item").fetchSemanticsNodes().isEmpty() }

        val removed = vm.uiState.value.draft.items.single()
        compose.runOnUiThread { vm.removeItem(removed.key) }
        compose.onNodeWithText("Pizza removed").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(5_000) { vm.uiState.value.draft.items.singleOrNull()?.key == removed.key }
    }

    @Test
    fun byPersonGivesTappedItemsToThePickedMate() {
        nameTheItem("Pizza", 4000)
        compose.runOnUiThread { vm.addMate("Ana") }
        compose.waitUntil(5_000) { vm.uiState.value.draft.mates.any { it.displayName == "Ana" } }
        compose.setContent { CheckMateTheme { AssignScreen(vm, onBack = {}, onNext = {}) } }

        compose.onNodeWithText("By person").performClick()
        compose.onNodeWithText("Tap what Ana had").assertExists()
        compose.onNode(hasText("Pizza") and isToggleable()).performClick()
        compose.waitUntil(5_000) { mateKey("Ana") in vm.uiState.value.draft.items.single().assignments }
    }
}
