package com.checkmate.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.R
import com.checkmate.util.Dates
import com.checkmate.ui.components.PillTone
import com.checkmate.ui.components.StatusPill
import com.checkmate.ui.components.FinancialDisclaimerDialog
import com.checkmate.ui.theme.MoneyType
import com.checkmate.domain.model.Money
import com.checkmate.data.db.dao.FriendSummary
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.domain.PaymentRequest
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.TipPresets
import com.checkmate.domain.auth.AccountField
import com.checkmate.ui.components.CurrencyPicker
import com.checkmate.ui.components.EmptyState
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.MateAvatar
import com.checkmate.ui.components.PasswordField
import com.checkmate.ui.components.RevtagField
import com.checkmate.ui.components.SectionTitle
import com.checkmate.ui.components.ValidatedTextField
import com.checkmate.ui.theme.CheckMateTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    snackbar: SnackbarHostState? = null,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = CheckMateTheme.colors
    Scaffold(
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back)) }
                },
                actions = { actions() },
            )
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}

@Composable
private fun NavRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = CheckMateTheme.colors.paper),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

// ================================================================= Profile

/** PROF-2: account, payments, splitting, message, friends, password, sign out. */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onEditMessage: () -> Unit,
    onFriends: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = CheckMateTheme.colors
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // ENH-05: Financial disclaimer
    var showFinancialDisclaimer by rememberSaveable {
        mutableStateOf(false)
    }
    val user = state.user
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    val localeManager = remember(context) {
        context.getSystemService(LocaleManager::class.java)!!
    }

    val currentLanguage = remember(configuration, localeManager) {
        localeManager.applicationLocales.let { locales ->
            if (locales.isEmpty) "" else locales[0].language
        }
    }

    var showLanguageDialog by remember {
        mutableStateOf(false)
    }

    val currentLanguageLabel = stringResource(
        when (currentLanguage) {
            "en" -> R.string.profile_language_english
            "ro" -> R.string.profile_language_romanian
            else -> R.string.profile_language_system
        }
    )
    ProfileScaffold(title = stringResource(R.string.label_profile), onBack = onBack) { padding ->
        if (user == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@ProfileScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GuestCheck(eyebrow = stringResource(R.string.profile_section_account)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MateAvatar(user.fullName, size = 56.dp, modifier = Modifier.clearAndSetSemantics { })
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user.fullName, style = MaterialTheme.typography.titleLarge)
                        Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                        Text(user.email, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                    }
                }
                OutlinedButton(onClick = onEditProfile, modifier = Modifier.padding(top = 12.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = null)
                    Text(stringResource(R.string.action_edit_profile), modifier = Modifier.padding(start = 8.dp))
                }
            }

            SectionTitle(stringResource(R.string.profile_section_payments))
            Card {
                NavRow(
                    title = stringResource(R.string.label_revtag_optional),
                    subtitle = user.revtag?.let { "@$it" } ?: stringResource(R.string.profile_revtag_not_set),
                    onClick = onEditProfile,
                )
            }
            CurrencyPicker(state.settings.currency, viewModel::setCurrency, Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.profile_currency_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(start = 4.dp),
            )

            SectionTitle(stringResource(R.string.profile_section_splitting))
            Text(stringResource(R.string.profile_default_tip), style = MaterialTheme.typography.bodyMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TipPresets.PERCENTS.forEachIndexed { index, pct ->
                    SegmentedButton(
                        selected = state.settings.defaultTipPercent == pct,
                        onClick = { viewModel.setDefaultTip(pct) },
                        shape = SegmentedButtonDefaults.itemShape(index, TipPresets.PERCENTS.size),
                        label = { Text(stringResource(R.string.profile_tip_percent, pct.toInt())) },
                    )
                }
            }

            SectionTitle(stringResource(R.string.profile_section_more))
            Card {
                NavRow(
                    stringResource(R.string.label_payment_message),
                    stringResource(R.string.profile_payment_message_subtitle),
                    onEditMessage,
                )
                HorizontalDivider()
                NavRow(
                    stringResource(R.string.profile_friends_with_count, state.friendCount),
                    stringResource(R.string.profile_friends_subtitle),
                    onFriends,
                )
                HorizontalDivider()

                // ENH-03: In-app language selector
                NavRow(
                    title = stringResource(R.string.profile_language),
                    subtitle = currentLanguageLabel,
                    onClick = { showLanguageDialog = true },
                )

                HorizontalDivider()
                NavRow(
                    stringResource(R.string.action_change_password),
                    null,
                    onChangePassword,
                )
            }

            // ENH-05: Legal information
            SectionTitle(
                stringResource(R.string.legal_title)
            )

            Card {
                NavRow(
                    title = stringResource(
                        R.string.financial_disclaimer_title
                    ),
                    onClick = {
                        showFinancialDisclaimer = true
                    },
                )
            }

            Spacer(Modifier.padding(4.dp))
            TextButton(onClick = { confirmSignOut = true }) {
                Text(stringResource(R.string.action_sign_out))
            }
            TextButton(onClick = { confirmDelete = true }) {
                Text(
                    stringResource(R.string.action_delete_account),
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.padding(8.dp))
        }
    }

    if (showFinancialDisclaimer) {
        FinancialDisclaimerDialog(
            mandatory = false,
            onConfirm = {
                showFinancialDisclaimer = false
            },
            onDismiss = {
                showFinancialDisclaimer = false
            },
        )
    }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            currentLanguage = currentLanguage,
            onDismiss = { showLanguageDialog = false },
            onConfirm = { language ->
                showLanguageDialog = false
                if (language != currentLanguage) {
                    localeManager.applicationLocales =
                        if (language.isEmpty()) LocaleList.getEmptyLocaleList()
                        else LocaleList.forLanguageTags(language)
                }
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.profile_sign_out_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_body)) },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; viewModel.signOut() }) { Text(stringResource(R.string.action_sign_out)) } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmDelete) {
        DeleteAccountDialog(
            error = state.deleteError,
            onConfirm = viewModel::deleteAccount,
            onDismiss = { confirmDelete = false; viewModel.clearDeleteError() },
        )
    }
}

