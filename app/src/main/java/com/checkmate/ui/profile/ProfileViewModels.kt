package com.checkmate.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.checkmate.data.db.dao.FriendBalance
import com.checkmate.data.db.dao.FriendCheck
import com.checkmate.data.db.dao.FriendSummary
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.repository.PendingReceiptDeletes
import com.checkmate.ui.navigation.FriendRoute
import kotlinx.coroutines.flow.map
import com.checkmate.data.db.entity.UserEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.repository.AccountResult
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.PasswordChangeResult
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.auth.AccountField
import com.checkmate.domain.auth.AccountForm
import com.checkmate.R
import com.checkmate.domain.PaymentMessageStrings
import com.checkmate.domain.auth.AccountValidator
import com.checkmate.text.StringResolver
import com.checkmate.text.defaultMessageTemplate
import com.checkmate.text.messageTemplate
import com.checkmate.text.paymentMessageStrings
import com.checkmate.text.resolve
import com.checkmate.text.resolveValues
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------------------------------------------------------- Profile (PROF-2)

data class ProfileUiState(
    val user: UserEntity? = null,
    val settings: UserSettingsEntity = UserSettingsEntity.DEFAULTS,
    val friendCount: Int = 0,
    val deleteError: String? = null,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val settingsRepository: SettingsRepository,
    contacts: ContactRepository,
    private val strings: StringResolver,
) : ViewModel() {
    private val deleteError = MutableStateFlow<String?>(null)

    val state: StateFlow<ProfileUiState> = combine(
        auth.currentUser,
        settingsRepository.settings,
        contacts.recent,
        deleteError,
    ) { user, settings, friends, error -> ProfileUiState(user, settings, friends.size, error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    /** Saved immediately: no separate Save button (PROF-2). */
    fun setCurrency(code: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(currency = code) } }
    }

    fun setDefaultTip(percent: Double) {
        viewModelScope.launch { settingsRepository.update { it.copy(defaultTipPercent = percent) } }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    /** AUTH-5. On success the session ends and the app shows Login. */
    fun deleteAccount(password: String) {
        viewModelScope.launch {
            if (!auth.deleteAccount(password)) deleteError.value = strings.get(R.string.profile_error_wrong_password)
        }
    }

    fun clearDeleteError() {
        deleteError.value = null
    }
}

// ---------------------------------------------------------------- Edit profile

data class EditProfileUiState(
    val loaded: Boolean = false,
    val form: AccountForm = AccountForm(),
    /** [AccountValidator] errors for [form], as text in the app's language (set by the ViewModel). */
    val fieldErrors: Map<AccountField, String> = emptyMap(),
    val serverErrors: Map<AccountField, String> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    val errors: Map<AccountField, String> get() = fieldErrors + serverErrors
    val canSave: Boolean get() = loaded && fieldErrors.isEmpty() && serverErrors.isEmpty() && !saving
}

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val strings: StringResolver,
) : ViewModel() {
    private val _state = MutableStateFlow(EditProfileUiState().validated())

    private fun EditProfileUiState.validated() =
        copy(fieldErrors = strings.resolveValues(AccountValidator.validateProfile(form)))
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val u = auth.currentUser.filterNotNull().first()
            _state.update {
                it.copy(
                    loaded = true,
                    form = AccountForm(u.firstName, u.lastName, u.username, u.email, revtag = u.revtag.orEmpty()),
                ).validated()
            }
        }
    }

    fun update(field: AccountField, value: String) = _state.update {
        val form = when (field) {
            AccountField.FIRST_NAME -> it.form.copy(firstName = value)
            AccountField.LAST_NAME -> it.form.copy(lastName = value)
            AccountField.USERNAME -> it.form.copy(username = value)
            AccountField.EMAIL -> it.form.copy(email = value)
            AccountField.PASSWORD -> it.form
            AccountField.REVTAG -> it.form.copy(revtag = value)
        }
        it.copy(form = form, serverErrors = it.serverErrors - field).validated()
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            when (val result = auth.updateProfile(s.form)) {
                AccountResult.Success -> _state.update { it.copy(saving = false, saved = true) }
                is AccountResult.Invalid ->
                    _state.update { it.copy(saving = false, serverErrors = strings.resolveValues(result.errors)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Change password


data class ChangePasswordUiState(
    val current: String = "",
    val new: String = "",
    val confirmPassword: String = "",
    val currentError: String? = null,
    val newError: String? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    val passwordsMatch: Boolean
        get() = confirmPassword.isNotEmpty() &&
                new == confirmPassword

    val passwordMismatch: Boolean
        get() = confirmPassword.isNotEmpty() &&
                new != confirmPassword

    val canSave: Boolean
        get() = current.isNotEmpty() &&
                newError == null &&
                passwordsMatch &&
                !saving
}


@HiltViewModel
class ChangePasswordViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val strings: StringResolver,
) : ViewModel() {
    private val _state = MutableStateFlow(ChangePasswordUiState(newError = newPasswordError("")))
    val state: StateFlow<ChangePasswordUiState> = _state.asStateFlow()

    private fun newPasswordError(value: String): String? = AccountValidator.passwordError(value)?.let(strings::resolve)

    fun setCurrent(value: String) = _state.update { it.copy(current = value, currentError = null) }
    fun setNew(value: String) = _state.update { it.copy(new = value, newError = newPasswordError(value)) }

    fun setConfirmPassword(value: String) = _state.update {
        it.copy(confirmPassword = value)
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            when (val r = auth.changePassword(s.current, s.new)) {
                PasswordChangeResult.Success -> _state.update { it.copy(saving = false, saved = true) }
                PasswordChangeResult.WrongCurrentPassword ->
                    _state.update { it.copy(saving = false, currentError = strings.get(R.string.profile_error_wrong_current_password)) }
                is PasswordChangeResult.InvalidNewPassword -> _state.update { it.copy(saving = false) }
            }
        }
    }
}

// ---------------------------------------------------------------- Payment message

data class MessageTemplateUiState(
    /** L10N-1: words and locale for the preview, in the app's language. */
    val messageStrings: PaymentMessageStrings,
    val loaded: Boolean = false,
    val template: String = "",
    val revtag: String = "",
    val currency: String = "RON",
    val saved: Boolean = false,
)

@HiltViewModel
class MessageTemplateViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val auth: AuthRepository,
    private val strings: StringResolver,
) : ViewModel() {
    private val _state = MutableStateFlow(MessageTemplateUiState(messageStrings = strings.paymentMessageStrings()))
    val state: StateFlow<MessageTemplateUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val s = settingsRepository.get()
            val user = auth.currentUser.first()
            _state.update {
                // No template of their own: show the default in the app's language (L10N-1).
                it.copy(loaded = true, template = strings.messageTemplate(s), revtag = user?.revtag.orEmpty(), currency = s.currency)
            }
        }
    }

    fun edit(value: String) = _state.update { it.copy(template = value) }

    fun reset() = edit(strings.defaultMessageTemplate())

    fun save() {
        // The default (in any language) is stored as "use the default", so it follows the app's language.
        val typed = _state.value.template
        val template = if (typed == strings.defaultMessageTemplate()) UserSettingsEntity.USE_DEFAULT_TEMPLATE else typed
        viewModelScope.launch {
            settingsRepository.update { it.copy(messageTemplate = template) }
            _state.update { it.copy(saved = true) }
        }
    }
}

