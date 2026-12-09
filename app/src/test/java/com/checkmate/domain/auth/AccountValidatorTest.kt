package com.checkmate.domain.auth

import com.checkmate.R
import com.checkmate.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountValidatorTest {

    private val valid = AccountForm("Bianca", "Sava", "bianca.s", "b@uni.ro", "secret123", "")

    @Test
    fun validFormHasNoErrors() {
        assertTrue(AccountValidator.validateRegistration(valid).isEmpty())
    }

    @Test
    fun namesAcceptRomanianLettersHyphensAndApostrophes() {
        listOf("Ștefan", "Ana-Maria", "O'Brien", "Ioana Țăranu", "Î").forEach {
            assertNull(it, AccountValidator.firstNameError(it))
        }
        assertEquals(UiText.Res(R.string.validation_first_name_empty), AccountValidator.firstNameError("  "))
        assertEquals(UiText.Res(R.string.validation_last_name_empty), AccountValidator.lastNameError(""))
        assertEquals(UiText.Res(R.string.validation_name_invalid), AccountValidator.firstNameError("Bianca1"))
        assertNotNull(AccountValidator.firstNameError("Bianca1"))
        assertNotNull(AccountValidator.firstNameError("a".repeat(41)))
    }

    @Test
    fun usernameRules() {
        assertNull(AccountValidator.usernameError("bianca.s"))
        assertNull(AccountValidator.usernameError("Bianca_S")) // lower-cased before checking
        assertNull(AccountValidator.usernameError("@bia")) // leading @ ignored
        assertEquals(UiText.Res(R.string.validation_username_invalid), AccountValidator.usernameError("bi"))
        assertNotNull(AccountValidator.usernameError("a".repeat(21)))
        assertNotNull(AccountValidator.usernameError("bianca sava"))
        assertEquals("bianca_s", AccountValidator.normalizeUsername("  @Bianca_S "))
    }

    @Test
    fun emailRules() {
        assertNull(AccountValidator.emailError("b@uni.ro"))
        assertNull(AccountValidator.emailError(" first.last+tag@mail.example.com "))
        listOf("", "b@", "@uni.ro", "b uni.ro", "b@uni").forEach {
            assertEquals(it, UiText.Res(R.string.validation_email_invalid), AccountValidator.emailError(it))
        }
    }

    @Test
    fun passwordNeedsEightCharsALetterAndADigit() {
        assertNull(AccountValidator.passwordError("secret12"))
        assertEquals(UiText.Res(R.string.validation_password_rule), AccountValidator.PASSWORD_RULE)
        assertEquals(AccountValidator.PASSWORD_RULE, AccountValidator.passwordError("secret1"))
        assertEquals(AccountValidator.PASSWORD_RULE, AccountValidator.passwordError("secretsecret"))
        assertEquals(AccountValidator.PASSWORD_RULE, AccountValidator.passwordError("12345678"))
    }

    @Test
    fun revtagIsOptionalButValidatedWhenFilled() {
        assertNull(AccountValidator.revtagError(""))
        assertNull(AccountValidator.revtagError("   "))
        assertNull(AccountValidator.revtagError("@raulal96w4"))
        assertEquals(UiText.Res(R.string.revtag_error_too_short), AccountValidator.revtagError("ab"))
    }

    @Test
    fun profileValidationIgnoresPassword() {
        assertTrue(AccountValidator.validateProfile(valid.copy(password = "")).isEmpty())
    }

    @Test
    fun everyBadFieldIsReported() {
        val errors = AccountValidator.validateRegistration(AccountForm(revtag = "x"))
        assertEquals(AccountField.entries.toSet(), errors.keys)
    }
}
