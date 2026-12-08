package com.checkmate.data.remote

import com.checkmate.R
import com.checkmate.text.MoneyArg
import com.checkmate.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class OcrReceiptMapperTest {

    private val utc = ZoneOffset.UTC
    private val now = 1_700_000_000_000L

    private fun map(ocr: OcrReceipt) = OcrReceiptMapper.map(ocr, defaultCurrency = "RON", nowMillis = now, taxItemName = "Tax", zone = utc)

    @Test
    fun romanianReceiptWithCommaDecimals() {
        val result = map(
            OcrReceipt(
                merchant = " Trattoria Roma ",
                date = "11.11.2026",
                currency = "lei",
                items = listOf(
                    OcrItem("Pizza Diavola", 1.0, "42,50", "42,50"),
                    OcrItem("Limonada", 2.0, "15,00", "30,00"),
                ),
                total = "72,50",
            ),
        )
        val d = result.draft
        assertEquals("Trattoria Roma", d.merchantName)
        assertEquals("RON", d.currency)
        assertEquals(LocalDate.of(2026, 11, 11).atStartOfDay(utc).toInstant().toEpochMilli(), d.receiptDate)
        assertEquals(listOf(4250L, 3000L), d.items.map { it.totalPriceMinor })
        assertEquals(1500L, d.items[1].unitPriceMinor)
        assertEquals(2000, d.items[1].quantityMilli)
        assertTrue(result.warnings.toString(), result.warnings.isEmpty())
    }

    @Test
    fun missingLineTotalIsComputedFromUnitPrice() {
        val item = map(OcrReceipt(items = listOf(OcrItem("Beer", 3.0, "5.00", null)))).draft.items.single()
        assertEquals(1500L, item.totalPriceMinor)
        assertEquals(500L, item.unitPriceMinor)
    }

    @Test
    fun missingUnitPriceIsDerivedFromTotal() {
        val item = map(OcrReceipt(items = listOf(OcrItem("Tea", 3.0, null, "10.00")))).draft.items.single()
        assertEquals(333L, item.unitPriceMinor)
        assertEquals(1000L, item.totalPriceMinor)
    }

    @Test
    fun linesWithoutNameOrPriceAreDropped() {
        val items = map(
            OcrReceipt(items = listOf(OcrItem(" ", 1.0, "5", "5"), OcrItem("Soup", 1.0, null, null), OcrItem("Salad", 1.0, "20", "20"))),
        ).draft.items
        assertEquals(listOf("Salad"), items.map { it.name })
    }

    @Test
    fun mismatchWithPrintedTotalIsAWarning() {
        val result = map(OcrReceipt(items = listOf(OcrItem("Pizza", 1.0, "40", "40")), total = "55.00"))
        assertEquals(
            listOf(UiText.Res(R.string.scan_warning_items_mismatch, listOf(MoneyArg(4000, "RON"), MoneyArg(5500, "RON")))),
            result.warnings,
        )
    }

    @Test
    fun includedVatDoesNotAddATaxItem() {
        // EU style: VAT is a summary line already included in the prices.
        val result = map(OcrReceipt(items = listOf(OcrItem("Pizza", 1.0, "40", "40")), tax = "6.39", total = "40.00"))
        assertEquals(listOf("Pizza"), result.draft.items.map { it.name })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun taxAddedOnTopBecomesAnItem() {
        // US style: subtotal 40 + tax 3.20 = total 43.20
        val result = OcrReceiptMapper.map(
            OcrReceipt(currency = "USD", items = listOf(OcrItem("Burger", 1.0, "40", "40")), tax = "3.20", total = "43.20"),
            defaultCurrency = "RON", nowMillis = now, taxItemName = "Taxe", zone = utc,
        )
        // The item is named in the app's language (the parser passes the resource).
        assertEquals(listOf("Burger", "Taxe"), result.draft.items.map { it.name })
        assertEquals(320L, result.draft.items[1].totalPriceMinor)
        assertEquals("USD", result.draft.currency)
        assertEquals(listOf(UiText.Res(R.string.scan_warning_tax_item)), result.warnings)
    }

    @Test
    fun printedTipIsUsedAndExcludedFromItemCheck() {
        val result = map(OcrReceipt(items = listOf(OcrItem("Pasta", 1.0, "50", "50")), tip = "5.00", total = "55.00"))
        assertEquals(500L, result.draft.tipMinor)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun discountsAreLeftOutWithAWarning() {
        val result = map(OcrReceipt(items = listOf(OcrItem("Pizza", 1.0, "40", "40"), OcrItem("Happy hour", 1.0, "-5", "-5"))))
        assertEquals(listOf("Pizza"), result.draft.items.map { it.name })
        assertEquals(
            UiText.Res(R.string.scan_warning_discount_left_out, listOf(MoneyArg(500, "RON"))),
            result.warnings.single(),
        )
    }

    @Test
    fun unknownCurrencyFallsBackToDefault() {
        assertEquals("RON", map(OcrReceipt(currency = "JPY", items = listOf(OcrItem("A", 1.0, "1", "1")))).draft.currency)
        assertEquals("RON", map(OcrReceipt(currency = "???", items = listOf(OcrItem("A", 1.0, "1", "1")))).draft.currency)
        assertEquals("EUR", map(OcrReceipt(currency = "€", items = listOf(OcrItem("A", 1.0, "1", "1")))).draft.currency)
    }

    @Test
    fun unreadableDateUsesNowWithWarning() {
        val result = map(OcrReceipt(date = "yesterday-ish", items = listOf(OcrItem("A", 1.0, "1", "1"))))
        assertEquals(now, result.draft.receiptDate)
        assertEquals(UiText.Res(R.string.scan_warning_date_unreadable), result.warnings.single())
    }

    @Test
    fun dateFormats() {
        val expected = LocalDate.of(2026, 3, 7)
        listOf("2026-03-07", "07.03.2026", "07/03/2026", "07-03-2026", "2026/03/07", "07.03.26").forEach {
            assertEquals(it, expected, OcrReceiptMapper.parseDate(it))
        }
        assertNull(OcrReceiptMapper.parseDate(""))
    }

    @Test
    fun merchantNamesAreCleaned() {
        assertEquals("Trattoria Roma", OcrReceiptMapper.cleanMerchantName("TRATTORIA ROMA SRL"))
        assertEquals("Food Sud Est", OcrReceiptMapper.cleanMerchantName("FOOD SUD EST S.R.L."))
        assertEquals("Mega Image", OcrReceiptMapper.cleanMerchantName("MEGA IMAGE SA"))
        assertEquals("Kaufland Romania", OcrReceiptMapper.cleanMerchantName("KAUFLAND ROMANIA S.A."))
        assertEquals("Joe's Diner", OcrReceiptMapper.cleanMerchantName("JOE'S DINER LLC"))
        assertEquals("Pret A Manger", OcrReceiptMapper.cleanMerchantName("pret a manger ltd"))
        assertEquals("Casa Ioana", OcrReceiptMapper.cleanMerchantName("CASA IOANA")) // "SA" inside a word stays
        assertEquals("McDonald's", OcrReceiptMapper.cleanMerchantName("McDonald's SRL")) // mixed case kept
        assertEquals("Bistro Ro-Ma", OcrReceiptMapper.cleanMerchantName("BISTRO RO-MA, SRL"))
        assertEquals("Srl", OcrReceiptMapper.cleanMerchantName("SRL")) // never strips to nothing
        assertEquals("", OcrReceiptMapper.cleanMerchantName(null))
    }

    @Test
    fun mappedDraftUsesTheCleanName() {
        val d = map(OcrReceipt(merchant = "TRATTORIA ROMA SRL", items = listOf(OcrItem("Pizza", 1.0, "40.00", "40.00")))).draft
        assertEquals("Trattoria Roma", d.merchantName)
    }
}
