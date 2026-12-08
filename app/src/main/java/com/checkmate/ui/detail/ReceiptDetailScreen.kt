package com.checkmate.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.SectionTitle
import com.checkmate.util.Dates
import com.checkmate.util.ShareUtils
import java.io.File

/** Screen 6: a saved receipt. Mark mates as paid, resend requests, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(viewModel: ReceiptDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var imageExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(deleted) { if (deleted) onBack() }

    val details = state.receipt
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(details?.receipt?.merchantName ?: "Receipt") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (details != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete receipt")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            details == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "Receipt not found", "It may have been deleted.")
            }
            else -> {
                val receipt = details.receipt
                val currency = receipt.currency
                val mateNames = details.mates.associate { it.id to it.displayName }
                val others = details.mates.filter { !it.isPayer }
                val paidCount = others.count { it.isPaid }
                val revtagSet = RevolutLinkBuilder.isValidRevtag(state.settings.revtag)

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    receipt.imagePath?.takeIf { File(it).exists() }?.let { path ->
                        item {
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Receipt photo (tap to ${if (imageExpanded) "shrink" else "enlarge"})",
                                contentScale = if (imageExpanded) ContentScale.FillWidth else ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize()
                                    .then(if (imageExpanded) Modifier else Modifier.height(160.dp))
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { imageExpanded = !imageExpanded },
                            )
                        }
                    }
                    item {
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(Dates.format(receipt.receiptDate), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    MoneyText(receipt.totalMinor, currency, style = MaterialTheme.typography.headlineSmall)
                                }
                                Row {
                                    Text("Items ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyText(receipt.subtotalMinor, currency)
                                    Text("  ·  Tip ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyText(receipt.tipMinor, currency)
                                }
                                if (others.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { paidCount.toFloat() / others.size },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        if (paidCount == others.size) "Everyone has paid 🎉" else "$paidCount of ${others.size} paid",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }

                    item { SectionTitle("Who owes what") }
                    items(details.mates, key = { "mate-${it.id}" }) { mate ->
                        MateRow(
                            mate = mate,
                            currency = currency,
                            canResend = revtagSet && !mate.isPayer && !mate.isPaid && mate.amountOwedMinor > 0,
                            onPaidChange = { viewModel.setPaid(mate.id, it) },
                            onResend = { viewModel.paymentMessage(mate)?.let { ShareUtils.shareText(context, it) } },
                        )
                    }

                    item { SectionTitle("Items") }
                    items(details.items, key = { "item-${it.item.id}" }) { (item, assignments) ->
                        Column {
                            Row {
                                Text(
                                    (if (item.quantity > 1) "${item.quantity}× " else "") + item.name,
                                    modifier = Modifier.weight(1f),
                                )
                                MoneyText(item.totalPriceMinor, currency)
                            }
                            Text(
                                assignments.joinToString(", ") { a ->
                                    (mateNames[a.mateId] ?: "?") + if (a.shareWeight > 1) " ×${a.shareWeight}" else ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            HorizontalDivider(Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this receipt?") },
            text = { Text("Its items, mates and photo will be removed. Saved mates are kept. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MateRow(
    mate: MateEntity,
    currency: String,
    canResend: Boolean,
    onPaidChange: (Boolean) -> Unit,
    onResend: () -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MateAvatar(mate.displayName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(mate.displayName, style = MaterialTheme.typography.titleMedium)
                if (mate.isPayer) {
                    Text("Paid the bill", style = MaterialTheme.typography.bodySmall)
                } else {
                    MoneyText(
                        mate.amountOwedMinor,
                        currency,
                        color = if (mate.isPaid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (canResend) {
                IconButton(onClick = onResend) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Resend request") }
            }
            if (!mate.isPayer) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Switch(checked = mate.isPaid, onCheckedChange = onPaidChange)
                    Text(if (mate.isPaid) "Paid" else "Unpaid", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
