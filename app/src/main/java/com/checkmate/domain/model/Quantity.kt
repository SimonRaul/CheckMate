package com.checkmate.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Item quantities in thousandths (FIX-6): 1000 = 1, 352 = 0.352 kg of something weighed.
 * Integer maths like money, so 0.352 × 190.00 has no floating-point surprises.
 */
object Quantity {
    const val ONE = 1000
    const val MAX = 999_000

    /** 1000 → "1", 352 → "0.352", 2500 → "2.5" ("0,352" / "2,5" in Romanian; [parse] reads both). */
    fun format(milli: Int, locale: Locale = Locale.getDefault()): String {
        val plain = BigDecimal.valueOf(milli.toLong(), 3).stripTrailingZeros().toPlainString()
        return if (Money.usesDecimalComma(locale)) plain.replace('.', ',') else plain
    }

    /** "0,352" / "0.352" / "2" → thousandths; null when not a positive number with ≤ 3 decimals. */
    fun parse(text: String): Int? {
        val value = text.trim().replace(',', '.').toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0 || value.scale() > 3) return null
        return runCatching { value.movePointRight(3).intValueExact() }.getOrNull()?.takeIf { it <= MAX }
    }

    fun fromDouble(value: Double?): Int =
        value?.let { BigDecimal.valueOf(it).movePointRight(3).setScale(0, RoundingMode.HALF_UP).toInt() }
            ?.takeIf { it > 0 } ?: ONE

    /** unit price × quantity, rounded half-up to the ban: 190.00 × 0.352 = 66.88 */
    fun lineTotal(unitMinor: Long, milli: Int): Long =
        BigDecimal.valueOf(unitMinor).multiply(BigDecimal.valueOf(milli.toLong()))
            .divide(BigDecimal.valueOf(ONE.toLong()), 0, RoundingMode.HALF_UP).toLong()

    /** total ÷ quantity, for bills that print only the line total. */
    fun unitPrice(totalMinor: Long, milli: Int): Long =
        BigDecimal.valueOf(totalMinor).multiply(BigDecimal.valueOf(ONE.toLong()))
            .divide(BigDecimal.valueOf(milli.toLong()), 0, RoundingMode.HALF_UP).toLong()

    fun isWhole(milli: Int) = milli % ONE == 0

    /** "2× Limonada", "0.352× Ciolan", or just the name for one unit. */
    fun label(milli: Int, name: String, locale: Locale = Locale.getDefault()) =
        if (milli == ONE) name else "${format(milli, locale)}× $name"
}