// ---------------------------------------------------------------- Friend's checks (FRND-4)

data class FriendChecksUiState(
    val loading: Boolean = true,
    val friend: ContactEntity? = null,
    val checks: List<FriendCheck> = emptyList(),
) {
    /** Still owed across all checks, per currency (largest first). */
    val owed: List<Pair<String, Long>>
        get() = checks.filterNot { it.isPaid }.groupBy { it.currency }
            .map { (currency, list) -> currency to list.sumOf { it.amountOwedMinor } }
            .filter { it.second > 0 }.sortedByDescending { it.second }
}

@HiltViewModel
class FriendChecksViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    contacts: ContactRepository,
    pendingDeletes: PendingReceiptDeletes,
) : ViewModel() {
    private val contactId = savedStateHandle.toRoute<FriendRoute>().contactId

    val uiState: StateFlow<FriendChecksUiState> = combine(
        contacts.observe(contactId),
        contacts.checksFor(contactId),
        pendingDeletes.ids,
    ) { friend, checks, hidden ->
        FriendChecksUiState(loading = false, friend = friend, checks = checks.filterNot { it.receiptId in hidden })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FriendChecksUiState())
}

// ---------------------------------------------------------------- Friends (FRND-3)

@HiltViewModel
class FriendsViewModel @Inject constructor(
    private val contacts: ContactRepository,
    private val strings: StringResolver,
) : ViewModel() {
    val friends: StateFlow<List<FriendSummary>?> = contacts.withCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** FRND-4: contact id → what that friend still owes, per currency. */
    val balances: StateFlow<Map<Long, List<FriendBalance>>> = contacts.balances
        .map { list -> list.groupBy { it.contactId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** @return false when a friend with that name already exists. */
    fun add(name: String, phone: String) {
        viewModelScope.launch {
            val clean = name.trim()
            if (clean.isEmpty()) return@launch
            if (contacts.find(clean) != null) {
                _message.value = strings.get(R.string.friends_already_friend, clean)
            } else {
                contacts.findOrCreate(clean, phone)
                _message.value = strings.get(R.string.msg_saved_to_friends, clean)
            }
        }
    }

    fun rename(friend: FriendSummary, name: String, phone: String) {
        viewModelScope.launch {
            val clean = name.trim()
            if (clean.isEmpty()) return@launch
            val existing = contacts.find(clean)
            if (existing != null && existing.id != friend.contact.id) {
                _message.value = strings.get(R.string.friends_already_friend, clean)
            } else {
                contacts.update(friend.contact.copy(name = clean, phone = phone.trim().ifEmpty { null }))
            }
        }
    }

    fun delete(friend: FriendSummary) {
        viewModelScope.launch {
            contacts.delete(friend.contact)
            _message.value = strings.get(R.string.friends_deleted, friend.contact.name)
        }
    }

    fun messageShown() {
        _message.value = null
    }
}
