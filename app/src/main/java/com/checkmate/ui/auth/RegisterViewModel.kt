package com.checkmate.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.checkmate.data.repository.AccountResult
import com.checkmate.data.repository.AuthRepository
import com.checkmate.domain.auth.AccountField
import com.checkmate.domain.auth.AccountForm
import com.checkmate.domain.auth.AccountValidator
import com.checkmate.text.StringResolver
import com.checkmate.text.resolveValues
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RegisterUiState(
    val form: AccountForm = AccountForm(),
    val confirmPassword: String = "",
    /** [AccountValidator] errors for [form], as text in the app's language (set by the ViewModel). */
    val fieldErrors: Map<AccountField, String> = emptyMap(),
    /** Errors only the database can know (username/email taken). */
    val serverErrors: Map<AccountField, String> = emptyMap(),
    val submitting: Boolean = false,
) {
    val errors: Map<AccountField, String>
        get() = fieldErrors + serverErrors

    val passwordsMatch: Boolean
        get() = confirmPassword.isNotEmpty() &&
                form.password == confirmPassword

    val passwordMismatch: Boolean
        get() = confirmPassword.isNotEmpty() &&
                form.password != confirmPassword

    val canSubmit: Boolean
        get() = fieldErrors.isEmpty() &&
                serverErrors.isEmpty() &&
                passwordsMatch &&
                !submitting
}

/** AUTH-2. On success the session is set and the app switches to Home by itself. */
@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val strings: StringResolver,
) : ViewModel() {

    private val _state = MutableStateFlow(RegisterUiState().validated())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()

    fun update(field: AccountField, value: String) = _state.update {
        val form = when (field) {
            AccountField.FIRST_NAME -> it.form.copy(firstName = value)
            AccountField.LAST_NAME -> it.form.copy(lastName = value)
            AccountField.USERNAME -> it.form.copy(username = value)
            AccountField.EMAIL -> it.form.copy(email = value)
            AccountField.PASSWORD -> it.form.copy(password = value)
            AccountField.REVTAG -> it.form.copy(revtag = value)
        }
        it.copy(form = form, serverErrors = it.serverErrors - field).validated()
    }

    fun setConfirmPassword(value: String) = _state.update {
        it.copy(confirmPassword = value)
    }
    private fun RegisterUiState.validated() =
        copy(fieldErrors = strings.resolveValues(AccountValidator.validateRegistration(form)))

    fun submit() {
        val s = _state.value
        if (!s.canSubmit) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            when (val result = auth.register(s.form)) {
                AccountResult.Success -> _state.update { it.copy(submitting = false) }
                is AccountResult.Invalid -> _state.update { it.copy(submitting = false, serverErrors = strings.resolveValues(result.errors)) }
            }
        }
    }
}