/** ENH-03: Select the application language. */
@Composable
private fun LanguageSelectionDialog(
    currentLanguage: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var selectedLanguage by rememberSaveable { mutableStateOf(currentLanguage) }
    val languages = listOf(
        "" to R.string.profile_language_system,
        "en" to R.string.profile_language_english,
        "ro" to R.string.profile_language_romanian,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_language_title)) },
        text = {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                languages.forEach { (code, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = selectedLanguage == code,
                            onClick = { selectedLanguage = code },
                            role = Role.RadioButton,
                        ).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedLanguage == code, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(label))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedLanguage) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** AUTH-5: asks for the password, then deletes the account and everything it owns. */
@Composable
private fun DeleteAccountDialog(error: String?, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_delete_account_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.profile_delete_account_body))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.label_current_password),
                    error = error,
                    forceShowError = true,
                    imeAction = ImeAction.Done,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.action_delete_account), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ================================================================= Edit profile

@Composable
fun EditProfileScreen(viewModel: EditProfileViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    val errors = state.errors
    fun now(f: AccountField) = f in state.serverErrors

    ProfileScaffold(
        title = stringResource(R.string.action_edit_profile),
        onBack = onBack,
        actions = { TextButton(onClick = viewModel::save, enabled = state.canSave) { Text(stringResource(R.string.action_save)) } },
    ) { padding ->
        if (!state.loaded) return@ProfileScaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val full = Modifier.fillMaxWidth()
            ValidatedTextField(
                state.form.firstName, { viewModel.update(AccountField.FIRST_NAME, it) }, stringResource(R.string.label_first_name),
                errors[AccountField.FIRST_NAME], full, contentType = ContentType.PersonFirstName,
                capitalization = KeyboardCapitalization.Words,
            )
            ValidatedTextField(
                state.form.lastName, { viewModel.update(AccountField.LAST_NAME, it) }, stringResource(R.string.label_last_name),
                errors[AccountField.LAST_NAME], full, contentType = ContentType.PersonLastName,
                capitalization = KeyboardCapitalization.Words,
            )
            ValidatedTextField(
                state.form.username, { viewModel.update(AccountField.USERNAME, it) }, stringResource(R.string.label_username),
                errors[AccountField.USERNAME], full, forceShowError = now(AccountField.USERNAME),
                contentType = ContentType.NewUsername,
            )
            ValidatedTextField(
                state.form.email, { viewModel.update(AccountField.EMAIL, it) }, stringResource(R.string.label_email),
                errors[AccountField.EMAIL], full, forceShowError = now(AccountField.EMAIL),
                contentType = ContentType.EmailAddress, keyboardType = KeyboardType.Email,
            )
            RevtagField(state.form.revtag, { viewModel.update(AccountField.REVTAG, it) }, errors[AccountField.REVTAG], full)
        }
    }
}

