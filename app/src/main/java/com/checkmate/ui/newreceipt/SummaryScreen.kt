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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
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
import com.checkmate.domain.SplitCalculator
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.ui.components.DottedRule
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.LeaderRow
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.MoneyField
import com.checkmate.ui.components.SectionTitle
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType
import com.checkmate.util.ShareUtils
import kotlinx.coroutines.launch

private val TIP_PRESETS = listOf(0.0, 5.0, 10.0, 15.0)

/** Screen 5: tip, one printed check per mate, Revolut requests, Save. */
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
    val colors = CheckMateTheme.colors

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
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text("Who pays what") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = colors.paper, shadowElevation = 8.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { share(viewModel.groupMessage()) },
                        enabled = state.revtagSet,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Request all", modifier = Modifier.padding(start = 8.dp))
                    }
                    Button(onClick = viewModel::save, enabled = state.canSave, modifier = Modifier.weight(1f)) {
                        if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Save check")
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
            item(key = "bill") {
                GuestCheck(eyebrow = "The bill", eyebrowTrailing = draft.merchantName.take(24)) {
                    LeaderRow("Items", state.split.subtotalMinor)
                    LeaderRow("Tip", state.split.tipMinor)
                    DottedRule(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(Money.format(state.split.totalMinor, draft.currency), style = MoneyType.large)
                    }
                }
            }
            item(key = "tip") {
                Column {
                    SectionTitle("Tip")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp)) {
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
                    Text(
                        "Split by what each person ordered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
            }

            if (!state.revtagSet) {
                item(key = "revtag") {
                    Surface(color = colors.owedContainer, contentColor = colors.onOwedContainer, shape = MaterialTheme.shapes.medium) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Payments, contentDescription = null)
                            Text(
                                "Add your Revtag to send Revolut payment links.",
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(onClick = onOpenSettings) { Text("Add") }
                        }
                    }
                }
            }

            // Mates who owe come first; the payer's own part goes last.
            val ordered = draft.mates.sortedBy { it.isPayer }
            items(ordered, key = { it.key }) { mate ->
                val share = state.split.shareFor(mate.key) ?: MateShare(mate.key, 0, 0)
                MateCheck(
                    draft = draft,
                    mate = mate,
                    share = share,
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

/** One mate's own printed check: their lines, their tip, their total, and the request. */
@Composable
private fun MateCheck(
    draft: ReceiptDraft,
    mate: DraftMate,
    share: MateShare,
    canRequest: Boolean,
    onRequest: () -> Unit,
    onCopy: () -> Unit,
) {
    val colors = CheckMateTheme.colors
    val lines = remember(draft, mate.key) { linesFor(draft, mate.key) }
    GuestCheck(eyebrow = if (mate.isPayer) "Your part" else "Check for ${mate.displayName}") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MateAvatar(mate.displayName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(mate.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (mate.isPayer) "Paid the bill" else "Owes you",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
            Text(
                Money.format(share.totalMinor, draft.currency),
                style = MoneyType.large,
                color = if (mate.isPayer) colors.inkMuted else colors.owed,
            )
        }
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (lines.isEmpty()) {
                Text("Nothing assigned", style = MoneyType.line, color = colors.inkMuted)
            }
            lines.forEach { (label, amount) -> LeaderRow(label, amount) }
            LeaderRow("Tip", share.tipShareMinor, labelColor = colors.inkMuted, amountColor = colors.inkMuted)
        }
        if (canRequest) {
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onRequest, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        "Request ${Money.format(share.totalMinor, draft.currency)}",
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy request for ${mate.displayName}")
                }
            }
        }
    }
}

/** Each line this mate pays for with their exact share, e.g. "⅓ Limonada" → 6.00. */
private fun linesFor(draft: ReceiptDraft, mateKey: String): List<Pair<String, Long>> =
    PaymentMessageBuilder.itemLabelsFor(draft, mateKey).zip(SplitCalculator.itemSharesFor(draft, mateKey))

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
