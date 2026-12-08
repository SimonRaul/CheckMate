package com.checkmate.domain

import com.checkmate.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {

    @Test
    fun toMinorUnitsMultipliesByHundred() {
        assertEquals(1000L, Money.toMinorUnits(BigDecimal("10.00")))
        assertEquals(1000L, Money.toMinorUnits(BigDecimal("10")))
        assertEquals(2350L, Money.toMinorUnits(BigDecimal("23.5")))
        assertEquals(7L, Money.toMinorUnits(BigDecimal("0.07")))
        assertEquals(0L, Money.toMinorUnits(BigDecimal.ZERO))
    }

    @Test
    fun toMinorUnitsRoundsHalfUp() {
        assertEquals(1235L, Money.toMinorUnits(BigDecimal("12.345")))
        assertEquals(1234L, Money.toMinorUnits(BigDecimal("12.344")))
    }

    @Test
    fun formatAlwaysUsesTwoDecimals() {
        assertEquals("10.00", Money.format(1000))
        assertEquals("0.07", Money.format(7))
        assertEquals("44.00 RON", Money.format(4400, "RON"))
        assertEquals("-3.50", Money.format(-350))
    }

    @Test
    fun parsesReceiptStyleNumbers() {
        assertEquals(1250L, Money.parseToMinor("12.50"))
        assertEquals(1250L, Money.parseToMinor("12,50"))
        assertEquals(1250L, Money.parseToMinor("12.5"))
        assertEquals(1200L, Money.parseToMinor("12"))
        assertEquals(123450L, Money.parseToMinor("1.234,50"))
        assertEquals(123450L, Money.parseToMinor("1,234.50"))
        assertEquals(123400L, Money.parseToMinor("1.234"))
        assertEquals(123456700L, Money.parseToMinor("1.234.567"))
        assertEquals(1250L, Money.parseToMinor("RON 12.50"))
        assertEquals(1250L, Money.parseToMinor("12,50 lei"))
        assertEquals(-300L, Money.parseToMinor("-3,00"))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(Money.parseToMinor(null))
        assertNull(Money.parseToMinor(""))
        assertNull(Money.parseToMinor("abc"))
        assertNull(Money.parseToMinor(".,"))
    }
}
