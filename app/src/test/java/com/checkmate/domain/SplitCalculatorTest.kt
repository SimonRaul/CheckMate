package com.checkmate.domain

import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.ReceiptDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SplitCalculatorTest {

    private val me = DraftMate(key = "me", displayName = "Me", isPayer = true)
    private val ana = DraftMate(key = "ana", displayName = "Ana")
    private val bob = DraftMate(key = "bob", displayName = "Bob")

    private fun item(key: String, price: Long, vararg who: Pair<String, Int>) =
        DraftItem(key = key, name = key, unitPriceMinor = price, assignments = who.toMap())

    // ---- allocate -------------------------------------------------------------

    @Test
    fun allocateEvenSplit() {
        assertEquals(listOf(500L, 500L), SplitCalculator.allocate(1000, listOf(1, 1)))
    }

    @Test
    fun allocateThreeWaysGivesLeftoverBanToFirst() {
        assertEquals(listOf(334L, 333L, 333L), SplitCalculator.allocate(1000, listOf(1, 1, 1)))
        assertEquals(listOf(34L, 33L, 33L), SplitCalculator.allocate(100, listOf(1, 1, 1)))
        assertEquals(listOf(1L, 1L, 0L), SplitCalculator.allocate(2, listOf(1, 1, 1)))
    }

    @Test
    fun allocateByWeight() {
        assertEquals(listOf(2000L, 1000L), SplitCalculator.allocate(3000, listOf(2, 1)))
        assertEquals(listOf(667L, 333L), SplitCalculator.allocate(1000, listOf(2, 1)))
    }

    @Test
    fun allocateLargestRemainderWins() {
        // 100 × [5, 3, 2] / 10 has no remainder; 101 → remainders 5,3,2 → first gets +1
        assertEquals(listOf(51L, 30L, 20L), SplitCalculator.allocate(101, listOf(5, 3, 2)))
        // 10 × [1, 2] / 3 = 3.33, 6.67 → the second has the bigger remainder
        assertEquals(listOf(3L, 7L), SplitCalculator.allocate(10, listOf(1, 2)))
    }

    @Test
    fun allocateWithZeroWeightsSplitsEqually() {
        assertEquals(listOf(50L, 50L), SplitCalculator.allocate(100, listOf(0, 0)))
        assertEquals(listOf(100L, 0L), SplitCalculator.allocate(100, listOf(5, 0)))
    }

    @Test
    fun allocateAlwaysSumsToTotal() {
        val random = Random(42)
        repeat(2_000) {
            val total = random.nextLong(0, 1_000_000)
            val weights = List(random.nextInt(1, 8)) { random.nextLong(0, 50) }
            val parts = SplitCalculator.allocate(total, weights)
            assertEquals("total=$total weights=$weights", total, parts.sum())
            assertTrue(parts.all { it >= 0 })
        }
    }

    // ---- tip --------------------------------------------------------------------

    @Test
    fun tipFromPercentRoundsHalfUp() {
        assertEquals(700L, SplitCalculator.tipFromPercent(7000, 10.0))
        assertEquals(1050L, SplitCalculator.tipFromPercent(7000, 15.0))
        assertEquals(124L, SplitCalculator.tipFromPercent(1235, 10.0)) // 123.5 → 124
        assertEquals(0L, SplitCalculator.tipFromPercent(7000, 0.0))
        assertEquals(88L, SplitCalculator.tipFromPercent(1750, 5.0)) // 87.5 → 88
    }

    // ---- calculate ----------------------------------------------------------------

    @Test
    fun calculateWithSharedItemAndProportionalTip() {
        // Pizza 40.00 → Ana; Wine 30.00 → Me + Bob; tip 7.00
        val draft = ReceiptDraft(
            items = listOf(item("pizza", 4000, "ana" to 1), item("wine", 3000, "me" to 1, "bob" to 1)),
            mates = listOf(me, ana, bob),
            tipMinor = 700,
        )
        val result = SplitCalculator.calculate(draft)

        assertTrue(result.isComplete)
        assertEquals(1500L, result.shareFor("me")!!.subtotalMinor)
        assertEquals(4000L, result.shareFor("ana")!!.subtotalMinor)
        assertEquals(1500L, result.shareFor("bob")!!.subtotalMinor)
        assertEquals(150L, result.shareFor("me")!!.tipShareMinor)
        assertEquals(400L, result.shareFor("ana")!!.tipShareMinor)
        assertEquals(150L, result.shareFor("bob")!!.tipShareMinor)
        assertEquals(4400L, result.shareFor("ana")!!.totalMinor)
        assertEquals(7700L, result.shares.sumOf { it.totalMinor })
    }

    @Test
    fun calculateThreeWaySplitKeepsEveryBan() {
        // 100.00 shared by three, 10% tip → 110.00 total
        val draft = ReceiptDraft(
            items = listOf(item("platter", 10000, "me" to 1, "ana" to 1, "bob" to 1)),
            mates = listOf(me, ana, bob),
            tipMinor = SplitCalculator.tipFromPercent(10000, 10.0),
        )
        val result = SplitCalculator.calculate(draft)
        assertEquals(listOf(3334L, 3333L, 3333L), result.shares.map { it.subtotalMinor })
        assertEquals(11000L, result.shares.sumOf { it.totalMinor })
    }

    @Test
    fun calculateWeightedShare() {
        // 3 beers for 30.00: Ana had 2, Bob had 1
        val draft = ReceiptDraft(
            items = listOf(item("beer", 3000, "ana" to 2, "bob" to 1)),
            mates = listOf(ana, bob),
        )
        val result = SplitCalculator.calculate(draft)
        assertEquals(2000L, result.shareFor("ana")!!.totalMinor)
        assertEquals(1000L, result.shareFor("bob")!!.totalMinor)
    }

    @Test
    fun calculateReportsUnassignedItems() {
        val draft = ReceiptDraft(
            items = listOf(item("pizza", 4000, "ana" to 1), item("water", 500)),
            mates = listOf(me, ana),
            tipMinor = 450,
        )
        val result = SplitCalculator.calculate(draft)
        assertFalse(result.isComplete)
        assertEquals(listOf("water"), result.unassignedItemKeys)
        assertEquals(4000L, result.shareFor("ana")!!.subtotalMinor)
        assertEquals(0L, result.shareFor("me")!!.totalMinor)
    }

    @Test
    fun calculateIgnoresAssignmentsToRemovedMates() {
        val draft = ReceiptDraft(
            items = listOf(item("pizza", 4000, "ghost" to 1)),
            mates = listOf(ana),
        )
        assertEquals(listOf("pizza"), SplitCalculator.calculate(draft).unassignedItemKeys)
    }

    @Test
    fun tipOnFreeItemsIsSplitEqually() {
        val draft = ReceiptDraft(
            items = listOf(item("tap water", 0, "ana" to 1, "bob" to 1)),
            mates = listOf(ana, bob),
            tipMinor = 1000,
        )
        assertEquals(listOf(500L, 500L), SplitCalculator.calculate(draft).shares.map { it.tipShareMinor })
    }

    @Test
    fun itemSharesMatchTheMateSubtotal() {
        val draft = ReceiptDraft(
            items = listOf(
                item("pizza", 4250, "ana" to 1),
                item("lemonade", 1800, "me" to 1, "ana" to 1, "bob" to 1),
                item("beer", 1000, "bob" to 2, "ana" to 1),
            ),
            mates = listOf(me, ana, bob),
        )
        assertEquals(listOf(4250L, 600L, 333L), SplitCalculator.itemSharesFor(draft, "ana"))
        assertEquals(listOf(600L, 667L), SplitCalculator.itemSharesFor(draft, "bob"))
        val split = SplitCalculator.calculate(draft)
        for (mate in draft.mates) {
            assertEquals(mate.key, split.shareFor(mate.key)!!.subtotalMinor, SplitCalculator.itemSharesFor(draft, mate.key).sum())
        }
    }

    @Test
    fun sharesAlwaysAddUpToBillWhenComplete() {
        val random = Random(7)
        val mates = List(5) { DraftMate(key = "m$it", displayName = "M$it") }
        repeat(500) {
            val items = List(random.nextInt(1, 10)) { i ->
                val who = mates.shuffled(random).take(random.nextInt(1, mates.size + 1))
                item("i$i", random.nextLong(0, 20_000), *who.map { it.key to random.nextInt(1, 4) }.toTypedArray())
            }
            val subtotal = items.sumOf { it.totalPriceMinor }
            val draft = ReceiptDraft(
                items = items,
                mates = mates,
                tipMinor = SplitCalculator.tipFromPercent(subtotal, random.nextInt(0, 25).toDouble()),
            )
            val result = SplitCalculator.calculate(draft)
            assertTrue(result.isComplete)
            assertEquals(draft.totalMinor, result.shares.sumOf { it.totalMinor })
            assertEquals(draft.tipMinor, result.shares.sumOf { it.tipShareMinor })
        }
    }
}
