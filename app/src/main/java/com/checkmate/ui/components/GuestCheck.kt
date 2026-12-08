package com.checkmate.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.rotate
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
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "$label, $amount" },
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

/**
 * The rubber "PAID" stamp, pressed onto a slip when everyone has paid.
 * Lands with a small physical overshoot; with animations off it simply appears.
 */
@Composable
fun BoxScope.PaidStamp(visible: Boolean, modifier: Modifier = Modifier, label: String = "PAID") {
    val reducedMotion = rememberReducedMotion()
    val scale = remember { Animatable(if (visible) 1f else 1.6f) }
    val alpha = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        if (visible) {
            if (reducedMotion) {
                scale.snapTo(1f); alpha.animateTo(1f)
            } else {
                scale.snapTo(1.6f)
                alpha.snapTo(0f)
                alpha.animateTo(1f, Motion.press())
                scale.animateTo(1f, Motion.impact())
            }
        } else {
            alpha.animateTo(0f, Motion.standard())
        }
    }
    if (alpha.value <= 0f && !visible) return
    val green = CheckMateTheme.colors.checkGreen
    Text(
        text = label,
        style = MoneyType.large.copy(letterSpacing = MoneyType.eyebrow.letterSpacing),
        color = green,
        modifier = modifier
            .align(Alignment.TopEnd)
            .padding(top = 18.dp, end = 18.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value * 0.9f }
            .rotate(-10f)
            .border(2.5.dp, green, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .semantics { contentDescription = "Everyone has paid" },
    )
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
