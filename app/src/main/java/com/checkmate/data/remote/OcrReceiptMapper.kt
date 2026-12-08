package com.checkmate.data.remote

import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.ReceiptDraft
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Turns Gemini's [OcrReceipt] into an editable [ReceiptDraft].
 * Gemini only *proposes*: anything odd becomes a warning for the Review screen,
 * never a silent change.
 */
object OcrReceiptMapper {

    data class Mapped(val draft: ReceiptDraft, val warnings: List<String>)

    /** Differences up to this many minor units are treated as rounding noise. */
    private const val TOLERANCE_MINOR = 2L

    private val DATE_FORMATS = listOf("yyyy-MM-dd", "dd.MM.yyyy", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy/MM/dd", "dd.MM.yy")
        .map { DateTimeFormatter.ofPattern(it) }

    fun map(
        ocr: OcrReceipt,
        defaultCurrency: String,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        imagePath: String? = null,
        rawJson: String? = null,
    ): Mapped {
        val warnings = mutableListOf<String>()
        val currency = normalizeCurrency(ocr.currency) ?: defaultCurrency

        val items = mutableListOf<DraftItem>()
        var skippedDiscountsMinor = 0L
        ocr.items.forEach { line ->
            val item = toItem(line) ?: return@forEach
            if (item.totalPriceMinor < 0) skippedDiscountsMinor += item.totalPriceMinor else items += item
        }
        if (skippedDiscountsMinor < 0) {
            warnings += "A discount of ${Money.format(-skippedDiscountsMinor, currency)} was left out. " +
                "Lower an item's price to apply it."
        }

        val itemsSum = items.sumOf { it.totalPriceMinor }
        val subtotal = Money.parseToMinor(ocr.subtotal)
        val tax = Money.parseToMinor(ocr.tax)?.takeIf { it > 0 }
        val tip = Money.parseToMinor(ocr.tip)?.takeIf { it > 0 } ?: 0L
        val total = Money.parseToMinor(ocr.total)

        // Tax added on top of the items (US style), rather than included (EU VAT style).
        if (tax != null && total != null && close(itemsSum + tax + tip, total) && !close(itemsSum + tip, total)) {
            items += DraftItem(name = "Tax", unitPriceMinor = tax)
            warnings += "Tax was added as a separate item. Assign it to everyone to share it."
        }

        val newSum = items.sumOf { it.totalPriceMinor }
        val expected = subtotal ?: total?.minus(tip)
        if (expected != null && items.isNotEmpty() && !close(newSum, expected)) {
            warnings += "Items add up to ${Money.format(newSum, currency)} but the receipt says " +
                "${Money.format(expected, currency)}. Check for missing or misread lines."
        }

        val date = parseDate(ocr.date)
        if (ocr.date != null && date == null) warnings += "Couldn't read the date, so today's date was used."

        return Mapped(
            draft = ReceiptDraft(
                merchantName = ocr.merchant?.trim().orEmpty(),
                receiptDate = date?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: nowMillis,
                currency = currency,
                items = items,
                tipMinor = tip,
                imagePath = imagePath,
                ocrRawJson = rawJson,
            ),
            warnings = warnings,
        )
    }

    private fun toItem(line: OcrItem): DraftItem? {
        val name = line.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val quantity = (line.quantity ?: 1).coerceAtLeast(1)
        val unit = Money.parseToMinor(line.unitPrice)
        val total = Money.parseToMinor(line.totalPrice) ?: unit?.times(quantity) ?: return null
        val unitPrice = unit ?: BigDecimal.valueOf(total)
            .divide(BigDecimal.valueOf(quantity.toLong()), 0, RoundingMode.HALF_UP).toLong()
        return DraftItem(name = name, quantity = quantity, unitPriceMinor = unitPrice, totalPriceMinor = total)
    }

    fun normalizeCurrency(raw: String?): String? {
        val code = raw?.trim()?.uppercase() ?: return null
        val mapped = when (code) {
            "LEI", "LEU", "L", "RON." -> "RON"
            "€" -> "EUR"
            "$" -> "USD"
            "£" -> "GBP"
            else -> code
        }
        return mapped.takeIf { RevolutLinkBuilder.isSupportedCurrency(it) }
    }

    fun parseDate(raw: String?): LocalDate? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return DATE_FORMATS.firstNotNullOfOrNull { runCatching { LocalDate.parse(text, it) }.getOrNull() }
    }

    private fun close(a: Long, b: Long) = abs(a - b) <= TOLERANCE_MINOR
}
