package com.checkmate.domain

import com.checkmate.R
import com.checkmate.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Currency

class RevolutLinkBuilderTest {

    @Test
    fun specExample_tenRonIsAmount1000() {
        assertEquals(
            "https://revolut.me/raulal96w4?currency=RON&amount=1000",
            RevolutLinkBuilder.build("raulal96w4", "RON", 1000L),
        )
    }

    @Test
    fun decimalAmountsAreConvertedToMinorUnits() {
        fun link(amount: String) = RevolutLinkBuilder.build("raulal96w4", "RON", BigDecimal(amount))
        assertEquals("https://revolut.me/raulal96w4?currency=RON&amount=1000", link("10.00"))
        assertEquals("https://revolut.me/raulal96w4?currency=RON&amount=2350", link("23.5"))
        assertEquals("https://revolut.me/raulal96w4?currency=RON&amount=7", link("0.07"))
        assertEquals("https://revolut.me/raulal96w4?currency=RON&amount=1235", link("12.345"))
    }

    @Test
    fun amountNeverContainsDecimals() {
        val link = RevolutLinkBuilder.build("ana.pop", "EUR", 4400L)
        val amount = link.substringAfter("amount=")
        assertEquals("4400", amount)
        assertTrue(amount.all { it.isDigit() })
    }

    @Test
    fun revtagAndCurrencyAreNormalised() {
        assertEquals(
            "https://revolut.me/raulal96w4?currency=RON&amount=1000",
            RevolutLinkBuilder.build("  @RaulAl96W4 ", " ron ", 1000L),
        )
    }

    @Test
    fun revtagValidation() {
        assertNull(RevolutLinkBuilder.revtagError("raulal96w4"))
        assertNull(RevolutLinkBuilder.revtagError("@ana_pop.92"))
        assertEquals(UiText.Res(R.string.revtag_error_empty), RevolutLinkBuilder.revtagError(""))
        assertEquals(UiText.Res(R.string.revtag_error_too_long), RevolutLinkBuilder.revtagError("a".repeat(33)))
        assertEquals(UiText.Res(R.string.revtag_error_characters), RevolutLinkBuilder.revtagError("ana pop"))
        assertNotNull(RevolutLinkBuilder.revtagError("@"))
        assertNotNull(RevolutLinkBuilder.revtagError("ab"))
        assertNotNull(RevolutLinkBuilder.revtagError("a".repeat(33)))
        assertNotNull(RevolutLinkBuilder.revtagError("ana pop"))
        assertNotNull(RevolutLinkBuilder.revtagError("ana/../x"))
        assertNotNull(RevolutLinkBuilder.revtagError("ana?amount=1"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroAmountIsRejected() {
        RevolutLinkBuilder.build("raulal96w4", "RON", 0L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeAmountIsRejected() {
        RevolutLinkBuilder.build("raulal96w4", "RON", -100L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidRevtagIsRejected() {
        RevolutLinkBuilder.build("not valid!", "RON", 1000L)
    }

    @Test
    fun currencyValidation() {
        assertTrue(RevolutLinkBuilder.isSupportedCurrency("RON"))
        assertTrue(RevolutLinkBuilder.isSupportedCurrency("eur"))
        assertFalse(RevolutLinkBuilder.isSupportedCurrency("XYZ"))
        assertFalse(RevolutLinkBuilder.isSupportedCurrency("JPY")) // 0 decimals: ×100 would be wrong
        assertFalse(RevolutLinkBuilder.isSupportedCurrency("KWD")) // 3 decimals
        assertNull(RevolutLinkBuilder.buildOrNull("raulal96w4", "JPY", 1000L))
    }

    @Test
    fun everyOfferedCurrencyHasTwoDecimals() {
        RevolutLinkBuilder.SUPPORTED_CURRENCIES.forEach { code ->
            assertEquals(code, 2, Currency.getInstance(code).defaultFractionDigits)
        }
    }

    @Test
    fun buildOrNullReturnsNullWhenRevtagNotSet() {
        assertNull(RevolutLinkBuilder.buildOrNull("", "RON", 1000L))
        assertNotNull(RevolutLinkBuilder.buildOrNull("raulal96w4", "RON", 1000L))
    }
}
