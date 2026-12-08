package com.checkmate.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.domain.model.Money
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.PaidStamp
import com.checkmate.ui.components.SectionTitle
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
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showRevtagDialog by remember { mutableStateOf(false) }
    val colors = CheckMateTheme.colors

    Scaffold(
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text("CheckMate", style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { if (state.revtagSet) onScanBill() else showRevtagDialog = true },
                icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                text = { Text("Scan bill") },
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
                    title = "No checks yet",
                    body = "Scan a restaurant bill, tap who had what, and CheckMate sends everyone a Revolut link for their share.",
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
                            placeholder = { Text("Search by place") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setQuery("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
                item(key = "history-title") { SectionTitle("History") }
                if (state.receipts.isEmpty()) {
                    item(key = "no-match") {
                        Text(
                            "No checks match \"${state.query}\".",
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

    if (showRevtagDialog) {
        AlertDialog(
            onDismissRequest = { showRevtagDialog = false },
            icon = { Icon(Icons.Filled.Payments, contentDescription = null) },
            title = { Text("Add your Revtag first?") },
            text = { Text("CheckMate needs your Revolut username to create payment links. You can still scan and split without it.") },
            confirmButton = {
                TextButton(onClick = { showRevtagDialog = false; onOpenSettings() }) { Text("Add Revtag") }
            },
            dismissButton = {
                TextButton(onClick = { showRevtagDialog = false; onScanBill() }) { Text("Scan anyway") }
            },
        )
    }
}

/** The hero: what your mates still owe you, printed like the top of a check. */
@Composable
private fun OwedSlip(owed: List<CurrencyTotal>) {
    val colors = CheckMateTheme.colors
    GuestCheck(eyebrow = "Owed to you") {
        if (owed.isEmpty()) {
            Text("All settled", style = MoneyType.hero, color = colors.checkGreen)
            Text("Nobody owes you anything right now.", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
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
    GuestCheck(
        onClick = onClick,
        overlay = { PaidStamp(visible = settled) },
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    receipt.merchantName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${Dates.format(receipt.receiptDate)} · ${receipt.mateCount} ${if (receipt.mateCount == 1) "mate" else "mates"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
            if (!settled) MoneyText(receipt.totalMinor, receipt.currency, style = MoneyType.body)
        }
        if (settled) {
            MoneyText(receipt.totalMinor, receipt.currency, style = MoneyType.body, color = colors.inkMuted, modifier = Modifier.padding(top = 8.dp))
        }
        if (!settled && receipt.mateCount > 0) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${receipt.paidCount} of ${receipt.mateCount} paid",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkMuted,
                    modifier = Modifier.weight(1f),
                )
                Text("still owed ", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                MoneyText(receipt.outstandingMinor, receipt.currency, style = MoneyType.body, color = colors.owed)
            }
        }
    }
}
