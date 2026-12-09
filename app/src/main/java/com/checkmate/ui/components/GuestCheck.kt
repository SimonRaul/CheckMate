package com.checkmate.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.checkmate.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.checkmate.domain.model.Money
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType
import com.checkmate.ui.theme.Motion
import com.checkmate.ui.theme.rememberReducedMotion

/**
 * Shape of a torn-off guest check: rounded top corners, saw-tooth bottom edge.
 * The signature element of CheckMate's look.
 */
class GuestCheckShape(
    private val corner: Dp = 14.dp,
    private val toothWidth: Dp = 12.dp,
    private val toothHeight: Dp = 5.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { corner.toPx() }
        val tw = with(density) { toothWidth.toPx() }
        val th = with(density) { toothHeight.toPx() }
        val teeth = (size.width / tw).toInt().coerceAtLeast(1)
        val step = size.width / teeth
        val path = Path().apply {
            moveTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(size.width - r, 0f)
            quadraticTo(size.width, 0f, size.width, r)
            lineTo(size.width, size.height - th)
            // Saw-tooth from right to left along the bottom.
            for (i in teeth downTo 1) {
                val x = i * step
                lineTo(x - step / 2, size.height)
                lineTo(x - step, size.height - th)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * A paper slip: the card used across the app for anything that is "part of the bill".
 * [eyebrow] prints a small monospaced header, like the pre-printed "GUEST CHECK" band.
 */
@Composable
fun GuestCheck(
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    eyebrowTrailing: String? = null,
    onClick: (() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CheckMateTheme.colors
    val shape = remember { GuestCheckShape() }
    Box(modifier) {
        Surface(
            shape = shape,
            color = colors.paper,
            contentColor = colors.ink,
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp)) {
                if (eyebrow != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(eyebrow.uppercase(), style = MoneyType.eyebrow, color = colors.checkGreen, modifier = Modifier.weight(1f))
                        if (eyebrowTrailing != null) {
                            Text(eyebrowTrailing.uppercase(), style = MoneyType.eyebrow, color = colors.inkMuted)
                        }
                    }
                    DottedRule(Modifier.padding(top = 6.dp, bottom = 10.dp))
                }
                content()
            }
        }
        overlay()
    }
}

/** A dotted horizontal line, like the perforation on a check. Decorative. */
@Composable
fun DottedRule(modifier: Modifier = Modifier, color: Color = CheckMateTheme.colors.rule) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())),
        )
    }
}

/**
 * A receipt line: `Pizza Margherita ......... 42.50`.
 * The dots lead the eye from the label to its amount, as on a printed check.
 */
@Composable
fun LeaderRow(
    label: String,
    amountMinor: Long,
    modifier: Modifier = Modifier,
    currency: String? = null,
    labelStyle: TextStyle = MoneyType.line,
    amountStyle: TextStyle = MoneyType.line,
    labelColor: Color = CheckMateTheme.colors.ink,
    amountColor: Color = CheckMateTheme.colors.ink,
) {
    val amount = if (currency != null) Money.format(amountMinor, currency) else Money.format(amountMinor)
    val description = stringResource(R.string.components_leader_row_description, label, amount)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        val labelMax = maxWidth * 0.66f
        // Only the dots flex, so every amount ends on the same right edge (a receipt column).
        // The label is capped so a long item name ellipsizes instead of pushing the amount out.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                label,
                style = labelStyle,
                color = labelColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = labelMax),
            )
            DottedRule(Modifier.weight(1f).padding(bottom = 5.dp))
            Text(amount, style = amountStyle, color = amountColor, maxLines = 1)
        }
    }
}

enum class PillTone { Settled, Neutral }

/** Small status label that sits in a row and never overlaps content (UI-1). */
@Composable
fun StatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val colors = CheckMateTheme.colors
    val settled = tone == PillTone.Settled
    Surface(
        color = if (settled) MaterialTheme.colorScheme.primaryContainer else colors.desk,
        contentColor = if (settled) MaterialTheme.colorScheme.onPrimaryContainer else colors.inkMuted,
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (settled) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * The "settled seal" (UI-1): a green circle whose check mark draws itself when the last
 * mate pays, then settles with a small physical overshoot. [animateIn] is false when the
 * check was already settled on opening; with reduced motion it simply appears.
 */
@Composable
fun SettledSeal(animateIn: Boolean, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val reducedMotion = rememberReducedMotion()
    val animate = animateIn && !reducedMotion
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val scale = remember { Animatable(if (animate) 0.6f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) {
            launch { scale.animateTo(1f, Motion.impact()) }
            progress.animateTo(1f, tween(durationMillis = 350, easing = FastOutSlowInEasing))
        }
    }
    val green = CheckMateTheme.colors.checkGreen
    val tick = MaterialTheme.colorScheme.onPrimary
    val description = stringResource(R.string.label_all_settled)
    Canvas(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .semantics { contentDescription = description },
    ) {
        drawCircle(green)
        val path = Path().apply {
            moveTo(this@Canvas.size.width * 0.29f, this@Canvas.size.height * 0.52f)
            lineTo(this@Canvas.size.width * 0.44f, this@Canvas.size.height * 0.67f)
            lineTo(this@Canvas.size.width * 0.73f, this@Canvas.size.height * 0.37f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val drawn = Path()
        measure.getSegment(0f, measure.length * progress.value, drawn, true)
        drawPath(drawn, tick, style = Stroke(width = this@Canvas.size.width * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Avatar with a small green check badge when that mate has paid (UI-1). */
@Composable
fun PaidAvatar(name: String, paid: Boolean, modifier: Modifier = Modifier, colorHex: String? = null) {
    Box(modifier) {
        if (colorHex != null) MateAvatar(name, colorHex = colorHex) else MateAvatar(name)
        if (paid) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(16.dp)
                    .background(CheckMateTheme.colors.paper, CircleShape)
                    .padding(1.5.dp)
                    .background(CheckMateTheme.colors.checkGreen, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(11.dp))
            }
        }
    }
}

/**
 * Click with instant press feedback (apple-design skill §1): the element dips to 97 %
 * the moment a finger lands — not on release — and springs back. Interruptible.
 */
fun Modifier.pressable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = Motion.press(),
        label = "press",
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), enabled = enabled, role = role, onClick = onClick)
}

/** Fixed-width spacer helper for rows. */
@Composable
fun HGap(width: Dp) = Box(Modifier.width(width))
