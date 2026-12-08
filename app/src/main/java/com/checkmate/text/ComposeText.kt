package com.checkmate.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/** Resolves a [UiText] inside a composable; recomposes when the language changes. */
@Composable
@ReadOnlyComposable
fun UiText.asString(): String {
    LocalConfiguration.current // read so a language change recomposes
    return AndroidStringResolver(LocalContext.current).resolve(this)
}
