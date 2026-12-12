
package com.checkmate.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.checkmate.R
import com.checkmate.ui.theme.CheckMateTheme

@Composable
fun PaymentSafetyNotice(
    @StringRes message: Int,
    modifier: Modifier = Modifier,
) {
    val colors = CheckMateTheme.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.owedContainer,
        contentColor = colors.onOwedContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.financial_safety_title
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )

                Text(
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
