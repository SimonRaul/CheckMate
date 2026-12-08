package com.checkmate.ui.newreceipt

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.checkmate.R

/** FIX-3 / FIX-10: leaving a check with work in it is always a deliberate choice. */
@Composable
fun DiscardCheckDialog(onDiscard: () -> Unit, onKeepEditing: () -> Unit, editing: Boolean = false) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(if (editing) R.string.discard_title_editing else R.string.discard_title_new)) },
        text = { Text(stringResource(if (editing) R.string.discard_text_editing else R.string.discard_text_new)) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.action_discard), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onKeepEditing) { Text(stringResource(R.string.action_keep_editing)) } },
    )
}
