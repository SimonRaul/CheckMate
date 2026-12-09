package com.checkmate.domain.model

import java.util.UUID

/**
 * In-memory receipt being built in the Scan → Review → Assign → Summary flow.
 * Nothing touches the database until the user taps Save.
 * Items and mates are linked by stable string [key]s because they have no DB ids yet.
 */
data class ReceiptDraft(
    val merchantName: String = "",
    val receiptDate: Long = System.currentTimeMillis(),
    val currency: String = "RON",
    val items: List<DraftItem> = emptyList(),
    val mates: List<DraftMate> = emptyList(),
    val tipMinor: Long = 0,
    /** Non-null when the tip was picked as a percentage. */
    val tipPercent: Double? = null,
    val imagePath: String? = null,
    val ocrRawJson: String? = null,
    val note: String? = null,
) {
    val subtotalMinor: Long get() = items.sumOf { it.totalPriceMinor }
    val totalMinor: Long get() = subtotalMinor + tipMinor
}

data class DraftItem(
    val key: String = UUID.randomUUID().toString(),
    val name: String,
    /** Thousandths: 1000 = 1, 352 = 0.352 (weighed items, FIX-6). */
    val quantityMilli: Int = Quantity.ONE,
    val unitPriceMinor: Long,
    val totalPriceMinor: Long = Quantity.lineTotal(unitPriceMinor, quantityMilli),
    /** mate key → share weight (1 = equal share). Empty = not assigned yet. */
    val assignments: Map<String, Int> = emptyMap(),
)

data class DraftMate(
    val key: String = UUID.randomUUID().toString(),
    val displayName: String,
    /** True for the app user, who paid the bill. */
    val isPayer: Boolean = false,
    /** Set when picked from saved contacts. */
    val contactId: Long? = null,
)

/** Result of the split for one mate (produced by SplitCalculator). */
data class MateShare(
    val mateKey: String,
    val subtotalMinor: Long,
    val tipShareMinor: Long,
) {
    val totalMinor: Long get() = subtotalMinor + tipShareMinor
}
