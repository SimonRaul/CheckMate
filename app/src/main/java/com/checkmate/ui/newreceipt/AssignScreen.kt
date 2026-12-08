package com.checkmate.ui.newreceipt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.checkmate.ui.theme.MoneyType
import com.checkmate.ui.theme.CheckMateTheme
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.domain.SplitCalculator
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.Quantity
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.SectionTitle

/** Screen 4: add mates and tap chips to say who had what. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssignScreen(viewModel: NewReceiptViewModel, onBack: () -> Unit, onNext: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = state.draft
    val snackbar = remember { SnackbarHostState() }
    var showAddMate by remember { mutableStateOf(false) }
    var weightsFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
                is NewReceiptEvent.FriendSaved ->
                    if (event.created) {
                        val result = snackbar.showSnackbar("${event.name} saved to friends", actionLabel = "Undo")
                        if (result == SnackbarResult.ActionPerformed) viewModel.undoSaveFriend(event)
                    } else {
                        snackbar.showSnackbar("${event.name} is already a friend, so they're linked")
                    }
                else -> Unit
            }
        }
    }

    val unassigned = state.split.unassignedItemKeys.size
    Scaffold(
        containerColor = CheckMateTheme.colors.desk,
        topBar = {
            TopAppBar(
                title = { Text("Who had what?") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CheckMateTheme.colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = CheckMateTheme.colors.paper, shadowElevation = 8.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when {
                            !state.hasOtherMates -> "Add the mates you're splitting with"
                            unassigned > 0 -> "$unassigned ${if (unassigned == 1) "item needs" else "items need"} someone"
                            else -> "Everything is assigned"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.hasOtherMates && unassigned == 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onNext, enabled = state.hasOtherMates && state.split.isComplete) { Text("Next: totals") }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("Who's splitting? (${draft.mates.size})") }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    draft.mates.forEach { mate ->
                        val total = state.split.shareFor(mate.key)?.subtotalMinor ?: 0L
                        var menuOpen by remember { mutableStateOf(false) }
                        // The whole chip (48 dp tall) is the target; removing asks first in a menu,
                        // instead of an 18 dp "x" that is easy to miss or hit by accident.
                        Box {
                            InputChip(
                                selected = false,
                                onClick = { if (!mate.isPayer) menuOpen = true },
                                label = {
                                    Text(mate.displayName)
                                    Text(
                                        "  " + Money.format(total),
                                        style = MoneyType.body,
                                        color = CheckMateTheme.colors.inkMuted,
                                    )
                                },
                                avatar = { MateAvatar(mate.displayName, size = 24.dp) },
                                trailingIcon = if (mate.isPayer) null else {
                                    { Icon(Icons.Filled.MoreVert, contentDescription = null, modifier = Modifier.size(InputChipDefaults.IconSize)) }
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "${mate.displayName}, ${Money.format(total)} so far" +
                                        if (mate.isPayer) "" else ". Double tap for options"
                                },
                            )
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                val saved = mate.contactId != null
                                DropdownMenuItem(
                                    text = { Text(if (saved) "Saved as friend" else "Save as friend") },
                                    leadingIcon = {
                                        Icon(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = null)
                                    },
                                    enabled = !saved,
                                    onClick = {
                                        menuOpen = false
                                        viewModel.saveAsFriend(mate.key)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove ${mate.displayName}") },
                                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.removeMate(mate.key)
                                    },
                                )
                            }
                        }
                    }
                    AssistChip(
                        onClick = { showAddMate = true },
                        label = { Text("Add mate") },
                        leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                    )
                }
            }
            if (state.suggestions.isNotEmpty()) {
                item {
                    Column {
                        Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.suggestions.take(8).forEach { contact ->
                                SuggestionChip(
                                    onClick = { viewModel.addMate(contact.name, contact.id) },
                                    label = { Text(contact.name) },
                                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                )
                            }
                        }
                    }
                }
            }

            item { SectionTitle("Items: tap everyone who shared it") }
            items(draft.items, key = { it.key }) { item ->
                ItemAssignmentCard(
                    item = item,
                    mates = draft.mates,
                    currency = draft.currency,
                    onToggle = { mateKey -> viewModel.toggleAssignment(item.key, mateKey) },
                    onEveryone = { viewModel.toggleEveryone(item.key) },
                    onAdjust = { weightsFor = item.key },
                )
            }
        }
    }

    if (showAddMate) {
        AddMateDialog(
            suggestions = state.suggestions,
            onAdd = { name, contactId, save -> if (viewModel.addMate(name, contactId, save)) showAddMate = false },
            onDismiss = { showAddMate = false },
        )
    }

    val weightItem = draft.items.firstOrNull { it.key == weightsFor }
    if (weightItem != null) {
        ShareWeightsDialog(
            item = weightItem,
            mates = draft.mates,
            currency = draft.currency,
            onWeight = { mateKey, w -> viewModel.setShareWeight(weightItem.key, mateKey, w) },
            onDismiss = { weightsFor = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ItemAssignmentCard(
    item: DraftItem,
    mates: List<DraftMate>,
    currency: String,
    onToggle: (String) -> Unit,
    onEveryone: () -> Unit,
    onAdjust: () -> Unit,
) {
    val unassigned = item.assignments.isEmpty()
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Quantity.label(item.quantityMilli, item.name),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(item.totalPriceMinor, currency)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                mates.forEach { mate ->
                    val weight = item.assignments[mate.key]
                    FilterChip(
                        selected = weight != null,
                        onClick = { onToggle(mate.key) },
                        label = { Text(mate.displayName + if ((weight ?: 1) > 1) " ×$weight" else "") },
                        leadingIcon = if (weight != null) {
                            { Icon(Icons.Filled.Check, contentDescription = null) }
                        } else null,
                    )
                }
                FilterChip(
                    selected = item.assignments.size == mates.size && mates.isNotEmpty(),
                    onClick = onEveryone,
                    label = { Text("Everyone") },
                    leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (unassigned) {
                    Text("Not assigned yet", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (item.assignments.size > 1) {
                    TextButton(onClick = onAdjust) { Text("Uneven split?") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMateDialog(
    suggestions: List<ContactEntity>,
    onAdd: (String, Long?, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var saveToFriends by remember { mutableStateOf(false) }
    val matches = suggestions.filter { it.name.contains(name.trim(), ignoreCase = true) }.take(6)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a mate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onAdd(name, null, saveToFriends) }),
                )
                // FRND-2: off by default, so nobody becomes a saved friend without asking.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.toggleable(value = saveToFriends, role = Role.Checkbox, onValueChange = { saveToFriends = it }),
                ) {
                    Checkbox(checked = saveToFriends, onCheckedChange = null)
                    Text("Save to friends", modifier = Modifier.padding(start = 8.dp))
                }
                if (matches.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        matches.forEach { c -> SuggestionChip(onClick = { onAdd(c.name, c.id, false) }, label = { Text(c.name) }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val exact = suggestions.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
                onAdd(exact?.name ?: name, exact?.id, saveToFriends)
            }, enabled = name.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShareWeightsDialog(
    item: DraftItem,
    mates: List<DraftMate>,
    currency: String,
    onWeight: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val assigned = mates.filter { it.key in item.assignments }
    val parts = SplitCalculator.allocate(item.totalPriceMinor, assigned.map { item.assignments.getValue(it.key).toLong() })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Shares are relative: 2 and 1 means two thirds and one third.",
                    style = MaterialTheme.typography.bodySmall,
                )
                assigned.forEachIndexed { i, mate ->
                    val weight = item.assignments.getValue(mate.key)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(mate.displayName, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onWeight(mate.key, weight - 1) }, enabled = weight > 1) {
                            Icon(Icons.Filled.Remove, contentDescription = "Less")
                        }
                        Text("$weight", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { onWeight(mate.key, weight + 1) }) {
                            Icon(Icons.Filled.Add, contentDescription = "More")
                        }
                        MoneyText(parts[i], currency)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
