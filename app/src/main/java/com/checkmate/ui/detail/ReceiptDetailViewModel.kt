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
import com.checkmate.data.repository.PendingReceiptDeletes
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.text.StringResolver
import com.checkmate.text.messageTemplate
import com.checkmate.text.paymentMessageStrings
import com.checkmate.ui.navigation.ReceiptRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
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
    private val contacts: ContactRepository,
    private val pendingDeletes: PendingReceiptDeletes,
    private val strings: StringResolver,
) : ViewModel() {

    /** FRND-2 snackbar: [created] false means linked to an existing friend (nothing to undo). */
    data class FriendSaved(val name: String, val mateId: Long, val contactId: Long, val created: Boolean)

    private val friendEvents = Channel<FriendSaved>(Channel.BUFFERED)
    val friendSaved: Flow<FriendSaved> = friendEvents.receiveAsFlow()

    fun saveAsFriend(mate: MateEntity) {
        if (mate.isPayer || mate.contactId != null) return
        viewModelScope.launch {
            val existing = contacts.find(mate.displayName)
            val contact = existing ?: contacts.findOrCreate(mate.displayName)
            receiptRepository.linkMateToFriend(mate.id, contact.id)
            friendEvents.send(FriendSaved(mate.displayName, mate.id, contact.id, created = existing == null))
        }
    }

    fun undoSaveFriend(event: FriendSaved) {
        viewModelScope.launch {
            receiptRepository.linkMateToFriend(event.mateId, null)
            if (event.created) contacts.deleteById(event.contactId)
        }
    }

    private val receiptId: Long = savedStateHandle.toRoute<ReceiptRoute>().id

    val uiState: StateFlow<ReceiptDetailUiState> = combine(
        receiptRepository.observeReceipt(receiptId),
        settingsRepository.settings,
        authRepository.currentUser,
    ) { receipt, settings, user ->
        ReceiptDetailUiState(loading = false, receipt = receipt, settings = settings, revtag = user?.revtag.orEmpty())
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReceiptDetailUiState())

    /** FEAT-1: set by the edit flow on return, e.g. "Ana's share changed, so Ana is marked unpaid." */
    val notice: StateFlow<String?> = savedStateHandle.getStateFlow(NOTICE, null)
    private val handle = savedStateHandle

    fun noticeShown() {
        handle[NOTICE] = null
    }

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    fun setPaid(mateId: Long, paid: Boolean) {
        viewModelScope.launch { receiptRepository.setMatePaid(mateId, paid) }
    }

    /** FIX-4: hide now, delete after the Undo window (Home shows "Check deleted · Undo"). */
    fun delete() {
        pendingDeletes.delete(receiptId)
        _deleted.value = true
    }

    /** Same message as on the Summary screen, rebuilt from the saved receipt. */
    fun paymentMessage(mate: MateEntity): String? {
        val state = uiState.value
        val draft = state.receipt?.toDraft() ?: return null
        val draftMate = draft.mates.firstOrNull { it.key == mate.id.toString() } ?: return null
        val request = PaymentMessageBuilder.requestFor(draft, draftMate, mate.toShare(), state.revtag) ?: return null
        return PaymentMessageBuilder.build(strings.messageTemplate(state.settings), request, strings.paymentMessageStrings())
    }

    companion object {
        /** SavedStateHandle key for [notice]. */
        const val NOTICE = "edit_notice"
    }
}
