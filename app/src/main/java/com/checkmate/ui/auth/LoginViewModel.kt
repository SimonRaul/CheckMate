package com.checkmate.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.checkmate.R
import com.checkmate.data.repository.AuthRepository
import com.checkmate.domain.auth.LoginThrottle
import com.checkmate.text.StringResolver
import com.checkmate.util.Clock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val identifier: String = "",
    val password: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
    /** Seconds until sign-in is allowed again after 5 failures; 0 when not locked. */
    val lockSecondsLeft: Int = 0,
) {
    val canSubmit: Boolean get() = identifier.isNotBlank() && password.isNotEmpty() && !submitting && lockSecondsLeft == 0
}

/** AUTH-3. A successful sign-in updates the session; the app then switches to Home by itself. */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val clock: Clock,
    private val strings: StringResolver,
) : ViewModel() {

    private val throttle = LoginThrottle(clock)
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun setIdentifier(value: String) = _state.update { it.copy(identifier = value, error = null) }

    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }

    fun signIn() {
        val s = _state.value
        if (!s.canSubmit) return
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val ok = auth.signIn(s.identifier, s.password)
            if (ok) {
                throttle.onSuccess()
                _state.update { it.copy(submitting = false) }
            } else {
                throttle.onFailure()
                _state.update { it.copy(submitting = false, password = "", error = strings.get(WRONG_CREDENTIALS)) }
                if (throttle.isLocked()) runCountdown()
            }
        }
    }

    private suspend fun runCountdown() {
        while (throttle.isLocked()) {
            val seconds = ((throttle.remainingLockMillis() + 999) / 1000).toInt()
            _state.update { it.copy(lockSecondsLeft = seconds) }
            delay(250)
        }
        _state.update { it.copy(lockSecondsLeft = 0) }
    }

    companion object {
        /** One generic message: never reveals whether the username or the password was wrong. */
        @StringRes val WRONG_CREDENTIALS: Int = R.string.auth_error_wrong_credentials
    }
}
