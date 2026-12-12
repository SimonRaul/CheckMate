
package com.checkmate.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.checkmate.R

@Composable
fun FinancialDisclaimerDialog(
    mandatory: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var acknowledged by rememberSaveable {
        mutableStateOf(false)
    }

    AlertDialog(
        onDismissRequest = {
            if (!mandatory) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = !mandatory,
        ),
        icon = {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                stringResource(
                    R.string.financial_disclaimer_title
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(
                        R.string.financial_disclaimer_intro
                    )
                )

                val points = listOf(
                    R.string.financial_disclaimer_accuracy,
                    R.string.financial_disclaimer_payments,
                    R.string.financial_disclaimer_recipient,
                    R.string.financial_disclaimer_security,
                    R.string.financial_disclaimer_paid_status,
                    R.string.financial_disclaimer_responsibility,
                )

                points.forEach { resource ->
                    Text(
                        text = "• ${stringResource(resource)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                if (mandatory) {
                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = acknowledged,
                                role = Role.Checkbox,
                                onValueChange = {
                                    acknowledged = it
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = null,
                        )

                        Text(
                            stringResource(
                                R.string.financial_disclaimer_acknowledge
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !mandatory || acknowledged,
            ) {
                Text(
                    stringResource(
                        if (mandatory)
                            R.string.financial_disclaimer_continue
                        else
                            R.string.financial_disclaimer_close
                    )
                )
            }
        },
        dismissButton = {
            if (mandatory) {
                TextButton(onClick = onDismiss) {
                    Text(
                        stringResource(
                            R.string.financial_disclaimer_exit
                        )
                    )
                }
            }
        },
    )
}
