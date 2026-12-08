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
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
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
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.Quantity
import com.checkmate.ui.components.DottedRule
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.LeaderRow
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.PaidAvatar
import com.checkmate.ui.components.SettledSeal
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

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.friendSaved.collect { event ->
            if (event.created) {
                val result = snackbar.showSnackbar("${event.name} saved to friends", actionLabel = "Undo")
                if (result == SnackbarResult.ActionPerformed) viewModel.undoSaveFriend(event)
            } else {
                snackbar.showSnackbar("${event.name} is already a friend, so they're linked")
            }
        }
    }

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
        snackbarHost = { SnackbarHost(snackbar) },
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
                        GuestCheck(eyebrow = "Guest check", eyebrowTrailing = Dates.format(receipt.receiptDate)) {
                            SettlementStatus(
                                totalMinor = receipt.totalMinor,
                                currency = currency,
                                paidCount = paidCount,
                                owingCount = others.size,
                                paidBackAt = others.mapNotNull { it.paidAt }.maxOrNull(),
                                progress = progress,
                            )
                        }
                    }

                    item(key = "mates-title") { SectionTitle("Who owes you") }
                    items(details.mates.sortedBy { it.isPayer }, key = { "mate-${it.id}" }) { mate ->
                        MateRow(
                            mate = mate,
                            currency = currency,
                            canResend = !mate.isPayer && !mate.isPaid && mate.amountOwedMinor > 0,
                            onPaidChange = { viewModel.setPaid(mate.id, it) },
                            onResend = { viewModel.paymentMessage(mate)?.let { ShareUtils.shareText(context, it) } },
                            onSaveFriend = { viewModel.saveAsFriend(mate) },
                        )
                    }

                    item(key = "receipt-title") { SectionTitle("Receipt") }
                    item(key = "receipt") {
                        GuestCheck(eyebrow = receipt.merchantName.take(28)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                details.items.forEach { (item, assignments) ->
                                    Column {
                                        LeaderRow(
                                            label = Quantity.label(item.quantityMilli, item.name),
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
    onSaveFriend: (() -> Unit)? = null,
) {
    val colors = CheckMateTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    Surface(color = colors.paper, shape = MaterialTheme.shapes.medium, shadowElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PaidAvatar(mate.displayName, paid = mate.isPaid && !mate.isPayer, modifier = Modifier.clearAndSetSemantics { })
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
                    // UI-2: when they paid.
                    mate.paidAt?.takeIf { mate.isPaid }?.let {
                        Text("Paid ${Dates.formatShort(it)}", style = MaterialTheme.typography.bodySmall, color = colors.checkGreen)
                    }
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
                // FRND-2: ⋮ → Save as friend.
                if (onSaveFriend != null) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options for ${mate.displayName}")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val saved = mate.contactId != null
                            DropdownMenuItem(
                                text = { Text(if (saved) "Saved as friend" else "Save as friend") },
                                leadingIcon = {
                                    Icon(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = null)
                                },
                                enabled = !saved,
                                onClick = { menuOpen = false; onSaveFriend() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * UI-1: the status slip. Not settled: progress bar and "2 of 3 paid". Settled: the seal,
 * "All settled" and the date the last mate paid. The seal draws itself (with a confirm
 * haptic) only when the check *becomes* settled while on screen.
 */
@Composable
internal fun SettlementStatus(
    totalMinor: Long,
    currency: String,
    paidCount: Int,
    owingCount: Int,
    paidBackAt: Long?,
    progress: Float,
) {
    val colors = CheckMateTheme.colors
    val settled = owingCount > 0 && paidCount == owingCount
    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf<Boolean?>(null) }
    val justSettled = previous == false && settled
    LaunchedEffect(settled) {
        if (previous == false && settled) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        previous = settled
    }

    if (settled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettledSeal(animateIn = justSettled)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("All settled", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { })
                paidBackAt?.let {
                    Text("Paid back on ${Dates.formatShort(it)}", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(Money.format(totalMinor, currency), style = MoneyType.large, color = colors.inkMuted)
    } else {
        Text("Total", style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
        Text(Money.format(totalMinor, currency), style = MoneyType.hero)
        if (owingCount > 0) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall),
                color = colors.checkGreen,
                trackColor = colors.rule,
                drawStopIndicator = {},
            )
        }
        Text(
            if (owingCount == 0) "No one to pay you back" else "$paidCount of $owingCount paid",
            style = MaterialTheme.typography.labelMedium,
            color = colors.inkMuted,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
