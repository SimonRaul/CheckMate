package com.checkmate.data.remote

import com.checkmate.R
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.Quantity
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.text.MoneyArg
import com.checkmate.text.UiText
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Turns Gemini's [OcrReceipt] into an editable [ReceiptDraft].
 * Gemini only *proposes*: anything odd becomes a warning for the Review screen,
 * never a silent change. Warnings and notes are [UiText] (L10N-1); the ViewModel resolves them.
 */
object OcrReceiptMapper {

    data class Mapped(val draft: ReceiptDraft, val warnings: List<UiText>, val notes: List<UiText> = emptyList())

    /** Differences up to this many minor units are treated as rounding noise. */
    private const val TOLERANCE_MINOR = 2L

    private val DATE_FORMATS = listOf("yyyy-MM-dd", "dd.MM.yyyy", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy/MM/dd", "dd.MM.yy")
        .map { DateTimeFormatter.ofPattern(it) }

    /** @param taxItemName name of the item added for tax charged on top ("Tax"), in the app's language. */
    fun map(
        ocr: OcrReceipt,
        defaultCurrency: String,
        nowMillis: Long,
        taxItemName: String,
        zone: ZoneId = ZoneId.systemDefault(),
        imagePath: String? = null,
        rawJson: String? = null,
    ): Mapped {
        val warnings = mutableListOf<UiText>()
        val currency = normalizeCurrency(ocr.currency) ?: defaultCurrency

        val items = mutableListOf<DraftItem>()
        var skippedDiscountsMinor = 0L
        ocr.items.forEach { line ->
            val item = toItem(line) ?: return@forEach
            if (item.totalPriceMinor < 0) skippedDiscountsMinor += item.totalPriceMinor else items += item
        }
        if (skippedDiscountsMinor < 0) {
            warnings += UiText.Res(R.string.scan_warning_discount_left_out, listOf(MoneyArg(-skippedDiscountsMinor, currency)))
        }

        val itemsSum = items.sumOf { it.totalPriceMinor }
        val subtotal = Money.parseToMinor(ocr.subtotal)
        val tax = Money.parseToMinor(ocr.tax)?.takeIf { it > 0 }
        val printedTip = Money.parseToMinor(ocr.tip)?.takeIf { it > 0 } ?: 0L
        val total = Money.parseToMinor(ocr.total)

        // FIX-7: keep a printed tip only when it is part of the total. A tip the bill merely
        // suggests ("Sugestie bacsis 17.00") is shown as a note and left for the user to decide.
        val tipIsCharged = printedTip > 0 && (total == null || close(itemsSum + printedTip, total) ||
            (tax != null && close(itemsSum + tax + printedTip, total)))
        val tip = if (tipIsCharged) printedTip else 0L
        val suggested = Money.parseToMinor(ocr.suggestedTip)?.takeIf { it > 0 }
            ?: printedTip.takeIf { it > 0 && !tipIsCharged }
        val notes = listOfNotNull(
            suggested?.let { UiText.Res(R.string.scan_note_suggested_tip, listOf(MoneyArg(it, currency))) },
        )

        // Tax added on top of the items (US style), rather than included (EU VAT style).
        if (tax != null && total != null && close(itemsSum + tax + tip, total) && !close(itemsSum + tip, total)) {
            items += DraftItem(name = taxItemName, unitPriceMinor = tax)
            warnings += UiText.Res(R.string.scan_warning_tax_item)
        }

        val newSum = items.sumOf { it.totalPriceMinor }
        val expected = subtotal ?: total?.minus(tip)
        if (expected != null && items.isNotEmpty() && !close(newSum, expected)) {
            warnings += UiText.Res(
                R.string.scan_warning_items_mismatch,
                listOf(MoneyArg(newSum, currency), MoneyArg(expected, currency)),
            )
        }

        val date = parseDate(ocr.date)
        if (ocr.date != null && date == null) warnings += UiText.Res(R.string.scan_warning_date_unreadable)

        return Mapped(
            draft = ReceiptDraft(
                merchantName = cleanMerchantName(ocr.merchant),
                receiptDate = date?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: nowMillis,
                currency = currency,
                items = items,
                tipMinor = tip,
                imagePath = imagePath,
                ocrRawJson = rawJson,
            ),
            warnings = warnings,
            notes = notes,
        )
    }

    private fun toItem(line: OcrItem): DraftItem? {
        val name = line.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val quantity = Quantity.fromDouble(line.quantity)
        val unit = Money.parseToMinor(line.unitPrice)
        // The printed line total is the source of truth for splitting (FIX-6).
        val total = Money.parseToMinor(line.totalPrice) ?: unit?.let { Quantity.lineTotal(it, quantity) } ?: return null
        val unitPrice = unit ?: Quantity.unitPrice(total, quantity)
        return DraftItem(name = name, quantityMilli = quantity, unitPriceMinor = unitPrice, totalPriceMinor = total)
    }

    /** "SRL", "S.R.L.", "SA", "S.A.", "LLC", "Ltd" at the end of a printed merchant name. */
    private val LEGAL_SUFFIX = Regex("""[\s,.-]+(S\.?\s?R\.?\s?L\.?|S\.?\s?A\.?|LLC\.?|L\.L\.C\.?|LTD\.?)$""", RegexOption.IGNORE_CASE)

    /**
     * UI-5: "TRATTORIA ROMA SRL" → "Trattoria Roma". Names printed in one case are title-cased;
     * names that already mix cases ("McDonald's") are left alone apart from the suffix.
     */
    fun cleanMerchantName(raw: String?): String {
        var name = raw?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        while (true) {
            val stripped = name.replace(LEGAL_SUFFIX, "").trim()
            if (stripped == name || stripped.isEmpty()) break
            name = stripped
        }
        val letters = name.filter { it.isLetter() }
        val oneCase = letters.isNotEmpty() && (letters.all { it.isUpperCase() } || letters.all { it.isLowerCase() })
        if (!oneCase) return name
        return name.lowercase().split(" ").joinToString(" ") { word ->
            word.split("-").joinToString("-") { part -> part.replaceFirstChar { it.titlecase() } }
        }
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
