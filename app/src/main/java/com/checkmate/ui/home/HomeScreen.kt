package com.checkmate.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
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
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.domain.model.Money
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.MoneyText
import com.checkmate.util.Dates

/** Screen 1: receipt history, money still owed to you, and the Scan bill button. */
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CheckMate") },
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
                    title = "No receipts yet",
                    body = "Tap Scan bill to photograph a receipt and split it with your mates.",
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.owedToYou.isNotEmpty()) {
                    item { OwedBanner(state.owedToYou.map { Money.format(it.amountMinor, it.currency) }) }
                }
                item {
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
                    )
                }
                if (state.receipts.isEmpty()) {
                    item {
                        Text(
                            "No receipts match \"${state.query}\".",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.receipts, key = { it.id }) { receipt ->
                    ReceiptRow(receipt, onClick = { onOpenReceipt(receipt.id) })
                }
            }
        }
    }

    if (showRevtagDialog) {
        AlertDialog(
            onDismissRequest = { showRevtagDialog = false },
            icon = { Icon(Icons.Filled.Payments, contentDescription = null) },
            title = { Text("Set up Revolut first?") },
            text = { Text("Add your Revtag in Settings so CheckMate can create payment links for your mates.") },
            confirmButton = {
                TextButton(onClick = { showRevtagDialog = false; onOpenSettings() }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showRevtagDialog = false; onScanBill() }) { Text("Scan anyway") }
            },
        )
    }
}

@Composable
private fun OwedBanner(amounts: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Mates still owe you", style = MaterialTheme.typography.labelLarge)
            Text(amounts.joinToString("  ·  "), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun ReceiptRow(receipt: ReceiptSummary, onClick: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(receipt.totalMinor, receipt.currency, style = MaterialTheme.typography.titleMedium)
                PaidChip(receipt)
            }
        }
    }
}

@Composable
private fun PaidChip(receipt: ReceiptSummary) {
    val settled = receipt.mateCount > 0 && receipt.paidCount == receipt.mateCount
    AssistChip(
        onClick = {},
        label = { Text(if (settled) "Settled" else "${receipt.paidCount}/${receipt.mateCount} paid") },
        leadingIcon = if (settled) {
            { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.width(18.dp)) }
        } else null,
        colors = if (settled) AssistChipDefaults.assistChipColors(
            labelColor = MaterialTheme.colorScheme.primary,
            leadingIconContentColor = MaterialTheme.colorScheme.primary,
        ) else AssistChipDefaults.assistChipColors(),
    )
}
