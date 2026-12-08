package com.checkmate.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.checkmate.ui.components.MateAvatar
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.domain.model.Money
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.PillTone
import com.checkmate.ui.components.StatusPill
import com.checkmate.ui.components.SectionTitle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.checkmate.R
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType
import com.checkmate.util.Dates

/** Search only earns its place once the history is long enough to need it. */
private const val SEARCH_THRESHOLD = 4

/** Screen 1: money still owed to you, then the history of checks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onScanBill: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    onOpenProfile: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = CheckMateTheme.colors
    val snackbar = remember { SnackbarHostState() }
    val deletedText = stringResource(R.string.home_check_deleted)
    val undoText = stringResource(R.string.action_undo)

    // FIX-4: a check deleted on its detail screen disappears here at once, with Undo.
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    var announced by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    LaunchedEffect(deleting) {
        val fresh = deleting.filterNot { it in announced }
        announced = (announced.filter { it in deleting } + fresh)
        val id = fresh.lastOrNull() ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(deletedText, actionLabel = undoText, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(id)
    }

    Scaffold(
        containerColor = colors.desk,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                actions = {
                    // PROF-1: the user's avatar opens Profile (48 dp touch target, 32 dp avatar).
                    val profileLabel = stringResource(R.string.label_profile)
                    IconButton(onClick = onOpenProfile, modifier = Modifier.semantics { contentDescription = profileLabel }) {
                        MateAvatar(state.userName.ifBlank { "?" }, size = 32.dp, modifier = Modifier.clearAndSetSemantics { })
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScanBill,
                icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                text = { Text(stringResource(R.string.action_scan_bill)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.receipts.isEmpty() && state.query.isBlank() -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_body),
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "owed") { OwedSlip(state.owedToYou) }

                val showSearch = state.receipts.size >= SEARCH_THRESHOLD || state.query.isNotEmpty()
                if (showSearch) {
                    item(key = "search") {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::setQuery,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.home_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setQuery("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.home_cd_clear_search))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
                item(key = "history-title") { SectionTitle(stringResource(R.string.home_history)) }
                if (state.receipts.isEmpty()) {
                    item(key = "no-match") {
                        Text(
                            stringResource(R.string.home_no_match, state.query),
                            modifier = Modifier.padding(16.dp),
                            color = colors.inkMuted,
                        )
                    }
                }
                items(state.receipts, key = { it.id }) { receipt ->
                    ReceiptSlip(receipt, onClick = { onOpenReceipt(receipt.id) })
                }
            }
        }
    }

}

/** The hero: what your mates still owe you, printed like the top of a check. */
@Composable
private fun OwedSlip(owed: List<CurrencyTotal>) {
    val colors = CheckMateTheme.colors
    GuestCheck(eyebrow = stringResource(R.string.home_owed_to_you)) {
        if (owed.isEmpty()) {
            Text(stringResource(R.string.label_all_settled), style = MoneyType.hero, color = colors.checkGreen)
            Text(stringResource(R.string.home_nobody_owes_you), style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
        } else {
            owed.forEach { total ->
                Text(Money.format(total.amountMinor, total.currency), style = MoneyType.hero, color = colors.owed)
            }
        }
    }
}

@Composable
private fun ReceiptSlip(receipt: ReceiptSummary, onClick: () -> Unit) {
    val colors = CheckMateTheme.colors
    val settled = receipt.mateCount > 0 && receipt.paidCount == receipt.mateCount
    GuestCheck(onClick = onClick) {
        // UI-1: status lives in the header row, never on top of the content.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                receipt.merchantName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (receipt.mateCount > 0) {
                Spacer(Modifier.width(8.dp))
                if (settled) StatusPill(stringResource(R.string.home_settled), PillTone.Settled)
                else StatusPill(
                    pluralStringResource(R.plurals.home_paid_of_total, receipt.paidCount, receipt.paidCount, receipt.mateCount),
                    PillTone.Neutral,
                )
            }
        }
        Text(
            stringResource(
                R.string.home_receipt_meta,
                Dates.format(receipt.receiptDate),
                pluralStringResource(R.plurals.count_mates, receipt.mateCount, receipt.mateCount),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
        )
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            MoneyText(
                receipt.totalMinor,
                receipt.currency,
                style = MoneyType.body,
                color = if (settled) colors.inkMuted else colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (!settled && receipt.outstandingMinor > 0) {
                MoneyText(receipt.outstandingMinor, receipt.currency, style = MoneyType.body, color = colors.owed)
                Text(stringResource(R.string.home_still_owed), style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
            }
        }
    }
}
