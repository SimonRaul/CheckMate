package com.checkmate.data.remote

import com.checkmate.R
import com.checkmate.text.MoneyArg
import com.checkmate.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/**
 * Canned Gemini answers modelled on two real Romanian bills (JSON only; the photos hold
 * personal data and stay out of the repo).
 */
class CannedBillsTest {

    private fun map(json: String) = OcrReceiptMapper.map(
        GeminiJson.decodeFromString(OcrReceipt.serializer(), json),
        defaultCurrency = "RON",
        nowMillis = 0L,
        taxItemName = "Tax",
        zone = ZoneOffset.UTC,
    )

    /** FIX-6: weighed items ("0.352 BUC × 190.00 = 66.88") keep their decimal quantity. */
    @Test
    fun foodSudEstWeighedItems() {
        val json = """
            {"merchant":"FOOD SUD EST SRL","date":"2026-11-28","currency":"LEI","items":[
              {"name":"Ciolan afumat","quantity":0.352,"unit_price":"190.00","total_price":"66.88"},
              {"name":"Ceafa de porc","quantity":0.41,"unit_price":"120.00","total_price":"49.20"},
              {"name":"Cartofi prajiti","quantity":2,"unit_price":"14.00","total_price":"28.00"},
              {"name":"Salata de varza","quantity":2,"unit_price":"9.50","total_price":"19.00"},
              {"name":"Mamaliga","quantity":1,"unit_price":"8.00","total_price":"8.00"},
              {"name":"Paine","quantity":3,"unit_price":"2.50","total_price":"7.50"},
              {"name":"Bere Ursus 0.5L","quantity":4,"unit_price":"12.00","total_price":"48.00"},
              {"name":"Limonada","quantity":3,"unit_price":"15.00","total_price":"45.00"},
              {"name":"Apa plata 0.75L","quantity":2,"unit_price":"17.06","total_price":"34.12"}],
             "total":"305.70"}
        """.trimIndent()

        val result = map(json)
        val items = result.draft.items
        assertEquals(9, items.size)
        assertEquals(30_570L, items.sumOf { it.totalPriceMinor })
        assertTrue(result.warnings.toString(), result.warnings.isEmpty())

        val ciolan = items.first()
        assertEquals(352, ciolan.quantityMilli)
        assertEquals(19_000L, ciolan.unitPriceMinor)
        assertEquals(6688L, ciolan.totalPriceMinor)
        assertEquals(410, items[1].quantityMilli)
        assertEquals(2000, items[2].quantityMilli)
    }

    /** FIX-7: "Sugestie bacsis 17.00 lei" is not part of the 123.00 total, so it is not a tip. */
    @Test
    fun laculMoriiSuggestedTipIsNotAdded() {
        val asSuggestion = """
            {"merchant":"Lacul Morii Resort","date":"2026-11-30","currency":"RON","items":[
              {"name":"Pizza Margherita","quantity":1,"unit_price":"38.00","total_price":"38.00"},
              {"name":"Paste Carbonara","quantity":1,"unit_price":"42.00","total_price":"42.00"},
              {"name":"Limonada","quantity":2,"unit_price":"14.00","total_price":"28.00"},
              {"name":"Espresso","quantity":2,"unit_price":"7.50","total_price":"15.00"}],
             "suggested_tip":"17.00","total":"123.00"}
        """.trimIndent()
        // Same bill, but the model put the suggestion in `tip` anyway.
        val misreadAsTip = asSuggestion.replace("\"suggested_tip\"", "\"tip\"")

        for (json in listOf(asSuggestion, misreadAsTip)) {
            val result = map(json)
            assertEquals(0L, result.draft.tipMinor)
            assertEquals(12_300L, result.draft.subtotalMinor)
            assertTrue(result.warnings.toString(), result.warnings.isEmpty())
            assertEquals(
                listOf(UiText.Res(R.string.scan_note_suggested_tip, listOf(MoneyArg(1700, "RON")))),
                result.notes,
            )
        }
    }

    @Test
    fun aTipThatIsPartOfTheTotalIsKept() {
        val json = """
            {"items":[{"name":"Pizza","total_price":"100.00"}],"tip":"10.00","total":"110.00"}
        """.trimIndent()
        val result = map(json)
        assertEquals(1000L, result.draft.tipMinor)
        assertTrue(result.notes.isEmpty())
    }
}
