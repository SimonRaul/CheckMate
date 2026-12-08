package com.checkmate.domain.auth

import com.checkmate.domain.RevolutLinkBuilder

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
 * the message to show under the field. Pure Kotlin so it is unit-tested on the JVM.
 */
object AccountValidator {
    // Letters in any language (ă â î ș ț included), spaces, hyphen, apostrophe; 1–40 chars.
    private val NAME = Regex("^\\p{L}[\\p{L} '\\-]{0,39}$")
    private val USERNAME = Regex("^[a-z0-9._]{3,20}$")

    // Same pattern as android.util.Patterns.EMAIL_ADDRESS, inlined so it runs in JVM tests.
    private val EMAIL = Regex(
        "[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+",
    )

    const val USERNAME_TAKEN = "That username is taken"
    const val EMAIL_TAKEN = "An account with this email already exists"
    const val PASSWORD_RULE = "At least 8 characters, with a letter and a number"

    fun normalizeUsername(input: String) = input.trim().removePrefix("@").lowercase()
    fun normalizeEmail(input: String) = input.trim()
    fun normalizeName(input: String) = input.trim().replace(Regex("\\s+"), " ")

    fun firstNameError(input: String): String? = nameError(input, "Enter your first name")
    fun lastNameError(input: String): String? = nameError(input, "Enter your last name")

    private fun nameError(input: String, emptyMessage: String): String? {
        val name = normalizeName(input)
        return when {
            name.isEmpty() -> emptyMessage
            !NAME.matches(name) -> "Use letters, spaces, - or ' (up to 40)"
            else -> null
        }
    }

    fun usernameError(input: String): String? =
        if (USERNAME.matches(normalizeUsername(input))) null else "3–20 letters, numbers, . or _"

    fun emailError(input: String): String? =
        if (EMAIL.matches(normalizeEmail(input))) null else "Enter a valid email"

    fun passwordError(input: String): String? =
        if (input.length >= 8 && input.any { it.isLetter() } && input.any { it.isDigit() }) null else PASSWORD_RULE

    /** Optional: blank is valid; otherwise the existing Revtag rules apply. */
    fun revtagError(input: String): String? =
        if (input.isBlank()) null else RevolutLinkBuilder.revtagError(input)

    /** All field errors for a full registration form. */
    fun validateRegistration(form: AccountForm): Map<AccountField, String> = buildMap {
        firstNameError(form.firstName)?.let { put(AccountField.FIRST_NAME, it) }
        lastNameError(form.lastName)?.let { put(AccountField.LAST_NAME, it) }
        usernameError(form.username)?.let { put(AccountField.USERNAME, it) }
        emailError(form.email)?.let { put(AccountField.EMAIL, it) }
        passwordError(form.password)?.let { put(AccountField.PASSWORD, it) }
        revtagError(form.revtag)?.let { put(AccountField.REVTAG, it) }
    }

    /** Same as registration, without the password (Edit profile). */
    fun validateProfile(form: AccountForm): Map<AccountField, String> =
        validateRegistration(form.copy(password = "valid1234")) - AccountField.PASSWORD
}
