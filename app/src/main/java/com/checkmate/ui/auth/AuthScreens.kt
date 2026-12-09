package com.checkmate.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkmate.R
import com.checkmate.domain.auth.AccountField
import com.checkmate.ui.components.GuestCheck
import com.checkmate.ui.components.PasswordField
import com.checkmate.ui.components.RevtagField
import com.checkmate.ui.components.ValidatedTextField
import com.checkmate.ui.theme.CheckMateTheme
import com.checkmate.ui.theme.MoneyType

/** AUTH-3: sign in with username or email. */
@Composable
fun LoginScreen(viewModel: LoginViewModel, onCreateAccount: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = CheckMateTheme.colors
    Scaffold(containerColor = colors.desk) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            GuestCheck(eyebrow = stringResource(R.string.app_name)) {
                Text(stringResource(R.string.auth_tagline), style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(8.dp))
            ValidatedTextField(
                value = state.identifier,
                onValueChange = viewModel::setIdentifier,
                label = stringResource(R.string.auth_label_username_or_email),
                error = null,
                contentType = ContentType.Username,
                keyboardType = KeyboardType.Email,
                modifier = Modifier.fillMaxWidth(),
            )
            PasswordField(
                value = state.password,
                onValueChange = viewModel::setPassword,
                label = stringResource(R.string.label_password),
                error = null,
                imeAction = ImeAction.Done,
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = viewModel::signIn, enabled = state.canSubmit, modifier = Modifier.fillMaxWidth()) {
                when {
                    state.submitting -> CircularProgressIndicator(Modifier.padding(2.dp).height(18.dp), strokeWidth = 2.dp)
                    state.lockSecondsLeft > 0 -> Text(stringResource(R.string.auth_try_again_in_seconds, state.lockSecondsLeft))
                    else -> Text(stringResource(R.string.auth_action_sign_in))
                }
            }
            TextButton(onClick = onCreateAccount, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.auth_action_new_here))
            }
        }
    }
}

/** AUTH-2: First name, Last name, Username, Email, Password, Revtag (optional). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(viewModel: RegisterViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val errors = state.errors
    val colors = CheckMateTheme.colors
    fun showNow(field: AccountField) = field in state.serverErrors

    Scaffold(
        containerColor = colors.desk,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_create_account)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.desk),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.auth_cd_back_to_sign_in)) }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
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
                errors[AccountField.USERNAME], full, forceShowError = showNow(AccountField.USERNAME),
                contentType = ContentType.NewUsername,
            )
            ValidatedTextField(
                state.form.email, { viewModel.update(AccountField.EMAIL, it) }, stringResource(R.string.label_email),
                errors[AccountField.EMAIL], full, forceShowError = showNow(AccountField.EMAIL),
                contentType = ContentType.EmailAddress, keyboardType = KeyboardType.Email,
            )
            PasswordField(
                state.form.password,
                { viewModel.update(AccountField.PASSWORD, it) },
                stringResource(R.string.label_password),
                errors[AccountField.PASSWORD],
                full,
                helper = stringResource(R.string.validation_password_rule),
                contentType = ContentType.NewPassword,
            )

            PasswordField(
                value = state.confirmPassword,
                onValueChange = viewModel::setConfirmPassword,
                label = stringResource(R.string.label_confirm_password),
                error = if (state.passwordMismatch) {
                    stringResource(R.string.validation_password_mismatch)
                } else {
                    null
                },
                modifier = full,
                contentType = ContentType.NewPassword,
            )
            RevtagField(
                state.form.revtag, { viewModel.update(AccountField.REVTAG, it) },
                errors[AccountField.REVTAG], full,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = viewModel::submit, enabled = state.canSubmit, modifier = full) {
                if (state.submitting) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.action_create_account))
            }
            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.auth_action_have_account))
            }
            Text(
                stringResource(R.string.auth_stored_on_phone),
                style = MoneyType.eyebrow.copy(letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing),
                color = colors.inkMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
            )
        }
    }
}
