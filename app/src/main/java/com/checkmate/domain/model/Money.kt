package com.checkmate.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Money helpers. CheckMate stores every amount as a Long number of minor units
 * (bani/cents): 10.00 RON == 1000. Decimals only exist at the edges (OCR text,
 * user input, display), and are always handled with BigDecimal, never Double.
 */
object Money {

    /** 10.00 → 1000, 23.5 → 2350, 12.345 → 1235 (half-up). Value × 100 as an exact integer. */
    fun toMinorUnits(amountMajor: BigDecimal): Long =
        amountMajor.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()

    /** 1000 → 10.00 */
    fun toMajor(minor: Long): BigDecimal = BigDecimal.valueOf(minor, 2)

    /** 1000 → "10.00" (always '.' and 2 decimals: used in messages and links). */
    fun format(minor: Long): String = toMajor(minor).toPlainString()

    /** 1000, "RON" → "10.00 RON" */
    fun format(minor: Long, currency: String): String = "${format(minor)} $currency"

    /**
     * Parses a price as printed on a receipt or typed by the user into minor units.
     * Accepts "12.50", "12,50", "1.234,50", "1,234.50", "RON 12.5", "12 lei", "-3,00".
     * When both '.' and ',' appear, the LAST one is the decimal separator.
     * A single separator followed by exactly 3 digits ("1.234") is a thousands separator.
     * Returns null if the text contains no valid number.
     */
    fun parseToMinor(text: String?): Long? {
        if (text == null) return null
        val negative = text.trim().startsWith("-")
        var s = text.filter { it.isDigit() || it == '.' || it == ',' }
        if (s.isEmpty() || s.none { it.isDigit() }) return null

        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        s = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val decimalSep = if (lastDot > lastComma) '.' else ','
                val groupSep = if (decimalSep == '.') ',' else '.'
                s.replace(groupSep.toString(), "").replace(decimalSep, '.')
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = if (lastDot >= 0) '.' else ','
                val digitsAfter = s.length - s.lastIndexOf(sep) - 1
                val occurrences = s.count { it == sep }
                if (occurrences > 1 || digitsAfter == 3) s.replace(sep.toString(), "")
                else s.replace(sep, '.')
            }
            else -> s
        }
        val value = s.toBigDecimalOrNull() ?: return null
        return runCatching { toMinorUnits(if (negative) value.negate() else value) }.getOrNull()
    }
}
