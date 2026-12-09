package com.checkmate.domain

import com.checkmate.R
import com.checkmate.domain.model.Money
import com.checkmate.text.UiText
import java.math.BigDecimal
import java.net.URLEncoder
import java.util.Currency

/**
 * Builds Revolut payment-request links:
 *
 *     https://revolut.me/{revtag}?currency={currency}&amount={amount}
 *
 * `amount` is an integer in MINOR units (value × 100, no decimals):
 * 10.00 RON → `https://revolut.me/raulal96w4?currency=RON&amount=1000`.
 *
 * Pure JVM (no android.net.Uri) so it is fully unit-testable.
 */
object RevolutLinkBuilder {

    private const val BASE_URL = "https://revolut.me/"

    /** Revtags: 3–32 chars of lowercase letters, digits, '.', '_' (after normalising). */
    private val REVTAG_PATTERN = Regex("^[a-z0-9._]{3,32}$")

    /**
     * Currencies offered in Settings. All use 2 decimal places, which is what the
     * ×100 minor-unit rule assumes (checked by a unit test).
     */
    val SUPPORTED_CURRENCIES = listOf(
        "RON", "EUR", "USD", "GBP", "CHF", "PLN", "CZK", "HUF", "BGN", "SEK", "DKK", "NOK",
    )

    /** "  @RaulAl96W4 " → "raulal96w4" */
    fun normalizeRevtag(input: String): String = input.trim().removePrefix("@").trim().lowercase()

    /** Returns the error to show under the field, or null if the revtag is valid. */
    fun revtagError(input: String): UiText? {
        val tag = normalizeRevtag(input)
        return when {
            tag.isEmpty() -> UiText.Res(R.string.revtag_error_empty)
            tag.length < 3 -> UiText.Res(R.string.revtag_error_too_short)
            tag.length > 32 -> UiText.Res(R.string.revtag_error_too_long)
            !REVTAG_PATTERN.matches(tag) -> UiText.Res(R.string.revtag_error_characters)
            else -> null
        }
    }

    fun isValidRevtag(input: String): Boolean = revtagError(input) == null

    /** True for ISO-4217 codes with 2 decimal places (so ×100 is the correct minor unit). */
    fun isSupportedCurrency(code: String): Boolean {
        val currency = runCatching { Currency.getInstance(code.trim().uppercase()) }.getOrNull()
        return currency != null && currency.defaultFractionDigits == 2
    }

    /**
     * @param amountMinor amount already in minor units (e.g. 1000 for 10.00)
     * @throws IllegalArgumentException for an invalid revtag/currency or a non-positive amount
     */
    fun build(revtag: String, currency: String, amountMinor: Long): String {
        val tag = normalizeRevtag(revtag)
        require(isValidRevtag(tag)) { "Invalid revtag: '$revtag'" }
        val code = currency.trim().uppercase()
        require(isSupportedCurrency(code)) { "Unsupported currency: '$currency'" }
        require(amountMinor > 0) { "Amount must be positive, was $amountMinor" }

        return buildString {
            append(BASE_URL)
            append(encode(tag))
            append("?currency=").append(encode(code))
            append("&amount=").append(amountMinor) // integer, no decimals
        }
    }

    /** Convenience for decimal amounts: 10.00 → amount=1000. */
    fun build(revtag: String, currency: String, amountMajor: BigDecimal): String =
        build(revtag, currency, Money.toMinorUnits(amountMajor))

    /** Like [build] but returns null instead of throwing (e.g. revtag not set yet). */
    fun buildOrNull(revtag: String, currency: String, amountMinor: Long): String? =
        runCatching { build(revtag, currency, amountMinor) }.getOrNull()

    private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8)
}
