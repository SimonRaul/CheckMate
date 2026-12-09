package com.checkmate.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.checkmate.R

/**
 * Text field that shows its error only after the person leaves the field (or after a
 * submit attempt, [forceShowError]) — never while they are still typing (AUTH-2).
 */
@Composable
fun ValidatedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    forceShowError: Boolean = false,
    helper: String? = null,
    prefix: String? = null,
    contentType: ContentType? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    var hadFocus by rememberSaveable { mutableStateOf(false) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val showError = error != null && (touched || forceShowError)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        isError = showError,
        supportingText = when {
            showError -> ({ Text(error.orEmpty()) })
            helper != null -> ({ Text(helper) })
            else -> null
        },
        singleLine = true,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            capitalization = capitalization,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        modifier = modifier
            .onFocusChanged {
                if (hadFocus && !it.isFocused) touched = true
                hadFocus = it.isFocused
            }
            .then(if (contentType != null) Modifier.semantics { this.contentType = contentType } else Modifier),
    )
}

/** Password field with a show/hide toggle. */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    forceShowError: Boolean = false,
    helper: String? = null,
    contentType: ContentType = ContentType.Password,
    imeAction: ImeAction = ImeAction.Next,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    ValidatedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        error = error,
        modifier = modifier,
        forceShowError = forceShowError,
        helper = helper,
        contentType = contentType,
        keyboardType = KeyboardType.Password,
        imeAction = imeAction,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.components_cd_hide_password else R.string.components_cd_show_password,
                    ),
                )
            }
        },
    )
}

/**
 * English text of [R.string.components_revtag_helper], kept only so UI tests
 * (AuthScreensTest) can find the helper node. The UI reads the string resource.
 */
const val REVTAG_HELPER = "Lets mates pay you with one tap on Revolut"

/**
 * Optional Revtag. Only a short helper under it — no example link (PROF-4).
 */
@Composable
fun RevtagField(
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
    forceShowError: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
) {
    ValidatedTextField(
        value = value,
        onValueChange = { onValueChange(it.removePrefix("@").trim()) },
        label = stringResource(R.string.label_revtag_optional),
        error = error,
        modifier = modifier,
        forceShowError = forceShowError,
        helper = stringResource(R.string.components_revtag_helper),
        prefix = "@",
        imeAction = imeAction,
    )
}
