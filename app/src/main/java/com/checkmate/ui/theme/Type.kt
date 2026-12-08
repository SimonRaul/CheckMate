package com.checkmate.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val CheckMateTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        // Used for money amounts: tabular figures keep columns aligned.
        labelLarge = labelLarge.merge(TextStyle(fontFeatureSettings = "tnum", fontSize = 15.sp)),
    )
}
