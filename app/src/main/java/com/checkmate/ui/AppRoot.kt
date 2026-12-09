package com.checkmate.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.checkmate.data.repository.AuthRepository
import com.checkmate.ui.navigation.AuthNavHost
import com.checkmate.ui.navigation.CheckMateNavHost
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface AppState {
    /** Reading the session; the splash screen stays up meanwhile (no Home flash). */
    data object Loading : AppState
    data object SignedOut : AppState
    data class SignedIn(val userId: Long) : AppState
}

@HiltViewModel
class AppViewModel @Inject constructor(auth: AuthRepository) : ViewModel() {
    val state: StateFlow<AppState> = auth.currentUser
        .map { user -> if (user == null) AppState.SignedOut else AppState.SignedIn(user.id) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)
}

/**
 * AUTH-4. Signed out → Login/Register; signed in → the app. Each side has its own
 * NavHost, so switching drops the other's back stack: Back on Home exits the app and
 * signing out never leaves screens behind.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val s = state) {
        AppState.Loading -> Unit
        AppState.SignedOut -> AuthNavHost()
        // Keyed by user, so a different account never sees the previous one's screens.
        is AppState.SignedIn -> androidx.compose.runtime.key(s.userId) { CheckMateNavHost() }
    }
}
