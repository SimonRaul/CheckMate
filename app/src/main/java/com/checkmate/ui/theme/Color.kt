package com.checkmate.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * "Guest check" palette.
 *
 * Drawn from the restaurant guest-check pad: pale green paper, green ruled lines,
 * dark ink. Every colour has ONE meaning:
 *   checkGreen  = act / settled   (primary buttons, PAID stamp, progress)
 *   owed        = money still owed to you
 *   error       = something went wrong (never used for money)
 *
 * WCAG contrast measured against `paper` (see docs/DESIGN.md):
 *   light: ink 15.7:1, inkMuted 6.9:1, checkGreen 6.1:1, owed 5.9:1, outline 3.9:1 (non-text)
 *   dark:  ink 13.8:1, inkMuted 7.9:1, checkGreen 9.4:1, owed 9.0:1, outline 5.3:1 (non-text)
 */

// ---- Light ------------------------------------------------------------------
val PaperLight = Color(0xFFF7FAF5) // the guest-check slip (cards, sheets)
val DeskLight = Color(0xFFE9F0E7) // the table the slips lie on (screen background)
val InkLight = Color(0xFF17211C)
val InkMutedLight = Color(0xFF4A5A51)
val RuleLight = Color(0xFFB9CDB8) // dotted leaders, dividers (decorative only)
val OutlineLight = Color(0xFF6B8274) // input borders (non-text, >= 3:1)
val CheckGreenLight = Color(0xFF1D6B48)
val OnCheckGreenLight = Color(0xFFFFFFFF)
val CheckGreenContainerLight = Color(0xFFD3EBDB)
val OnCheckGreenContainerLight = Color(0xFF0A3A25)
val OwedLight = Color(0xFF8F5300)
val OwedContainerLight = Color(0xFFFBE7C6)
val OnOwedContainerLight = Color(0xFF4A2B00)
val ErrorLight = Color(0xFFB3261E)

// ---- Dark -------------------------------------------------------------------
val PaperDark = Color(0xFF18211C)
val DeskDark = Color(0xFF0E1512)
val InkDark = Color(0xFFE4EDE7)
val InkMutedDark = Color(0xFFA6B8AD)
val RuleDark = Color(0xFF34443B)
val OutlineDark = Color(0xFF7F978A)
val CheckGreenDark = Color(0xFF7BD6A6)
val OnCheckGreenDark = Color(0xFF00391F)
val CheckGreenContainerDark = Color(0xFF1F4A35)
val OnCheckGreenContainerDark = Color(0xFFC6EFD6)
val OwedDark = Color(0xFFF2B45E)
val OwedContainerDark = Color(0xFF4A3110)
val OnOwedContainerDark = Color(0xFFFBE7C6)
val ErrorDark = Color(0xFFFFB4AB)

/** Brand roles Material's ColorScheme has no slot for. */
@Immutable
data class CheckMateColors(
    val paper: Color,
    val desk: Color,
    val ink: Color,
    val inkMuted: Color,
    val rule: Color,
    val checkGreen: Color,
    val owed: Color,
    val owedContainer: Color,
    val onOwedContainer: Color,
)

val LightCheckMateColors = CheckMateColors(
    paper = PaperLight, desk = DeskLight, ink = InkLight, inkMuted = InkMutedLight, rule = RuleLight,
    checkGreen = CheckGreenLight, owed = OwedLight, owedContainer = OwedContainerLight,
    onOwedContainer = OnOwedContainerLight,
)

val DarkCheckMateColors = CheckMateColors(
    paper = PaperDark, desk = DeskDark, ink = InkDark, inkMuted = InkMutedDark, rule = RuleDark,
    checkGreen = CheckGreenDark, owed = OwedDark, owedContainer = OwedContainerDark,
    onOwedContainer = OnOwedContainerDark,
)

val LocalCheckMateColors = staticCompositionLocalOf { LightCheckMateColors }

// Avatar backgrounds live in ContactRepository.PALETTE (muted to match; white initials >= 6.1:1).
