package com.checkmate.ui.newreceipt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.filled.Close
import com.checkmate.domain.TipPresets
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.checkmate.R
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
import com.checkmate.ui.components.PaymentSafetyNotice
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType
import com.checkmate.util.ShareUtils
import kotlinx.coroutines.launch

private val TIP_PRESETS = TipPresets.PERCENTS

/** Screen 5: tip, one printed check per mate, Revolut requests, Save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    viewModel: NewReceiptViewModel,
    onBack: () -> Unit,
    onAddRevtag: () -> Unit,
    /** [notice]: FEAT-1 message to show on the detail screen (who was marked unpaid). */
    onSaved: (Long, String?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = state.draft
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var showCustomTip by remember { mutableStateOf(false) }
    val colors = CheckMateTheme.colors

    HandleFlowEvents(viewModel, FlowScreen.Summary) { event ->
        when (event) {
            is NewReceiptEvent.Saved -> onSaved(event.receiptId, event.notice)
            is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
            else -> Unit
        }
    }

    fun share(text: String?) {
        if (text != null) ShareUtils.shareText(context, text)
    }

    Scaffold(
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.summary_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back)) }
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
                        enabled = state.draft.mates.any { !it.isPayer && (state.split.shareFor(it.key)?.totalMinor ?: 0) > 0 },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.summary_action_request_all), modifier = Modifier.padding(start = 8.dp))
                    }
                    Button(onClick = viewModel::save, enabled = state.canSave, modifier = Modifier.weight(1f)) {
                        if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text(stringResource(if (state.editing) R.string.summary_action_save_changes else R.string.summary_action_save_check))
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
                GuestCheck(eyebrow = stringResource(R.string.summary_the_bill), eyebrowTrailing = draft.merchantName.take(24)) {
                    LeaderRow(stringResource(R.string.summary_items), state.split.subtotalMinor)
                    LeaderRow(stringResource(R.string.label_tip), state.split.tipMinor)
                    DottedRule(Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(stringResource(R.string.label_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(Money.format(state.split.totalMinor, draft.currency), style = MoneyType.large)
                    }
                }
            }
            item(key = "tip") {
                Column {
                    SectionTitle(stringResource(R.string.label_tip))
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
                            label = { Text(stringResource(R.string.summary_tip_other)) },
                        )
                    }
                    Text(
                        stringResource(R.string.summary_tip_explainer),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
            }

            if (state.showRevtagHint) {
                item(key = "revtag") {
                    Surface(color = colors.owedContainer, contentColor = colors.onOwedContainer, shape = MaterialTheme.shapes.medium) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Payments, contentDescription = null)
                            Text(
                                stringResource(R.string.summary_revtag_hint),
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(onClick = onAddRevtag) { Text(stringResource(R.string.action_add)) }
                            IconButton(onClick = viewModel::dismissRevtagHint) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.summary_cd_dismiss_revtag_hint))
                            }
                        }
                    }
                }
            }

            if (draft.mates.any {
                    !it.isPayer &&
                            (state.split.shareFor(it.key)?.totalMinor ?: 0) > 0
                }
            ) {
                item(key = "financial-safety") {
                    PaymentSafetyNotice(
                        message = R.string.financial_safety_request,
                    )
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
                    canRequest = !mate.isPayer && share.totalMinor > 0,
                    onRequest = { share(viewModel.paymentMessage(mate.key)) },
                    onCopy = {
                        viewModel.paymentMessage(mate.key)?.let {
                            ShareUtils.copy(context, it)
                            scope.launch { snackbar.showSnackbar(resources.getString(R.string.summary_request_copied, mate.displayName)) }
                        }
                    },
                )
            }
        }
    }

    if (showCustomTip) {
        CustomTipDialog(
            currentMinor = draft.tipMinor,
            currentPercent = draft.tipPercent,
            currency = draft.currency,
            onPercent = {
                viewModel.setTipPercent(it)
                showCustomTip = false
            },
            onFixed = {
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
    GuestCheck(eyebrow = if (mate.isPayer) stringResource(R.string.summary_your_part) else stringResource(R.string.summary_check_for, mate.displayName)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MateAvatar(mate.displayName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(mate.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (mate.isPayer) R.string.label_paid_the_bill else R.string.summary_owes_you),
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
                Text(stringResource(R.string.summary_nothing_assigned), style = MoneyType.line, color = colors.inkMuted)
            }
            lines.forEach { (label, amount) -> LeaderRow(label, amount) }
            LeaderRow(stringResource(R.string.label_tip), share.tipShareMinor, labelColor = colors.inkMuted, amountColor = colors.inkMuted)
        }
        if (canRequest) {
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onRequest, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.summary_action_request_amount, Money.format(share.totalMinor, draft.currency)),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.summary_cd_copy_request, mate.displayName))
                }
            }
        }
    }
}

/** Each line this mate pays for with their exact share, e.g. "⅓ Limonada" → 6.00. */
private fun linesFor(draft: ReceiptDraft, mateKey: String): List<Pair<String, Long>> =
    PaymentMessageBuilder.itemLabelsFor(draft, mateKey).zip(SplitCalculator.itemSharesFor(draft, mateKey))

/** "Other" tip: either a percentage of the items or a fixed amount (FIX-5). */
@Composable
private fun CustomTipDialog(
    currentMinor: Long,
    currentPercent: Double?,
    currency: String,
    onPercent: (Double) -> Unit,
    onFixed: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var byPercent by remember { mutableStateOf(currentPercent != null) }
    var amount by remember { mutableLongStateOf(currentMinor) }
    var percentText by remember { mutableStateOf(currentPercent?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "") }
    val percent = percentText.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.label_tip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = byPercent,
                        onClick = { byPercent = true },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        label = { Text(stringResource(R.string.summary_tip_percent)) },
                    )
                    SegmentedButton(
                        selected = !byPercent,
                        onClick = { byPercent = false },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        label = { Text(stringResource(R.string.summary_tip_amount)) },
                    )
                }
                if (byPercent) {
                    OutlinedTextField(
                        value = percentText,
                        onValueChange = { percentText = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                        label = { Text(stringResource(R.string.label_tip)) },
                        suffix = { Text("%") },
                        isError = percentText.isNotEmpty() && percent == null,
                        supportingText = { Text(stringResource(R.string.summary_tip_range)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                } else {
                    MoneyField(valueMinor = currentMinor, onValueChange = { amount = it }, label = stringResource(R.string.label_tip), suffix = currency)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (byPercent) percent?.let(onPercent) else onFixed(amount) },
                enabled = !byPercent || percent != null,
            ) { Text(stringResource(R.string.summary_action_set_tip)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
