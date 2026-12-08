package com.checkmate.ui.newreceipt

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

/** Screen 3: check and fix what Gemini read (or type the bill in). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewItemsScreen(
    viewModel: NewReceiptViewModel,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDiscard: () -> Unit,
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    if (confirmDiscard) {
        DiscardCheckDialog(
            onDiscard = {
                confirmDiscard = false
                viewModel.discard()
                onDiscard()
            },
            onKeepEditing = { confirmDiscard = false },
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = state.draft
    val snackbar = remember { SnackbarHostState() }
    var showDatePicker by remember { mutableStateOf(false) }

    HandleFlowEvents(viewModel, FlowScreen.Review) { event ->
        if (event is NewReceiptEvent.Message) snackbar.showSnackbar(event.text)
    }

    Scaffold(
        containerColor = CheckMateTheme.colors.desk,
        topBar = {
            TopAppBar(
                title = { Text("Check the items") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CheckMateTheme.colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = CheckMateTheme.colors.paper, shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("Subtotal", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        MoneyText(draft.subtotalMinor, draft.currency, style = MoneyType.large)
                    }
                    if (!state.itemsValid) {
                        Text(
                            if (draft.items.isEmpty()) "Add at least one item" else "Give every item a name",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    // FIX-10: an explicit way out of the check, next to the way forward.
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { confirmDiscard = true }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                        Button(onClick = onNext, enabled = state.itemsValid, modifier = Modifier.weight(1f)) { Text("Continue") }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = draft.merchantName,
                    onValueChange = viewModel::setMerchant,
                    label = { Text("Place") },
                    placeholder = { Text("e.g. Trattoria Roma") },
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
            if (state.warnings.isNotEmpty()) item { WarningCard(state.warnings) }
            if (state.notes.isNotEmpty()) item { InfoCard(state.notes) }
            item { SectionTitle("Items (${draft.items.size})") }
            items(draft.items, key = { it.key }) { item ->
                ItemEditor(
                    item = item,
                    currency = draft.currency,
                    onName = { viewModel.updateItem(item.key, name = it) },
                    onQuantity = { viewModel.updateItem(item.key, quantityMilli = it) },
                    onUnitPrice = { viewModel.updateItem(item.key, unitPriceMinor = it) },
                    onDelete = { viewModel.removeItem(item.key) },
                )
            }
            item {
                TextButton(onClick = viewModel::addItem) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add item", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = Dates.toPickerMillis(draft.receiptDate))
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { viewModel.setDate(Dates.fromPickerMillis(it)) }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(pickerState) }
    }
}

@Composable
private fun ItemEditor(
    item: DraftItem,
    currency: String,
    onName: (String) -> Unit,
    onQuantity: (Int) -> Unit,
    onUnitPrice: (Long) -> Unit,
    onDelete: () -> Unit,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.outlinedCardColors(containerColor = CheckMateTheme.colors.paper),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = item.name,
                    onValueChange = onName,
                    label = { Text("Item") },
                    isError = item.name.isBlank(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete ${item.name}") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (Quantity.isWhole(item.quantityMilli)) {
                    val units = item.quantityMilli / Quantity.ONE
                    IconButton(onClick = { onQuantity(item.quantityMilli - Quantity.ONE) }, enabled = units > 1) {
                        Icon(Icons.Filled.Remove, contentDescription = "Fewer")
                    }
                    Text("$units×", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { onQuantity(item.quantityMilli + Quantity.ONE) }) {
                        Icon(Icons.Filled.Add, contentDescription = "More")
                    }
                } else {
                    // FIX-6: weighed items (0.352 kg) get a text field instead of a ±1 stepper.
                    QuantityField(item.quantityMilli, onQuantity, resetKey = item.key, modifier = Modifier.width(104.dp))
                }
                MoneyField(
                    valueMinor = item.unitPriceMinor,
                    onValueChange = onUnitPrice,
                    label = "Price each",
                    suffix = currency,
                    resetKey = item.key,
                    modifier = Modifier.weight(1f),
                )
            }
            if (item.quantityMilli != Quantity.ONE) {
                Text(
                    "${Quantity.format(item.quantityMilli)} × ${Money.format(item.unitPriceMinor)} = " +
                        Money.format(item.totalPriceMinor, currency),
                    style = MoneyType.line,
                    color = CheckMateTheme.colors.inkMuted,
                )
            }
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
        label = { Text("Qty") },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
