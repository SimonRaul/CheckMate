package com.checkmate.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.repository.AccountResult
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.PasswordChangeResult
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.domain.auth.AccountField
import com.checkmate.domain.auth.AccountForm
import com.checkmate.domain.auth.AccountValidator
import com.checkmate.testing.InMemorySession
import com.checkmate.util.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Epic A on a real (in-memory) Room database. */
@RunWith(AndroidJUnit4::class)
class AuthRepositoryTest {
    private lateinit var db: CheckMateDatabase
    private val session = InMemorySession()
    private val clock = Clock { 1_700_000_000_000L }
    private lateinit var auth: AuthRepository

    private val bianca = AccountForm("Bianca", "Sava", "bianca.s", "b@uni.ro", "secret123", "@RaulAl96W4")
    private val raul = AccountForm("Raul", "Simon", "raul", "raul@uni.ro", "parola123", "")

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(ApplicationProvider.getApplicationContext(), inMemory = true)
        auth = AuthRepository(db, db.userDao(), db.settingsDao(), session, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun count(sql: String): Long =
        db.openHelper.readableDatabase.query(sql).use { it.moveToFirst(); it.getLong(0) }

    private suspend fun registerAndSignOut(form: AccountForm): Long {
        assertEquals(AccountResult.Success, auth.register(form))
        return session.userId.value!!.also { auth.signOut() }
    }

    @Test
    fun registerSignsInAndStoresOnlyAHash() = runTest {
        assertEquals(AccountResult.Success, auth.register(bianca))
        val user = db.userDao().getById(session.userId.value!!)!!
        assertEquals("bianca.s", user.username)
        assertNotEquals("secret123", user.passwordHash)
        assertFalse(user.passwordHash.contains("secret123"))
        assertEquals("raulal96w4", user.revtag)
        assertEquals(1L, count("SELECT COUNT(*) FROM user_settings WHERE user_id = ${user.id}"))
    }

    @Test
    fun revtagIsOptional() = runTest {
        assertEquals(AccountResult.Success, auth.register(raul))
        assertNull(db.userDao().getById(session.userId.value!!)!!.revtag)
    }

    @Test
    fun usernameAndEmailAreUniqueIgnoringCase() = runTest {
        registerAndSignOut(bianca)
        val result = auth.register(raul.copy(username = "BIANCA.S", email = "B@UNI.RO"))
        assertEquals(
            AccountResult.Invalid(
                mapOf(
                    AccountField.USERNAME to AccountValidator.USERNAME_TAKEN,
                    AccountField.EMAIL to AccountValidator.EMAIL_TAKEN,
                ),
            ),
            result,
        )
        assertNull(session.userId.value)
    }

    @Test
    fun signInWithUsernameOrEmail() = runTest {
        val id = registerAndSignOut(bianca)
        assertTrue(auth.signIn("Bianca.S", "secret123"))
        assertEquals(id, session.userId.value)
        auth.signOut()
        assertTrue(auth.signIn(" b@uni.ro ", "secret123"))
        auth.signOut()
        assertFalse(auth.signIn("bianca.s", "wrong123"))
        assertFalse(auth.signIn("nobody", "secret123"))
        assertNull(session.userId.value)
    }

    @Test
    fun firstAccountClaimsDataFromBeforeAccounts() = runTest {
        // Rows a v1 database would have migrated with user_id = NULL.
        db.receiptDao().insert(ReceiptEntity(merchantName = "Old", receiptDate = 0, createdAt = 0, currency = "RON", subtotalMinor = 100, totalMinor = 100))
        db.contactDao().insert(ContactEntity(name = "Ana", colorHex = "#1D6B48", lastUsedAt = 0))
        db.settingsDao().insert(UserSettingsEntity(currency = "EUR", defaultTipPercent = 15.0))

        registerAndSignOut(bianca)
        val raulId = registerAndSignOut(raul)
        val biancaId = db.userDao().findByLogin("bianca.s")!!.id

        assertEquals(0L, count("SELECT COUNT(*) FROM receipts WHERE user_id IS NULL"))
        assertEquals(1L, count("SELECT COUNT(*) FROM receipts WHERE user_id = $biancaId"))
        assertEquals(1L, count("SELECT COUNT(*) FROM contacts WHERE user_id = $biancaId"))
        assertEquals("EUR", db.settingsDao().get(biancaId)!!.currency) // her old preferences kept
        assertEquals("RON", db.settingsDao().get(raulId)!!.currency) // second account starts fresh
    }

    @Test
    fun usersOnlySeeTheirOwnChecksAndFriends() = runTest {
        val biancaId = registerAndSignOut(bianca)
        val raulId = registerAndSignOut(raul)
        db.receiptDao().insert(ReceiptEntity(userId = biancaId, merchantName = "Hers", receiptDate = 0, createdAt = 0, currency = "RON", subtotalMinor = 1, totalMinor = 1))
        db.contactDao().insert(ContactEntity(userId = biancaId, name = "Ana", colorHex = "#1D6B48", lastUsedAt = 0))

        val contacts = ContactRepository(db.contactDao(), session, clock)
        val receipts = ReceiptRepository(db, db.receiptDao(), db.itemDao(), db.mateDao(), contacts, session, clock)

        session.signIn(raulId)
        assertTrue(receipts.observeHistory().first().isEmpty())
        assertTrue(contacts.recent.first().isEmpty())

        session.signIn(biancaId)
        assertEquals(listOf("Hers"), receipts.observeHistory().first().map { it.merchantName })
        assertEquals(listOf("Ana"), contacts.recent.first().map { it.name })
    }

    @Test
    fun editProfileKeepsUsernamesUnique() = runTest {
        registerAndSignOut(raul)
        auth.register(bianca)
        val taken = auth.updateProfile(bianca.copy(username = "raul"))
        assertEquals(AccountResult.Invalid(mapOf(AccountField.USERNAME to AccountValidator.USERNAME_TAKEN)), taken)
        assertEquals(AccountResult.Success, auth.updateProfile(bianca.copy(firstName = "Bia", revtag = "")))
        val user = auth.currentUser.first()!!
        assertEquals("Bia", user.firstName)
        assertNull(user.revtag) // PAY-3: clearing the Revtag is allowed
    }

    @Test
    fun changePasswordNeedsTheCurrentOne() = runTest {
        auth.register(bianca)
        assertEquals(PasswordChangeResult.WrongCurrentPassword, auth.changePassword("nope1234", "newpass99"))
        assertEquals(PasswordChangeResult.Success, auth.changePassword("secret123", "newpass99"))
        auth.signOut()
        assertFalse(auth.signIn("bianca.s", "secret123"))
        assertTrue(auth.signIn("bianca.s", "newpass99"))
    }

    @Test
    fun deleteAccountRemovesOnlyThatUsersData() = runTest {
        val raulId = registerAndSignOut(raul)
        db.receiptDao().insert(ReceiptEntity(userId = raulId, merchantName = "His", receiptDate = 0, createdAt = 0, currency = "RON", subtotalMinor = 1, totalMinor = 1))
        auth.register(bianca)
        val biancaId = session.userId.value!!
        db.receiptDao().insert(ReceiptEntity(userId = biancaId, merchantName = "Hers", receiptDate = 0, createdAt = 0, currency = "RON", subtotalMinor = 1, totalMinor = 1))
        db.contactDao().insert(ContactEntity(userId = biancaId, name = "Ana", colorHex = "#1D6B48", lastUsedAt = 0))

        assertFalse(auth.deleteAccount("wrong123"))
        assertTrue(auth.deleteAccount("secret123"))

        assertNull(session.userId.value)
        for (table in listOf("receipts", "contacts", "user_settings")) {
            assertEquals(table, 0L, count("SELECT COUNT(*) FROM $table WHERE user_id = $biancaId"))
        }
        assertEquals(0L, count("SELECT COUNT(*) FROM users WHERE id = $biancaId"))
        assertEquals(1L, count("SELECT COUNT(*) FROM receipts WHERE user_id = $raulId"))
    }
}
