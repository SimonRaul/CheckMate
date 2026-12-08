package com.checkmate.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.annotation.VisibleForTesting
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.model.Money
import com.checkmate.ui.components.DottedRule
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.LeaderRow
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.PaidStamp
import com.checkmate.ui.components.SectionTitle
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType
import com.checkmate.ui.theme.Motion
import com.checkmate.util.Dates
import com.checkmate.util.ShareUtils
import java.io.File

/** Screen 6: one saved check. Its job: track who has paid you back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(viewModel: ReceiptDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var imageExpanded by remember { mutableStateOf(false) }
    val colors = CheckMateTheme.colors

    LaunchedEffect(deleted) { if (deleted) onBack() }

    val details = state.receipt
    Scaffold(
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text(details?.receipt?.merchantName ?: "Check", maxLines = 1) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (details != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete check")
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
                EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "Check not found", "It may have been deleted.")
            }
            else -> {
                val receipt = details.receipt
                val currency = receipt.currency
                val mateNames = details.mates.associate { it.id to it.displayName }
                val others = details.mates.filter { !it.isPayer }
                val paidCount = others.count { it.isPaid }
                val settled = others.isNotEmpty() && paidCount == others.size
                val revtagSet = RevolutLinkBuilder.isValidRevtag(state.settings.revtag)
                val progress by animateFloatAsState(
                    targetValue = if (others.isEmpty()) 0f else paidCount.toFloat() / others.size,
                    animationSpec = Motion.standard(),
                    label = "paid-progress",
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "status") {
                        GuestCheck(
                            eyebrow = "Guest check",
                            eyebrowTrailing = Dates.format(receipt.receiptDate),
                            overlay = { PaidStamp(visible = settled) },
                        ) {
                            Text("Total", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                            Text(Money.format(receipt.totalMinor, currency), style = MoneyType.hero)
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall),
                                color = colors.checkGreen,
                                trackColor = colors.rule,
                                drawStopIndicator = {},
                            )
                            Text(
                                when {
                                    others.isEmpty() -> "No one to pay you back"
                                    settled -> "Everyone has paid you back"
                                    else -> "$paidCount of ${others.size} paid"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkMuted,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }

                    item(key = "mates-title") { SectionTitle("Who owes you") }
                    items(details.mates.sortedBy { it.isPayer }, key = { "mate-${it.id}" }) { mate ->
                        MateRow(
                            mate = mate,
                            currency = currency,
                            canResend = revtagSet && !mate.isPayer && !mate.isPaid && mate.amountOwedMinor > 0,
                            onPaidChange = { viewModel.setPaid(mate.id, it) },
                            onResend = { viewModel.paymentMessage(mate)?.let { ShareUtils.shareText(context, it) } },
                        )
                    }

                    item(key = "receipt-title") { SectionTitle("Receipt") }
                    item(key = "receipt") {
                        GuestCheck(eyebrow = receipt.merchantName.take(28)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                details.items.forEach { (item, assignments) ->
                                    Column {
                                        LeaderRow(
                                            label = (if (item.quantity > 1) "${item.quantity}× " else "") + item.name,
                                            amountMinor = item.totalPriceMinor,
                                        )
                                        Text(
                                            assignments.joinToString(", ") { a ->
                                                (mateNames[a.mateId] ?: "?") + if (a.shareWeight > 1) " ×${a.shareWeight}" else ""
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkMuted,
                                        )
                                    }
                                }
                            }
                            DottedRule(Modifier.padding(vertical = 10.dp))
                            LeaderRow("Subtotal", receipt.subtotalMinor)
                            LeaderRow("Tip", receipt.tipMinor)
                            LeaderRow("Total", receipt.totalMinor, currency = currency, labelStyle = MoneyType.body, amountStyle = MoneyType.body)
                        }
                    }

                    receipt.imagePath?.takeIf { File(it).exists() }?.let { path ->
                        item(key = "photo-title") { SectionTitle("Photo") }
                        item(key = "photo") {
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Receipt photo. Tap to ${if (imageExpanded) "shrink" else "enlarge"}",
                                contentScale = if (imageExpanded) ContentScale.FillWidth else ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(Motion.standard())
                                    .then(if (imageExpanded) Modifier else Modifier.height(140.dp))
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { imageExpanded = !imageExpanded },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this check?") },
            text = { Text("Its items, mates and photo will be removed. Saved mates stay. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@VisibleForTesting
@Composable
internal fun MateRow(
    mate: MateEntity,
    currency: String,
    canResend: Boolean,
    onPaidChange: (Boolean) -> Unit,
    onResend: () -> Unit,
) {
    val colors = CheckMateTheme.colors
    Surface(color = colors.paper, shape = MaterialTheme.shapes.medium, shadowElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            MateAvatar(mate.displayName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(mate.displayName, style = MaterialTheme.typography.titleMedium)
                if (mate.isPayer) {
                    Text("Paid the bill", style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                } else {
                    Text(
                        Money.format(mate.amountOwedMinor, currency),
                        style = MoneyType.body,
                        color = if (mate.isPaid) colors.inkMuted else colors.owed,
                        textDecoration = if (mate.isPaid) TextDecoration.LineThrough else null,
                    )
                }
            }
            if (canResend) {
                IconButton(onClick = onResend) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send ${mate.displayName} the request again")
                }
            }
            if (!mate.isPayer) {
                // Switch + text label form ONE toggleable control: a bigger touch target,
                // one labelled node for TalkBack, and status never carried by colour alone.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .toggleable(value = mate.isPaid, role = Role.Switch, onValueChange = onPaidChange)
                        .semantics { contentDescription = "${mate.displayName} paid" }
                        .padding(4.dp),
                ) {
                    Switch(checked = mate.isPaid, onCheckedChange = null)
                    Text(
                        if (mate.isPaid) "Paid" else "Not paid",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mate.isPaid) colors.checkGreen else colors.inkMuted,
                    )
                }
            }
        }
    }
}
