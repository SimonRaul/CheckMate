package com.checkmate.ui.newreceipt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * FIX-9: handles the one-off events addressed to [screen]. Each event is consumed before it
 * is handled, so a snackbar that is still showing when the screen leaves isn't shown twice.
 */
@Composable
fun HandleFlowEvents(viewModel: NewReceiptViewModel, screen: FlowScreen, handle: suspend (NewReceiptEvent) -> Unit) {
    LaunchedEffect(viewModel, screen) {
        viewModel.events(screen).collect { pending ->
            viewModel.consume(pending.id)
            handle(pending.event)
        }
    }
}
