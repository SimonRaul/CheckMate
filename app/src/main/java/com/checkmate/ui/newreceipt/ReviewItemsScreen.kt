package com.checkmate.ui.newreceipt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import com.checkmate.ui.theme.MoneyType
import com.checkmate.ui.theme.CheckMateTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.checkmate.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.Quantity
import com.checkmate.ui.components.CurrencyPicker
import com.checkmate.ui.components.InfoCard
import com.checkmate.ui.components.MoneyField
import com.checkmate.ui.components.MoneyText
import com.checkmate.ui.components.SectionTitle
import com.checkmate.ui.components.WarningCard
import com.checkmate.util.Dates
import com.checkmate.util.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Screen 3: check and fix what Gemini read (or type the bill in). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewItemsScreen(
    viewModel: NewReceiptViewModel,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDiscard: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    if (confirmDiscard) {
        DiscardCheckDialog(
            onDiscard = {
                confirmDiscard = false
                viewModel.discard()
                onDiscard()
            },
            onKeepEditing = { confirmDiscard = false },
            editing = state.editing,
        )
    }
    val draft = state.draft
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var showDatePicker by remember { mutableStateOf(false) }
    // UI-3: rows are one line each; tapping one edits it in a bottom sheet.
    var editingKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // Manual entry starts with one empty row: open it straight away.
        draft.items.singleOrNull()?.takeIf { it.name.isBlank() && it.totalPriceMinor == 0L }?.let { editingKey = it.key }
    }

    BackHandler(enabled = state.editing && state.hasUnsavedWork) { confirmDiscard = true }

    HandleFlowEvents(viewModel, FlowScreen.Review) { event ->
        when (event) {
            is NewReceiptEvent.Message -> snackbar.showSnackbar(event.text)
            is NewReceiptEvent.ItemRemoved -> {
                val name = event.item.name.ifBlank { resources.getString(R.string.label_item) }
                val result = snackbar.showSnackbar(
                    resources.getString(R.string.review_item_removed, name),
                    actionLabel = resources.getString(R.string.action_undo),
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.restoreItem(event)
            }
            else -> Unit
        }
    }

    Scaffold(
        containerColor = CheckMateTheme.colors.desk,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.editing) R.string.action_edit_check else R.string.review_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CheckMateTheme.colors.desk),
                navigationIcon = {
                    // FEAT-1: leaving an edited check asks first; a new check just goes back to Scan.
                    IconButton(onClick = { if (state.editing && state.hasUnsavedWork) confirmDiscard = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = CheckMateTheme.colors.paper, shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(stringResource(R.string.label_subtotal), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        MoneyText(draft.subtotalMinor, draft.currency, style = MoneyType.large)
                    }
                    if (!state.itemsValid) {
                        Text(
                            stringResource(if (draft.items.isEmpty()) R.string.review_error_no_items else R.string.review_error_unnamed_items),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    // FIX-10: an explicit way out of the check, next to the way forward.
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { confirmDiscard = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                        Button(onClick = onNext, enabled = state.itemsValid && state.dateValid, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_continue)) }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = draft.merchantName,
                    onValueChange = viewModel::setMerchant,
                    label = { Text(stringResource(R.string.review_label_place)) },
                    placeholder = { Text(stringResource(R.string.review_placeholder_place)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Text(Dates.format(draft.receiptDate), modifier = Modifier.padding(start = 8.dp))
                    }
                    CurrencyPicker(draft.currency, viewModel::setCurrency, Modifier.width(140.dp))
                }
            }
            if (!state.dateValid) item {
                Text(
                    stringResource(R.string.review_error_future_date),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (state.warnings.isNotEmpty()) item { WarningCard(state.warnings) }
            if (state.notes.isNotEmpty()) item { InfoCard(state.notes) }
            item { SectionTitle(stringResource(R.string.review_items_title, draft.items.size)) }
            items(draft.items, key = { it.key }) { item ->
                SwipeToDeleteRow(onDelete = { viewModel.removeItem(item.key) }, modifier = Modifier.animateItem()) {
                    CompactItemRow(item, onClick = { editingKey = item.key })
                }
            }
            item {
                TextButton(onClick = { editingKey = viewModel.addItem() }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(R.string.review_action_add_item), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    val editing = draft.items.firstOrNull { it.key == editingKey }
    if (editing != null) {
        ModalBottomSheet(
            onDismissRequest = { editingKey = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = CheckMateTheme.colors.paper,
        ) {
            ItemEditor(
                item = editing,
                currency = draft.currency,
                onName = { viewModel.updateItem(editing.key, name = it) },
                onQuantity = { viewModel.updateItem(editing.key, quantityMilli = it) },
                onUnitPrice = { viewModel.updateItem(editing.key, unitPriceMinor = it) },
                onDelete = {
                    editingKey = null
                    viewModel.removeItem(editing.key)
                },
                onDone = { editingKey = null },
            )
        }
    }

    if (showDatePicker) {
        val todayUtcMillis = Dates.toPickerMillis(Clock.System.now())
        val currentYear = Instant.ofEpochMilli(todayUtcMillis).atZone(ZoneOffset.UTC).year
        val initialDate = Dates.toPickerMillis(draft.receiptDate)
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.takeIf { it <= todayUtcMillis },
            initialDisplayedMonthMillis = minOf(initialDate, todayUtcMillis),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= todayUtcMillis

                override fun isSelectableYear(year: Int): Boolean = year <= currentYear
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedDateMillis?.let { it <= todayUtcMillis } == true,
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            val date = Dates.fromPickerMillis(it)
                            if (Dates.isReceiptDateValid(date)) {
                                viewModel.setDate(date)
                                showDatePicker = false
                            }
                        }
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(pickerState) }
    }
}

/** UI-3: `Pizza Margherita · 1 × 42.50 = 42.50` on one line. */
@Composable
private fun CompactItemRow(item: DraftItem, onClick: () -> Unit) {
    val colors = CheckMateTheme.colors
    val unnamed = item.name.isBlank()
    Surface(
        onClick = onClick,
        color = colors.paper,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (unnamed) stringResource(R.string.review_unnamed_item) else item.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (unnamed) MaterialTheme.colorScheme.error else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.review_row_math, Quantity.format(item.quantityMilli), Money.format(item.unitPriceMinor)),
                style = MoneyType.line,
                color = colors.inkMuted,
                maxLines = 1,
            )
            Text(Money.format(item.totalPriceMinor), style = MoneyType.body, color = colors.ink)
        }
    }
}

/** Swipe left to delete (Undo comes from the snackbar); the bottom sheet has a Delete button too. */
@Composable
private fun SwipeToDeleteRow(onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.small)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}

@Composable
private fun ItemEditor(
    item: DraftItem,
    currency: String,
    onName: (String) -> Unit,
    onQuantity: (Int) -> Unit,
    onUnitPrice: (Long) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (item.name.isBlank()) focus.requestFocus() }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.review_edit_item_title), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = item.name,
            onValueChange = onName,
            label = { Text(stringResource(R.string.label_item)) },
            isError = item.name.isBlank(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (Quantity.isWhole(item.quantityMilli)) {
                val units = item.quantityMilli / Quantity.ONE
                IconButton(onClick = { onQuantity(item.quantityMilli - Quantity.ONE) }, enabled = units > 1) {
                    Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.review_cd_fewer))
                }
                Text("$units×", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { onQuantity(item.quantityMilli + Quantity.ONE) }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.review_cd_more))
                }
            } else {
                // FIX-6: weighed items (0.352 kg) get a text field instead of a ±1 stepper.
                QuantityField(item.quantityMilli, onQuantity, resetKey = item.key, modifier = Modifier.width(104.dp))
            }
            MoneyField(
                valueMinor = item.unitPriceMinor,
                onValueChange = onUnitPrice,
                label = stringResource(R.string.review_label_price_each),
                suffix = currency,
                resetKey = item.key,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            stringResource(
                R.string.review_editor_math,
                Quantity.format(item.quantityMilli),
                Money.format(item.unitPriceMinor),
                Money.format(item.totalPriceMinor, currency),
            ),
            style = MoneyType.line,
            color = CheckMateTheme.colors.inkMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = null)
                Text(stringResource(R.string.action_delete), modifier = Modifier.padding(start = 8.dp))
            }
            Button(onClick = onDone, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.action_done)) }
        }
    }
}

/** Decimal quantity ("0.352"). Keeps the typed text and reports a value only when it parses. */
@Composable
private fun QuantityField(milli: Int, onChange: (Int) -> Unit, resetKey: Any, modifier: Modifier = Modifier) {
    var text by remember(resetKey) { mutableStateOf(Quantity.format(milli)) }
    val valid = Quantity.parse(text) != null
    OutlinedTextField(
        value = text,
        onValueChange = { new ->
            text = new
            Quantity.parse(new)?.let(onChange)
        },
        label = { Text(stringResource(R.string.review_label_qty)) },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
