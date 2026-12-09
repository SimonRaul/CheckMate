package com.checkmate.data.remote

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Prompt + JSON schema sent with every receipt photo. */
object ReceiptPrompt {

    val TEXT = """
        You are reading a photo of a restaurant or shop receipt.
        Extract every purchased line item.
        Rules:
        - Do NOT include subtotal, total, tax/VAT summary, payment, change, card or loyalty lines as items.
        - quantity is the number of units on that line (default 1). Weighed items keep their decimals, e.g. 0.352.
        - Copy prices exactly as printed, using '.' as the decimal separator and no currency symbols.
        - total_price is the line total (quantity x unit price) as printed.
        - Discounts may be listed as items with a negative total_price.
        - date must be YYYY-MM-DD. currency must be an ISO-4217 code (Romanian "lei"/"LEI" is RON).
        - tip is only a tip/service charge that is part of the printed total.
        - A "suggested tip", "sugestie bacsis"/"sugestie bacșiș" or "tips not included" line is NOT a tip:
          put that amount in suggested_tip instead, and never add it to tip.
        - Omit any field you cannot read. If the image is not a receipt, return an empty items list.
    """.trimIndent()

    private fun typeOf(type: String) = buildJsonObject { put("type", type) }

    val RESPONSE_SCHEMA: JsonObject = buildJsonObject {
        put("type", "OBJECT")
        putJsonObject("properties") {
            put("merchant", typeOf("STRING"))
            put("date", typeOf("STRING"))
            put("currency", typeOf("STRING"))
            putJsonObject("items") {
                put("type", "ARRAY")
                putJsonObject("items") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        put("name", typeOf("STRING"))
                        put("quantity", typeOf("NUMBER"))
                        put("unit_price", typeOf("STRING"))
                        put("total_price", typeOf("STRING"))
                    }
                    putJsonArray("required") { add("name"); add("total_price") }
                }
            }
            put("subtotal", typeOf("STRING"))
            put("tax", typeOf("STRING"))
            put("tip", typeOf("STRING"))
            put("suggested_tip", typeOf("STRING"))
            put("total", typeOf("STRING"))
        }
        putJsonArray("required") { add("items") }
    }
}
