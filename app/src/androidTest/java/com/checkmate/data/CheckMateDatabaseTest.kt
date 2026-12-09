package com.checkmate.data

import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.domain.SplitCalculator
import com.checkmate.data.db.relation.toDraft
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.util.Clock
import kotlinx.coroutines.flow.first
import com.checkmate.data.db.entity.UserEntity
import com.checkmate.testing.InMemorySession
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import com.checkmate.data.repository.PendingReceiptDeletes
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CheckMateDatabaseTest {

    private lateinit var db: CheckMateDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var contacts: ContactRepository
    private lateinit var receipts: ReceiptRepository
    private val clock = Clock { 1_700_000_000_000L }
    private lateinit var session: InMemorySession
    private var userId = 0L

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(ApplicationProvider.getApplicationContext(), inMemory = true)
        // Every check belongs to a user now: sign in a test user first.
        userId = runBlocking {
            db.userDao().insert(
                UserEntity(
                    firstName = "Bianca", lastName = "Sava", username = "bianca", email = "b@uni.ro",
                    passwordHash = "x", passwordSalt = "y", createdAt = 0,
                ),
            ).also { db.settingsDao().insert(UserSettingsEntity(userId = it)) }
        }
        session = InMemorySession(userId)
        settings = SettingsRepository(db.settingsDao(), session)
        contacts = ContactRepository(db.contactDao(), session, clock)
        receipts = ReceiptRepository(db, db.receiptDao(), db.itemDao(), db.mateDao(), contacts, session, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun count(table: String): Long =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst(); it.getLong(0)
        }

    // Me + Ana + Bob. Pizza 40.00 (Ana), Wine 30.00 shared Me/Bob, tip 7.00 (10%).
    private val me = DraftMate(key = "me", displayName = "Me", isPayer = true)
    private val ana = DraftMate(key = "ana", displayName = "Ana")
    private val bob = DraftMate(key = "bob", displayName = "Bob")
    private val draft = ReceiptDraft(
        merchantName = "Trattoria",
        receiptDate = 1_699_000_000_000L,
        currency = "RON",
        items = listOf(
            DraftItem(key = "pizza", name = "Pizza", unitPriceMinor = 4000, assignments = mapOf("ana" to 1)),
            DraftItem(key = "wine", name = "Wine", unitPriceMinor = 3000, assignments = mapOf("me" to 1, "bob" to 1)),
        ),
        mates = listOf(me, ana, bob),
        tipMinor = 700,
        tipPercent = 10.0,
    )
    private val shares = listOf(
        MateShare("me", subtotalMinor = 1500, tipShareMinor = 150),
        MateShare("ana", subtotalMinor = 4000, tipShareMinor = 400),
        MateShare("bob", subtotalMinor = 1500, tipShareMinor = 150),
    )

    // ---- user_settings -----------------------------------------------------

    @Test
    fun settingsStartWithDefaultsAsOneRowPerUser() = runTest {
        val s = settings.settings.first()
        assertEquals(userId, s.userId)
        assertEquals("RON", s.currency)
        assertEquals(10.0, s.defaultTipPercent, 0.0)
        // L10N-1: stored as "use the default", which follows the app's language.
        assertEquals(UserSettingsEntity.USE_DEFAULT_TEMPLATE, s.messageTemplate)
        assertEquals(1L, count("user_settings"))
    }

    @Test
    fun settingsUpdateIsNormalisedAndStaysSingleRow() = runTest {
        settings.update { it.copy(currency = " eur ") }
        settings.update { it.copy(defaultTipPercent = 15.0) }
        // The old English default written by earlier versions becomes "use the default".
        settings.update { it.copy(messageTemplate = UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE) }

        val s = settings.get()
        assertEquals("EUR", s.currency)
        assertEquals(15.0, s.defaultTipPercent, 0.0)
        assertEquals(UserSettingsEntity.USE_DEFAULT_TEMPLATE, s.messageTemplate)
        assertEquals(1L, count("user_settings"))
    }

    // ---- save / load ---------------------------------------------------------

    @Test
    fun saveAndLoadRoundTrip() = runTest {
        val id = receipts.saveReceipt(draft, shares)

        val loaded = receipts.observeReceipt(id).first()
        assertNotNull(loaded!!)
        assertEquals("Trattoria", loaded.receipt.merchantName)
        assertEquals(7000L, loaded.receipt.subtotalMinor)
        assertEquals(700L, loaded.receipt.tipMinor)
        assertEquals(7700L, loaded.receipt.totalMinor)
        assertEquals(listOf("Pizza", "Wine"), loaded.items.map { it.item.name })
        assertEquals(2, loaded.items[1].assignments.size)

        assertEquals(listOf("Me", "Ana", "Bob"), loaded.mates.map { it.displayName })
        val payer = loaded.mates.first()
        assertTrue(payer.isPayer)
        assertEquals(0L, payer.amountOwedMinor)
        assertNull(payer.contactId)
        assertEquals(4400L, loaded.mates[1].amountOwedMinor)
        assertEquals(1650L, loaded.mates[2].amountOwedMinor)

        // FRND-1: saving a check never creates friends on its own.
        assertEquals(0L, count("contacts"))
        assertTrue(loaded.mates.all { it.contactId == null })
    }

    @Test
    fun historySummaryCountsAndSearch() = runTest {
        val id = receipts.saveReceipt(draft, shares)
        receipts.saveReceipt(draft.copy(merchantName = "Burger Bar", receiptDate = 1_699_100_000_000L), shares)

        val all = receipts.observeHistory().first()
        assertEquals(listOf("Burger Bar", "Trattoria"), all.map { it.merchantName }) // newest first

        val trattoria = receipts.observeHistory("tratt").first().single()
        assertEquals(id, trattoria.id)
        assertEquals(2, trattoria.mateCount) // payer excluded
        assertEquals(0, trattoria.paidCount)
        assertEquals(6050L, trattoria.outstandingMinor) // 44.00 + 16.50
    }

    @Test
    fun markingPaidUpdatesSummaryAndOutstanding() = runTest {
        val id = receipts.saveReceipt(draft, shares)
        val ana = receipts.observeReceipt(id).first()!!.mates.first { it.displayName == "Ana" }

        receipts.setMatePaid(ana.id, paid = true)

        val summary = receipts.observeHistory().first().single()
        assertEquals(1, summary.paidCount)
        assertEquals(1650L, summary.outstandingMinor)
        val outstanding = receipts.observeOutstanding().first().single()
        assertEquals("RON", outstanding.currency)
        assertEquals(1650L, outstanding.amountMinor)
        assertNotNull(receipts.observeReceipt(id).first()!!.mates.first { it.id == ana.id }.paidAt)
    }

    // ---- integrity -----------------------------------------------------------

    @Test
    fun deletingReceiptCascadesToItemsMatesAndAssignments() = runTest {
        val id = receipts.saveReceipt(draft, shares)
        assertEquals(2L, count("items"))
        assertEquals(3L, count("mates"))
        assertEquals(3L, count("item_assignments"))

        assertTrue(receipts.deleteReceipt(id))

        assertEquals(0L, count("receipts"))
        assertEquals(0L, count("items"))
        assertEquals(0L, count("mates"))
        assertEquals(0L, count("item_assignments"))
        assertEquals(0L, count("contacts")) // nobody was saved as a friend
        assertFalse(receipts.deleteReceipt(id))
    }

    @Test
    fun mateLinkedToAFriendKeepsLinkAndHistoryAfterFriendIsDeleted() = runTest {
        // Ana was picked from saved friends (FRND-2), Bob is a one-off mate.
        val anaContact = contacts.findOrCreate("Ana")
        val linked = draft.copy(mates = draft.mates.map { if (it.key == "ana") it.copy(contactId = anaContact.id) else it })
        val id = receipts.saveReceipt(linked, shares)
        assertEquals(1L, count("contacts"))
        assertEquals(anaContact.id, receipts.observeReceipt(id).first()!!.mates.first { it.displayName == "Ana" }.contactId)

        contacts.delete(anaContact)

        val ana = receipts.observeReceipt(id).first()!!.mates.first { it.displayName == "Ana" }
        assertNull(ana.contactId) // ON DELETE SET NULL
        assertEquals(4400L, ana.amountOwedMinor)
    }

    @Test
    fun contactsAreMatchedCaseInsensitively() = runTest {
        val first = contacts.findOrCreate("Ana")
        val second = contacts.findOrCreate("  ana ")
        assertEquals(first.id, second.id)
        assertEquals(1L, count("contacts"))
    }

    @Test
    fun failedSaveRollsBackEverything() = runTest {
        // Unknown contact id passes validation but violates the FK on insert,
        // after the receipt and items were already written in the transaction.
        val broken = draft.copy(mates = listOf(me, ana.copy(contactId = 999), bob))
        try {
            receipts.saveReceipt(broken, shares)
            fail("Expected a foreign key violation")
        } catch (expected: SQLiteConstraintException) {
            // expected
        }
        assertEquals(0L, count("receipts"))
        assertEquals(0L, count("items"))
        assertEquals(0L, count("mates"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun sharesThatDoNotAddUpAreRejected() = runTest {
        receipts.saveReceipt(draft, shares.dropLast(1) + MateShare("bob", 1500, 100))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unassignedItemIsRejected() = runTest {
        val unassigned = draft.copy(items = draft.items + DraftItem(name = "Water", unitPriceMinor = 500))
        receipts.saveReceipt(unassigned, shares)
    }

    // ---- FIX-4: deferred delete with Undo --------------------------------------

    @Test
    fun deferredDeleteHidesAtOnceAndDeletesOnlyWhatWasNotUndone() = runBlocking {
        val keep = receipts.saveReceipt(draft, shares)
        val gone = receipts.saveReceipt(draft.copy(merchantName = "Burger Bar"), shares)
        val pending = PendingReceiptDeletes(receipts, CoroutineScope(Dispatchers.IO), undoWindowMs = 300)

        pending.delete(keep)
        pending.delete(gone)
        assertEquals(setOf(keep, gone), pending.ids.value)
        assertEquals(2L, count("receipts")) // nothing deleted yet

        assertTrue(pending.undo(keep))
        // The Home banner leaves out the check that is waiting to be deleted.
        assertEquals(6050L, receipts.observeOutstanding(pending.ids.value).first().single().amountMinor)

        withTimeout(5_000) { pending.ids.first { it.isEmpty() } }
        assertNotNull(db.receiptDao().getById(userId, keep))
        assertNull(db.receiptDao().getById(userId, gone))
        assertFalse(pending.undo(gone)) // too late
    }

    // ---- FEAT-1: edit a saved check --------------------------------------------

    @Test
    fun editingKeepsIdPhotoAndDateAndOnlyResetsPaidMatesWhoseShareChanged() = runBlocking {
        val id = receipts.saveReceipt(draft.copy(imagePath = "/photo.jpg"), shares)
        val before = db.receiptDao().getById(userId, id)!!
        before.mates.filter { !it.isPayer }.forEach { receipts.setMatePaid(it.id, true) }
        val anaPaidAt = db.receiptDao().getById(userId, id)!!.mates.first { it.displayName == "Ana" }.paidAt

        // Wine 30.00 → 40.00: Bob's share changes, Ana's (pizza + 10% tip) doesn't.
        val edited = db.receiptDao().getById(userId, id)!!.toDraft().let { d ->
            d.copy(
                merchantName = "Trattoria Roma",
                items = d.items.map { if (it.name == "Wine") it.copy(unitPriceMinor = 4000, totalPriceMinor = 4000) else it },
                tipMinor = 800,
            )
        }
        val result = receipts.updateReceipt(id, edited, SplitCalculator.calculate(edited).shares)

        assertEquals(listOf("Bob"), result.markedUnpaid)
        val after = db.receiptDao().getById(userId, id)!!
        assertEquals(id, after.receipt.id)
        assertEquals(before.receipt.createdAt, after.receipt.createdAt)
        assertEquals("/photo.jpg", after.receipt.imagePath)
        assertEquals("Trattoria Roma", after.receipt.merchantName)
        assertEquals(8800L, after.receipt.totalMinor)
        assertEquals(1L, count("receipts"))
        assertEquals(2L, count("items"))
        assertEquals(3L, count("mates"))
        val ana = after.mates.first { it.displayName == "Ana" }
        val bob = after.mates.first { it.displayName == "Bob" }
        assertTrue(ana.isPaid)
        assertEquals(anaPaidAt, ana.paidAt)
        assertFalse(bob.isPaid)
        assertNull(bob.paidAt)
        assertTrue(after.mates.first { it.isPayer }.isPaid)
    }

    @Test
    fun editingWithoutChangesKeepsEveryonePaid() = runBlocking {
        val id = receipts.saveReceipt(draft, shares)
        db.receiptDao().getById(userId, id)!!.mates.filter { !it.isPayer }.forEach { receipts.setMatePaid(it.id, true) }
        val same = db.receiptDao().getById(userId, id)!!.toDraft()
        val result = receipts.updateReceipt(id, same, SplitCalculator.calculate(same).shares)
        assertTrue(result.markedUnpaid.isEmpty())
        assertTrue(db.receiptDao().getById(userId, id)!!.mates.all { it.isPaid })
    }

    // ---- FRND-4: friend balances --------------------------------------------------

    @Test
    fun friendBalanceSumsUnpaidSharesAcrossChecks() = runBlocking {
        val anaContact = contacts.findOrCreate("Ana")
        val linked = draft.copy(mates = listOf(me, ana.copy(contactId = anaContact.id), bob))
        val first = receipts.saveReceipt(linked, shares)
        receipts.saveReceipt(linked.copy(merchantName = "Burger Bar"), shares)

        assertEquals(8800L, contacts.balances.first().single { it.contactId == anaContact.id }.amountMinor)
        val anaOnFirst = db.receiptDao().getById(userId, first)!!.mates.first { it.displayName == "Ana" }
        receipts.setMatePaid(anaOnFirst.id, true)

        assertEquals(4400L, contacts.balances.first().single { it.contactId == anaContact.id }.amountMinor)
        val checks = contacts.checksFor(anaContact.id).first()
        assertEquals(2, checks.size)
        assertEquals(1, checks.count { it.isPaid })
    }
}