// ================================================================= Change password


@Composable
fun ChangePasswordScreen(
    viewModel: ChangePasswordViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    ProfileScaffold(
        title = stringResource(R.string.action_change_password),
        onBack = onBack
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PasswordField(
                value = state.current,
                onValueChange = viewModel::setCurrent,
                label = stringResource(R.string.label_current_password),
                error = state.currentError,
                modifier = Modifier.fillMaxWidth(),
                forceShowError = true,
                imeAction = ImeAction.Next,
            )

            PasswordField(
                value = state.new,
                onValueChange = viewModel::setNew,
                label = stringResource(R.string.profile_label_new_password),
                error = state.newError,
                modifier = Modifier.fillMaxWidth(),
                helper = stringResource(R.string.validation_password_rule),
                contentType = ContentType.NewPassword,
                imeAction = ImeAction.Next,
            )

            PasswordField(
                value = state.confirmPassword,
                onValueChange = viewModel::setConfirmPassword,
                label = stringResource(R.string.label_confirm_new_password),
                error = if (state.passwordMismatch) {
                    stringResource(R.string.validation_password_mismatch)
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
                forceShowError = true,
                contentType = ContentType.NewPassword,
                imeAction = ImeAction.Done,
            )

            Button(
                onClick = viewModel::save,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_change_password))
            }
        }
    }
}


// ================================================================= Payment message

