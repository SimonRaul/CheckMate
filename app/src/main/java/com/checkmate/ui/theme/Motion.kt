package com.checkmate.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.pow

/*
 * Motion tokens (apple-design skill §4, "Behavior over animation — use springs").
 *
 * Apple describes springs with two numbers: dampingRatio (1.0 = no overshoot) and
 * response (seconds to reach the target). Compose takes dampingRatio + stiffness, and
 * stiffness = (2π / response)² for a unit mass.
 *
 * Springs start from the current on-screen value, so every animation here can be
 * interrupted and reversed mid-flight (§3).
 */
object Motion {
    fun stiffnessFor(responseSeconds: Float): Float = (2 * PI / responseSeconds).pow(2).toFloat()

    /** Default UI motion: critically damped, response 0.35 s. No overshoot. */
    fun <T> standard(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = stiffnessFor(0.35f))

    /** Press feedback: fast and critically damped (response 0.15 s). */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = stiffnessFor(0.15f))

    /** A physical impact (the PAID stamp landing): slight overshoot, damping 0.7. */
    fun <T> impact(): SpringSpec<T> = spring(dampingRatio = 0.7f, stiffness = stiffnessFor(0.3f))

    /** Used when the user turned animations off: settle immediately. */
    fun <T> instant(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh * 10)
}

/**
 * True when the user removed animations (Settings › Accessibility › Remove animations,
 * which sets the animator duration scale to 0). Android's equivalent of
 * prefers-reduced-motion (§14): motion is replaced by cross-fades, never by nothing.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
