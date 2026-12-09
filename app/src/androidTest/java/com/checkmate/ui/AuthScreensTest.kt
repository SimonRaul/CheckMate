package com.checkmate.ui

import com.checkmate.text.AndroidStringResolver
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.repository.AuthRepository
import com.checkmate.domain.auth.AccountForm
import com.checkmate.testing.InMemorySession
import com.checkmate.ui.auth.LoginScreen
import com.checkmate.ui.auth.LoginViewModel
import com.checkmate.ui.auth.RegisterScreen
import com.checkmate.ui.auth.RegisterViewModel
import com.checkmate.ui.components.REVTAG_HELPER
import com.checkmate.ui.components.RevtagField
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.util.Clock
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Login and Register on a device, against a real in-memory database (AUTH-2, AUTH-3, PROF-4). */
@RunWith(AndroidJUnit4::class)
class AuthScreensTest {
    @get:Rule val compose = createComposeRule()
    private val strings = AndroidStringResolver(ApplicationProvider.getApplicationContext())

    private lateinit var db: CheckMateDatabase
    private val session = InMemorySession()
    private lateinit var auth: AuthRepository

    @Before
    fun setUp() {
        db = CheckMateDatabase.create(ApplicationProvider.getApplicationContext(), inMemory = true)
        auth = AuthRepository(db, db.userDao(), db.settingsDao(), session, Clock.System)
    }

    @After
    fun tearDown() = db.close()

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction() and !hasSetTextAction())
    private fun waitForText(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun fillRegister(username: String = "bianca.s", email: String = "b@uni.ro") {
        field("First name").performTextInput("Bianca")
        field("Last name").performTextInput("Sava")
        field("Username").performTextInput(username)
        field("Email").performTextInput(email)
        field("Password").performTextInput("secret123")
    }

    @Test
    fun registerWithAValidFormSignsIn() {
        compose.setContent { CheckMateTheme { RegisterScreen(RegisterViewModel(auth, strings), onBack = {}) } }
        fillRegister()
        button("Create account").performClick()
        compose.waitUntil(20_000) { session.userId.value != null }
    }

    @Test
    fun duplicateUsernameShowsItIsTaken() {
        runBlocking {
            auth.register(AccountForm("Raul", "Simon", "bianca.s", "raul@uni.ro", "parola123", ""))
            auth.signOut()
        }
        compose.setContent { CheckMateTheme { RegisterScreen(RegisterViewModel(auth, strings), onBack = {}) } }
        fillRegister()
        button("Create account").performClick()
        waitForText("That username is taken")
        assertNull(session.userId.value)
    }

    @Test
    fun errorsAppearOnlyAfterLeavingTheField() {
        compose.setContent { CheckMateTheme { RegisterScreen(RegisterViewModel(auth, strings), onBack = {}) } }
        field("Username").performClick()
        field("Username").performTextInput("ab")
        compose.onNodeWithText("3–20 letters, numbers, . or _").assertDoesNotExist()
        field("Email").performClick()
        compose.onNodeWithText("3–20 letters, numbers, . or _").assertExists()
    }

    @Test
    fun loginWithCorrectCredentialsSignsIn() {
        runBlocking {
            auth.register(AccountForm("Bianca", "Sava", "bianca.s", "b@uni.ro", "secret123", ""))
            auth.signOut()
        }
        compose.setContent { CheckMateTheme { LoginScreen(LoginViewModel(auth, Clock.System, strings), onCreateAccount = {}) } }
        field("Username or email").performTextInput("b@uni.ro")
        field("Password").performTextInput("secret123")
        button("Sign in").performClick()
        compose.waitUntil(20_000) { session.userId.value != null }
    }

    @Test
    fun loginWithAWrongPasswordShowsOneGenericError() {
        runBlocking {
            auth.register(AccountForm("Bianca", "Sava", "bianca.s", "b@uni.ro", "secret123", ""))
            auth.signOut()
        }
        compose.setContent { CheckMateTheme { LoginScreen(LoginViewModel(auth, Clock.System, strings), onCreateAccount = {}) } }
        field("Username or email").performTextInput("bianca.s")
        field("Password").performTextInput("wrong1234")
        button("Sign in").performClick()
        waitForText(strings.get(LoginViewModel.WRONG_CREDENTIALS))
        assertNull(session.userId.value)
    }

    @Test
    fun revtagFieldShowsHelperButNoExampleLink() {
        compose.setContent { CheckMateTheme { RevtagField("raulal96w4", {}, null) } }
        compose.onNodeWithText(REVTAG_HELPER).assertExists()
        compose.onNode(hasText("revolut.me", substring = true)).assertDoesNotExist()
    }
}
