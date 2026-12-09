package com.checkmate.domain.auth

import com.checkmate.R
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.text.UiText

enum class AccountField { FIRST_NAME, LAST_NAME, USERNAME, EMAIL, PASSWORD, REVTAG }

/** What the person typed on Register / Edit profile. */
data class AccountForm(
    val firstName: String = "",
    val lastName: String = "",
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val revtag: String = "",
)

/**
 * Field rules for Register and Edit profile (AUTH-2). Returns null when valid, otherwise
 * the message to show under the field, as a [UiText] the ViewModel resolves (L10N-1).
 * Pure Kotlin so it is unit-tested on the JVM.
 */
object AccountValidator {
    // Letters in any language (ă â î ș ț included), spaces, hyphen, apostrophe; 1–40 chars.
    private val NAME = Regex("^\\p{L}[\\p{L} '\\-]{0,39}$")
    private val USERNAME = Regex("^[a-z0-9._]{3,20}$")

    // Same pattern as android.util.Patterns.EMAIL_ADDRESS, inlined so it runs in JVM tests.
    private val EMAIL = Regex(
        "[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+",
    )

    val USERNAME_TAKEN: UiText = UiText.Res(R.string.validation_username_taken)
    val EMAIL_TAKEN: UiText = UiText.Res(R.string.validation_email_taken)
    val PASSWORD_RULE: UiText = UiText.Res(R.string.validation_password_rule)

    fun normalizeUsername(input: String) = input.trim().removePrefix("@").lowercase()
    fun normalizeEmail(input: String) = input.trim()
    fun normalizeName(input: String) = input.trim().replace(Regex("\\s+"), " ")

    fun firstNameError(input: String): UiText? = nameError(input, UiText.Res(R.string.validation_first_name_empty))
    fun lastNameError(input: String): UiText? = nameError(input, UiText.Res(R.string.validation_last_name_empty))

    private fun nameError(input: String, emptyMessage: UiText): UiText? {
        val name = normalizeName(input)
        return when {
            name.isEmpty() -> emptyMessage
            !NAME.matches(name) -> UiText.Res(R.string.validation_name_invalid)
            else -> null
        }
    }

    fun usernameError(input: String): UiText? =
        if (USERNAME.matches(normalizeUsername(input))) null else UiText.Res(R.string.validation_username_invalid)

    fun emailError(input: String): UiText? =
        if (EMAIL.matches(normalizeEmail(input))) null else UiText.Res(R.string.validation_email_invalid)

    fun passwordError(input: String): UiText? =
        if (input.length >= 8 && input.any { it.isLetter() } && input.any { it.isDigit() }) null else PASSWORD_RULE

    /** Optional: blank is valid; otherwise the existing Revtag rules apply. */
    fun revtagError(input: String): UiText? =
        if (input.isBlank()) null else RevolutLinkBuilder.revtagError(input)

    /** All field errors for a full registration form. */
    fun validateRegistration(form: AccountForm): Map<AccountField, UiText> = buildMap {
        firstNameError(form.firstName)?.let { put(AccountField.FIRST_NAME, it) }
        lastNameError(form.lastName)?.let { put(AccountField.LAST_NAME, it) }
        usernameError(form.username)?.let { put(AccountField.USERNAME, it) }
        emailError(form.email)?.let { put(AccountField.EMAIL, it) }
        passwordError(form.password)?.let { put(AccountField.PASSWORD, it) }
        revtagError(form.revtag)?.let { put(AccountField.REVTAG, it) }
    }

    /** Same as registration, without the password (Edit profile). */
    fun validateProfile(form: AccountForm): Map<AccountField, UiText> =
        validateRegistration(form.copy(password = "valid1234")) - AccountField.PASSWORD
}
