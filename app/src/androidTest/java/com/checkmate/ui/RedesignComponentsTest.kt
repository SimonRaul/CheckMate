package com.checkmate.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.LeaderRow
import com.checkmate.ui.detail.MateRow
import com.checkmate.ui.detail.SettlementStatus
import com.checkmate.ui.theme.CheckMateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI checks for the redesigned components, run on a device (no flaky screen taps). */
@RunWith(AndroidJUnit4::class)
class RedesignComponentsTest {

    @get:Rule val compose = createComposeRule()

    private fun mate(paid: Boolean) = MateEntity(
        id = 7, receiptId = 1, displayName = "Ana", subtotalMinor = 4850, tipShareMinor = 485,
        amountOwedMinor = 5335, isPaid = paid,
    )

    @Test
    fun paidToggleIsOneLabelledSwitchThatFlips() {
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            CheckMateTheme {
                var paid by remember { mutableStateOf(false) }
                MateRow(mate(paid), "RON", canResend = false, onPaidChange = { paid = it; changes += it }, onResend = {})
            }
        }
        val toggle = compose.onNodeWithContentDescription("Ana paid")
        toggle.assertIsOff()
        compose.onNodeWithText("Not paid").assertExists()

        toggle.performClick()
        toggle.assertIsOn()
        compose.onNodeWithText("Paid").assertExists()

        toggle.performClick()
        toggle.assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun settledIndicatorShowsOnlyWhenEveryoneHasPaid() {
        var paid by mutableStateOf(1)
        compose.setContent {
            CheckMateTheme {
                SettlementStatus(
                    totalMinor = 12375, currency = "RON", paidCount = paid, owingCount = 2,
                    paidBackAt = 1_800_000_000_000L, progress = paid / 2f,
                )
            }
        }
        compose.onNodeWithContentDescription("All settled").assertDoesNotExist()
        compose.onNodeWithText("1 of 2 paid").assertExists()
        paid = 2
        compose.waitForIdle()
        compose.onNodeWithContentDescription("All settled").assertExists()
        compose.onNodeWithText("Paid back on", substring = true).assertExists()
    }

    @Test
    fun paidMateShowsWhenTheyPaid() {
        compose.setContent {
            CheckMateTheme {
                MateRow(mate(true).copy(paidAt = 1_800_000_000_000L), "RON", canResend = false, onPaidChange = {}, onResend = {})
            }
        }
        compose.onNodeWithText("Paid ", substring = true).assertExists()
    }

    @Test
    fun leaderRowReadsAsOneSentenceForScreenReaders() {
        compose.setContent { CheckMateTheme { LeaderRow("Pizza Margherita", 4250, currency = "RON") } }
        compose.onNodeWithContentDescription("Pizza Margherita, 42.50 RON").assertExists()
    }
}
