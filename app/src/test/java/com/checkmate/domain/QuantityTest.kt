package com.checkmate.domain

import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** FIX-6: quantities in thousandths. */
class QuantityTest {
    @Test
    fun formatsWithoutTrailingZeros() {
        assertEquals("1", Quantity.format(1000))
        assertEquals("0.352", Quantity.format(352))
        assertEquals("2.5", Quantity.format(2500))
        assertEquals("12", Quantity.format(12_000))
    }

    @Test
    fun romanianUsesADecimalCommaThatParsesBack() {
        val ro = Locale.forLanguageTag("ro-RO")
        assertEquals("0,352", Quantity.format(352, ro))
        assertEquals("2", Quantity.format(2000, ro))
        assertEquals(352, Quantity.parse(Quantity.format(352, ro)))
        assertEquals("0,352× Ciolan", Quantity.label(352, "Ciolan", ro))
    }

    @Test
    fun parsesDotOrComma() {
        assertEquals(352, Quantity.parse("0.352"))
        assertEquals(352, Quantity.parse(" 0,352 "))
        assertEquals(2000, Quantity.parse("2"))
        assertNull(Quantity.parse("0"))
        assertNull(Quantity.parse("-1"))
        assertNull(Quantity.parse("0.3521")) // more than 3 decimals
        assertNull(Quantity.parse("abc"))
        assertNull(Quantity.parse("1000")) // over the 999 cap
    }

    @Test
    fun weighedLineTotalRoundsHalfUpToTheBan() {
        assertEquals(6688L, Quantity.lineTotal(19_000, 352)) // 0.352 × 190.00 = 66.88
        assertEquals(3000L, Quantity.lineTotal(1500, 2000))
        assertEquals(19_000L, Quantity.unitPrice(6688, 352))
        assertEquals(6688L, DraftItem(name = "Ciolan", quantityMilli = 352, unitPriceMinor = 19_000).totalPriceMinor)
    }

    @Test
    fun fromGeminiNumber() {
        assertEquals(352, Quantity.fromDouble(0.352))
        assertEquals(1000, Quantity.fromDouble(null))
        assertEquals(1000, Quantity.fromDouble(0.0))
        assertEquals(3000, Quantity.fromDouble(3.0))
    }

    @Test
    fun labels() {
        assertEquals("Pizza", Quantity.label(1000, "Pizza"))
        assertEquals("2× Limonada", Quantity.label(2000, "Limonada"))
        assertEquals("0.352× Ciolan", Quantity.label(352, "Ciolan"))
        assertTrue(Quantity.isWhole(3000))
        assertFalse(Quantity.isWhole(352))
    }
}