@Composable
fun MessageTemplateScreen(viewModel: MessageTemplateViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = CheckMateTheme.colors
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    ProfileScaffold(
        title = stringResource(R.string.label_payment_message),
        onBack = onBack,
        actions = { TextButton(onClick = viewModel::save, enabled = state.loaded) { Text(stringResource(R.string.action_save)) } },
    ) { padding ->
        if (!state.loaded) return@ProfileScaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.template,
                onValueChange = viewModel::edit,
                label = { Text(stringResource(R.string.profile_label_template)) },
                supportingText = { Text(stringResource(R.string.profile_template_placeholders)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = viewModel::reset) { Text(stringResource(R.string.profile_action_reset_template)) }
            GuestCheck(eyebrow = stringResource(R.string.profile_preview)) {
                Text(preview(state, previewSample()), style = MaterialTheme.typography.bodyMedium)
            }
            if (!RevolutLinkBuilder.isValidRevtag(state.revtag)) {
                Text(
                    stringResource(R.string.profile_template_no_revtag),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

/** Sample shown in the template preview, in the phone's language. */
private data class PreviewSample(val mate: String, val merchant: String, val items: List<String>)

@Composable
private fun previewSample() = PreviewSample(
    mate = stringResource(R.string.profile_preview_mate),
    merchant = stringResource(R.string.profile_preview_merchant),
    items = listOf(stringResource(R.string.profile_preview_item_1), stringResource(R.string.profile_preview_item_2)),
)

private fun preview(state: MessageTemplateUiState, sample: PreviewSample): String = PaymentMessageBuilder.build(
    state.template,
    PaymentRequest(
        mateName = sample.mate,
        merchant = sample.merchant,
        dateMillis = System.currentTimeMillis(),
        amountMinor = 4400,
        currency = state.currency,
        itemLabels = sample.items,
        link = RevolutLinkBuilder.buildOrNull(state.revtag, state.currency, 4400L),
    ),
    state.messageStrings,
)

// ================================================================= Friends (FRND-3)

@Composable
fun FriendsScreen(viewModel: FriendsViewModel, onBack: () -> Unit, onOpenFriend: (Long) -> Unit = {}) {
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<FriendSummary?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<FriendSummary?>(null) }
    val colors = CheckMateTheme.colors

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    ProfileScaffold(
        title = stringResource(R.string.profile_friends_title),
        onBack = onBack,
        snackbar = snackbar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                text = { Text(stringResource(R.string.action_add_friend)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        val list = friends
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Groups,
                    title = stringResource(R.string.profile_friends_empty_title),
                    body = stringResource(R.string.profile_friends_empty_body),
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.contact.id }) { friend ->
                    val owed = balances[friend.contact.id].orEmpty()
                    // FRND-4: the whole card opens the friend's checks.
                    Card(onClick = { onOpenFriend(friend.contact.id) }) {
                        ListItem(
                            headlineContent = { Text(friend.contact.name) },
                            supportingContent = {
                                Column {
                                    Text(
                                        pluralStringResource(R.plurals.profile_friend_on_checks, friend.checkCount, friend.checkCount),
                                        color = colors.inkMuted,
                                    )
                                    if (owed.isNotEmpty()) {
                                        Text(
                                            stringResource(
                                                R.string.profile_friend_owes,
                                                owed.joinToString(" · ") { Money.format(it.amountMinor, it.currency) },
                                            ),
                                            style = MoneyType.line,
                                            color = colors.owed,
                                        )
                                    } else if (friend.checkCount > 0) {
                                        Text(stringResource(R.string.profile_friend_settled_up), color = colors.inkMuted, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            },
                            leadingContent = {
                                MateAvatar(friend.contact.name, colorHex = friend.contact.colorHex, modifier = Modifier.clearAndSetSemantics { })
                            },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { editing = friend }) {
                                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.profile_cd_rename_friend, friend.contact.name))
                                    }
                                    IconButton(onClick = { deleting = friend }) {
                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.profile_cd_delete_friend, friend.contact.name))
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = colors.paper),
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        FriendDialog(title = stringResource(R.string.action_add_friend), initialName = "", initialPhone = "",
            confirm = stringResource(R.string.action_add),
            onConfirm = { n, p -> viewModel.add(n, p); adding = false }, onDismiss = { adding = false })
    }
    editing?.let { f ->
        FriendDialog(title = stringResource(R.string.profile_rename_friend_title), initialName = f.contact.name, initialPhone = f.contact.phone.orEmpty(),
            confirm = stringResource(R.string.action_save), onConfirm = { n, p -> viewModel.rename(f, n, p); editing = null }, onDismiss = { editing = null })
    }
    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.profile_delete_friend_title, f.contact.name)) },
            text = { Text(stringResource(R.string.profile_delete_friend_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(f); deleting = null }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun FriendDialog(
    title: String,
    initialName: String,
    initialPhone: String,
    confirm: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ValidatedTextField(name, { name = it }, stringResource(R.string.label_name), null, capitalization = KeyboardCapitalization.Words)
                ValidatedTextField(
                    phone, { phone = it }, stringResource(R.string.profile_label_phone_optional), null,
                    keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(name, phone) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** FRND-4: everything one friend is on, with what they still owe. */
@Composable
fun FriendChecksScreen(viewModel: FriendChecksViewModel, onBack: () -> Unit, onOpenReceipt: (Long) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = CheckMateTheme.colors
    val name = state.friend?.name.orEmpty()
    val fallbackTitle = stringResource(R.string.profile_friend_title_fallback)
    ProfileScaffold(title = name.ifEmpty { fallbackTitle }, onBack = onBack) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.checks.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Filled.Groups,
                    title = stringResource(R.string.profile_friend_checks_empty_title, name),
                    body = stringResource(R.string.profile_friend_checks_empty_body, name),
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "balance") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Text(
                            stringResource(
                                if (state.owed.isEmpty()) R.string.profile_friend_eyebrow_settled_up
                                else R.string.profile_friend_eyebrow_still_owes,
                            ),
                            style = MoneyType.eyebrow,
                            color = colors.inkMuted,
                        )
                        if (state.owed.isEmpty()) {
                            Text(stringResource(R.string.profile_friend_paid_back_all, name), style = MaterialTheme.typography.bodyLarge)
                        } else {
                            state.owed.forEach { (currency, amount) ->
                                Text(Money.format(amount, currency), style = MoneyType.hero, color = colors.owed)
                            }
                        }
                    }
                }
                items(state.checks, key = { it.receiptId }) { check ->
                    Card(onClick = { onOpenReceipt(check.receiptId) }) {
                        ListItem(
                            headlineContent = { Text(check.merchantName, maxLines = 1) },
                            supportingContent = { Text(Dates.format(check.receiptDate), color = colors.inkMuted) },
                            trailingContent = {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Money.format(check.amountOwedMinor, check.currency), style = MoneyType.body)
                                    StatusPill(
                                        stringResource(if (check.isPaid) R.string.label_paid else R.string.profile_status_owes),
                                        if (check.isPaid) PillTone.Settled else PillTone.Neutral,
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = colors.paper),
                        )
                    }
                }
            }
        }
    }
}
