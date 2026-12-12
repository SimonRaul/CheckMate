
package com.checkmate.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.session.AppPreferences
import com.checkmate.ui.components.FinancialDisclaimerDialog
import com.checkmate.ui.navigation.AuthNavHost
import com.checkmate.ui.navigation.CheckMateNavHost
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppState {

    data object Loading : AppState

    data object SignedOut : AppState

    data class DisclaimerRequired(
        val userId: Long,
    ) : AppState

    data class SignedIn(
        val userId: Long,
    ) : AppState
}

@HiltViewModel
class AppViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val preferences: AppPreferences,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<AppState> = auth.currentUser
        .map { user -> user?.id }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) {
                flowOf<AppState>(AppState.SignedOut)
            } else {
                preferences
                    .financialDisclaimerAccepted(userId)
                    .map<Boolean, AppState> { accepted ->
                        if (accepted) {
                            AppState.SignedIn(userId)
                        } else {
                            AppState.DisclaimerRequired(userId)
                        }
                    }
                    .onStart {
                        emit(AppState.Loading)
                    }
            }
        }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            AppState.Loading,
        )

    fun acceptFinancialDisclaimer() {
        val current = state.value

        if (current !is AppState.DisclaimerRequired) return

        viewModelScope.launch {
            preferences.acceptFinancialDisclaimer(
                current.userId
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            auth.signOut()
        }
    }
}

/**
 * AUTH-4: Authentication navigation.
 * ENH-05: Financial disclaimer acknowledgment.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {

    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val s = state) {

        AppState.Loading -> Unit

        AppState.SignedOut -> AuthNavHost()

        is AppState.DisclaimerRequired -> key(s.userId) {
            Surface(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    FinancialDisclaimerDialog(
                        mandatory = true,
                        onConfirm = viewModel::acceptFinancialDisclaimer,
                        onDismiss = viewModel::signOut,
                    )
                }
            }
        }

        is AppState.SignedIn -> key(s.userId) {
            CheckMateNavHost()
        }
    }
}
