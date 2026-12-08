package com.checkmate.ui.newreceipt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.MateShare
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.MoneyField
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.SectionTitle
import com.checkmate.util.ShareUtils
import kotlinx.coroutines.launch

private val TIP_PRESETS = listOf(0.0, 5.0, 10.0, 15.0)

/** Screen 5: tip, what everyone owes, Revolut payment requests, Save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    viewModel: NewReceiptViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = state.draft
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showCustomTip by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is NewReceiptEvent.Saved -> onSaved(event.receiptId)
                is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
                NewReceiptEvent.OpenReview -> Unit
            }
        }
    }

    fun share(text: String?) {
        if (text != null) ShareUtils.shareText(context, text)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Totals") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { share(viewModel.groupMessage()) },
                        enabled = state.revtagSet,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null)
                        Text("Request all", modifier = Modifier.padding(start = 8.dp))
                    }
                    Button(onClick = viewModel::save, enabled = state.canSave, modifier = Modifier.weight(1f)) {
                        if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Save receipt")
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("Tip") }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TIP_PRESETS.forEachIndexed { index, pct ->
                        SegmentedButton(
                            selected = draft.tipPercent == pct,
                            onClick = { viewModel.setTipPercent(pct) },
                            shape = SegmentedButtonDefaults.itemShape(index, TIP_PRESETS.size + 1),
                            label = { Text("${pct.toInt()}%") },
                        )
                    }
                    SegmentedButton(
                        selected = draft.tipPercent !in TIP_PRESETS,
                        onClick = { showCustomTip = true },
                        shape = SegmentedButtonDefaults.itemShape(TIP_PRESETS.size, TIP_PRESETS.size + 1),
                        label = { Text("Other") },
                    )
                }
            }
            item { TotalsCard(state.split.subtotalMinor, state.split.tipMinor, state.split.totalMinor, draft.currency) }

            if (!state.revtagSet) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Payments, contentDescription = null)
                            Text(
                                "Set your Revtag to send Revolut payment links.",
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            )
                            TextButton(onClick = onOpenSettings) { Text("Settings") }
                        }
                    }
                }
            }

            item { SectionTitle("Who owes what") }
            items(draft.mates, key = { it.key }) { mate ->
                val share = state.split.shareFor(mate.key) ?: MateShare(mate.key, 0, 0)
                MateShareCard(
                    mate = mate,
                    share = share,
                    currency = draft.currency,
                    itemLabels = PaymentMessageBuilder.itemLabelsFor(draft, mate.key),
                    canRequest = state.revtagSet && !mate.isPayer && share.totalMinor > 0,
                    onRequest = { share(viewModel.paymentMessage(mate.key)) },
                    onCopy = {
                        viewModel.paymentMessage(mate.key)?.let {
                            ShareUtils.copy(context, it)
                            scope.launch { snackbar.showSnackbar("Request for ${mate.displayName} copied") }
                        }
                    },
                )
            }
        }
    }

    if (showCustomTip) {
        CustomTipDialog(
            currentMinor = draft.tipMinor,
            currency = draft.currency,
            onConfirm = {
                viewModel.setTipFixed(it)
                showCustomTip = false
            },
            onDismiss = { showCustomTip = false },
        )
    }
}

@Composable
private fun TotalsCard(subtotal: Long, tip: Long, total: Long, currency: String) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TotalsRow("Items", subtotal, currency)
            TotalsRow("Tip", tip, currency)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                MoneyText(total, currency, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun TotalsRow(label: String, amount: Long, currency: String) {
    Row {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(amount, currency)
    }
}

@Composable
private fun MateShareCard(
    mate: DraftMate,
    share: MateShare,
    currency: String,
    itemLabels: List<String>,
    canRequest: Boolean,
    onRequest: () -> Unit,
    onCopy: () -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MateAvatar(mate.displayName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (mate.isPayer) "${mate.displayName} (paid the bill)" else mate.displayName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        itemLabels.joinToString(", ").ifEmpty { "Nothing" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(share.totalMinor, currency, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "incl. tip ${com.checkmate.domain.model.Money.format(share.tipShareMinor)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canRequest) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onRequest, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Text("Request via Revolut", modifier = Modifier.padding(start = 8.dp))
                    }
                    IconButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy request") }
                }
            }
        }
    }
}

@Composable
private fun CustomTipDialog(currentMinor: Long, currency: String, onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableLongStateOf(currentMinor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tip amount") },
        text = { MoneyField(valueMinor = currentMinor, onValueChange = { value = it }, label = "Tip", suffix = currency) },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("Set tip") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
