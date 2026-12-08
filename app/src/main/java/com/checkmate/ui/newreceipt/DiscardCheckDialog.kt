package com.checkmate.ui.newreceipt

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** FIX-3 / FIX-10: leaving a check with work in it is always a deliberate choice. */
@Composable
fun DiscardCheckDialog(onDiscard: () -> Unit, onKeepEditing: () -> Unit, editing: Boolean = false) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(if (editing) "Discard your changes?" else "Discard this check?") },
        text = { Text(if (editing) "The saved check stays as it was." else "Items and mates you added will be lost.") },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onKeepEditing) { Text("Keep editing") } },
    )
}
