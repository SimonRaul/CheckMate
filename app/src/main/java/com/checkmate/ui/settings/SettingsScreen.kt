package com.checkmate.ui.settings

import androidx.compose.foundation.layout.Arrangement
import com.checkmate.ui.theme.CheckMateTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.domain.PaymentRequest
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.ui.components.CurrencyPicker
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.SectionTitle

private val TIP_PRESETS = listOf(0.0, 5.0, 10.0, 15.0, 20.0)

/** Screen 7: Revtag, currency, defaults, message template, saved friends. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()

    LaunchedEffect(saved) { if (saved) onBack() }

    Scaffold(
        containerColor = CheckMateTheme.colors.desk,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CheckMateTheme.colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = form?.isValid == true) { Text("Save") }
                },
            )
        },
    ) { padding ->
        val f = form
        if (f == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Revolut ----
            SectionTitle("Revolut payments")
            OutlinedTextField(
                value = f.revtag,
                onValueChange = { v -> viewModel.edit { it.copy(revtag = v.removePrefix("@").trim()) } },
                label = { Text("Your Revtag") },
                prefix = { Text("@") },
                isError = f.revtagError != null,
                supportingText = {
                    val error = f.revtagError
                    when {
                        error != null -> Text(error)
                        f.revtag.isBlank() -> Text("Needed to create payment links, e.g. @raulal96w4")
                        else -> Text("Link: " + RevolutLinkBuilder.build(f.revtag, f.currency, 1000L) + "  (10.00 ${f.currency})")
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            CurrencyPicker(
                selected = f.currency,
                onSelect = { code -> viewModel.edit { it.copy(currency = code) } },
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- You ----
            SectionTitle("You")
            OutlinedTextField(
                value = f.displayName,
                onValueChange = { v -> viewModel.edit { it.copy(displayName = v) } },
                label = { Text("Your name (optional)") },
                supportingText = { Text("Shown as the payer and in group messages") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- Tip ----
            SectionTitle("Default tip")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TIP_PRESETS.forEachIndexed { index, pct ->
                    SegmentedButton(
                        selected = f.defaultTipPercent == pct,
                        onClick = { viewModel.edit { it.copy(defaultTipPercent = pct) } },
                        shape = SegmentedButtonDefaults.itemShape(index, TIP_PRESETS.size),
                        label = { Text("${pct.toInt()}%") },
                    )
                }
            }

            // ---- Message ----
            SectionTitle("Payment message")
            OutlinedTextField(
                value = f.messageTemplate,
                onValueChange = { v -> viewModel.edit { it.copy(messageTemplate = v) } },
                label = { Text("Template") },
                supportingText = {
                    Text(
                        "Placeholders: {name} {merchant} {date} {amount} {currency} {items} {link}" +
                            if ("{link}" !in f.messageTemplate) "\nNo {link}: it will be added at the end." else "",
                    )
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = viewModel::resetTemplate) { Text("Reset to default") }
            if (f.revtagError == null && f.revtag.isNotBlank()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Preview", style = MaterialTheme.typography.labelMedium)
                        Text(previewMessage(f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // ---- Saved friends ----
            SectionTitle("Saved mates (${contacts.size})")
            if (contacts.isEmpty()) {
                Text(
                    "Mates you split with are saved here automatically.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            contacts.forEach { contact ->
                ListItem(
                    headlineContent = { Text(contact.name) },
                    leadingContent = { MateAvatar(contact.name, colorHex = contact.colorHex) },
                    trailingContent = {
                        IconButton(onClick = { viewModel.deleteContact(contact) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove ${contact.name}")
                        }
                    },
                )
            }

            // ---- AI ----
            HorizontalDivider()
            SectionTitle("Receipt scanning")
            val ai = viewModel.geminiConfig
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (ai.isConfigured) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (ai.isConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Text(
                    if (ai.isConfigured) "Gemini: ${ai.model}" + (if (ai.fallbackModel.isNotBlank()) " (fallback ${ai.fallbackModel})" else "")
                    else "No API key. Add GEMINI_API_KEY to .env and rebuild.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(onClick = viewModel::save, enabled = f.isValid, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Text("Save settings")
            }
        }
    }
}

private fun previewMessage(f: SettingsForm): String = PaymentMessageBuilder.build(
    f.messageTemplate,
    PaymentRequest(
        mateName = "Ana",
        merchant = "Trattoria Roma",
        dateMillis = System.currentTimeMillis(),
        amountMinor = 4400,
        currency = f.currency,
        itemLabels = listOf("Pizza", "½ Wine"),
        link = RevolutLinkBuilder.build(f.revtag, f.currency, 4400L),
    ),
)
