package com.checkmate.domain

import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import java.math.BigDecimal
import java.math.RoundingMode

/** Output of [SplitCalculator.calculate]. */
data class SplitResult(
    /** One share per mate, in the same order as `draft.mates`. */
    val shares: List<MateShare>,
    val subtotalMinor: Long,
    val tipMinor: Long,
    /** Items with no assignee yet (their cost is not in any share). */
    val unassignedItemKeys: List<String>,
) {
    val totalMinor: Long get() = subtotalMinor + tipMinor

    /** True when every item is assigned, i.e. shares add up to the whole bill. */
    val isComplete: Boolean get() = unassignedItemKeys.isEmpty()

    fun shareFor(mateKey: String): MateShare? = shares.firstOrNull { it.mateKey == mateKey }
}

/**
 * Splits a receipt between mates. Pure Kotlin, no Android, all integer maths.
 *
 * 1. Each item's price is divided between its assignees by share weight.
 * 2. A mate's subtotal is the sum of their item shares.
 * 3. The tip is divided in proportion to each mate's subtotal.
 * 4. Every division uses the largest-remainder method, so the parts always add
 *    up exactly to the whole (no lost or invented bani).
 */
object SplitCalculator {

    /** round(subtotal × percent / 100), half-up. 10% of 70.00 → 7.00. */
    fun tipFromPercent(subtotalMinor: Long, percent: Double): Long {
        require(percent >= 0) { "Tip percent must not be negative" }
        return BigDecimal.valueOf(subtotalMinor)
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Splits [total] into parts proportional to [weights] that sum exactly to [total].
     * Largest-remainder (Hamilton) method; ties go to the earlier index, so the result
     * is deterministic. Example: allocate(1000, [1, 1, 1]) = [334, 333, 333].
     * If every weight is 0 the total is split equally.
     */
    fun allocate(total: Long, weights: List<Long>): List<Long> {
        require(total >= 0) { "Total must not be negative" }
        require(weights.isNotEmpty()) { "Need at least one weight" }
        require(weights.all { it >= 0 }) { "Weights must not be negative" }

        val w = if (weights.all { it == 0L }) List(weights.size) { 1L } else weights
        val weightSum = w.sum()

        val base = LongArray(w.size)
        val remainders = LongArray(w.size)
        for (i in w.indices) {
            val product = Math.multiplyExact(total, w[i])
            base[i] = product / weightSum
            remainders[i] = product % weightSum
        }
        var leftover = total - base.sum()
        // Hand out the leftover units, largest remainder first (stable on ties).
        val order = w.indices.sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
        for (i in order) {
            if (leftover == 0L) break
            if (w[i] == 0L) continue
            base[i] += 1
            leftover -= 1
        }
        return base.toList()
    }

    /**
     * This mate's exact share of each item they are on, in item order
     * (e.g. ⅓ of an 18.00 Limonada → 600). Same allocation as [calculate],
     * so the values always add up to the mate's subtotal.
     */
    fun itemSharesFor(draft: ReceiptDraft, mateKey: String): List<Long> {
        val index = draft.mates.withIndex().associate { (i, m) -> m.key to i }
        return draft.items.mapNotNull { item ->
            val assignees = item.assignments.filter { (key, weight) -> key in index && weight > 0 }
                .entries.sortedBy { index.getValue(it.key) }
            val pos = assignees.indexOfFirst { it.key == mateKey }
            if (pos < 0) null else allocate(item.totalPriceMinor, assignees.map { it.value.toLong() })[pos]
        }
    }

    /**
     * Computes every mate's share of [draft]. Works on partial drafts too
     * (unassigned items are reported, not split), so the Assign screen can show
     * live totals.
     */
    fun calculate(draft: ReceiptDraft): SplitResult {
        val mateKeys = draft.mates.map { it.key }
        val index = mateKeys.withIndex().associate { (i, key) -> key to i }
        val subtotals = LongArray(mateKeys.size)
        val unassigned = mutableListOf<String>()

        for (item in draft.items) {
            val assignees = item.assignments.filter { (key, weight) -> key in index && weight > 0 }
            if (assignees.isEmpty()) {
                unassigned += item.key
                continue
            }
            // Fixed order (by mate position) so rounding is deterministic.
            val ordered = assignees.entries.sortedBy { index.getValue(it.key) }
            val parts = allocate(item.totalPriceMinor, ordered.map { it.value.toLong() })
            ordered.forEachIndexed { i, entry -> subtotals[index.getValue(entry.key)] += parts[i] }
        }

        val tipShares = if (mateKeys.isEmpty() || draft.tipMinor == 0L) {
            List(mateKeys.size) { 0L }
        } else {
            allocate(draft.tipMinor, subtotals.toList())
        }

        return SplitResult(
            shares = mateKeys.mapIndexed { i, key -> MateShare(key, subtotals[i], tipShares[i]) },
            subtotalMinor = draft.subtotalMinor,
            tipMinor = draft.tipMinor,
            unassignedItemKeys = unassigned,
        )
    }
}
