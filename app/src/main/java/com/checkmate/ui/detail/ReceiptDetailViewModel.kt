package com.checkmate.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.db.relation.ReceiptWithDetails
import com.checkmate.data.db.relation.toDraft
import com.checkmate.data.db.relation.toShare
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.ui.navigation.ReceiptRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import com.checkmate.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReceiptDetailUiState(
    val loading: Boolean = true,
    val receipt: ReceiptWithDetails? = null,
    val settings: UserSettingsEntity = UserSettingsEntity.DEFAULTS,
    /** From the account; empty when not set (Revtag is optional). */
    val revtag: String = "",
)

@HiltViewModel
class ReceiptDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val receiptRepository: ReceiptRepository,
    settingsRepository: SettingsRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    private val receiptId: Long = savedStateHandle.toRoute<ReceiptRoute>().id

    val uiState: StateFlow<ReceiptDetailUiState> = combine(
        receiptRepository.observeReceipt(receiptId),
        settingsRepository.settings,
        authRepository.currentUser,
    ) { receipt, settings, user ->
        ReceiptDetailUiState(loading = false, receipt = receipt, settings = settings, revtag = user?.revtag.orEmpty())
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReceiptDetailUiState())

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun setPaid(mateId: Long, paid: Boolean) {
        viewModelScope.launch { receiptRepository.setMatePaid(mateId, paid) }
    }

    fun delete() {
        viewModelScope.launch {
            receiptRepository.deleteReceipt(receiptId)
            _deleted.value = true
        }
    }

    /** Same message as on the Summary screen, rebuilt from the saved receipt. */
    fun paymentMessage(mate: MateEntity): String? {
        val state = uiState.value
        val draft = state.receipt?.toDraft() ?: return null
        val draftMate = draft.mates.firstOrNull { it.key == mate.id.toString() } ?: return null
        val request = PaymentMessageBuilder.requestFor(draft, draftMate, mate.toShare(), state.revtag) ?: return null
        return PaymentMessageBuilder.build(state.settings.messageTemplate, request)
    }
}
