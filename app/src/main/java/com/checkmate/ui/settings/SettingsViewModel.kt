package com.checkmate.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.checkmate.config.GeminiConfig
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.RevolutLinkBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Editable copy of the settings; written to Room only on Save. */
data class SettingsForm(
    val revtag: String,
    val currency: String,
    val displayName: String,
    val defaultTipPercent: Double,
    val messageTemplate: String,
) {
    /** An empty revtag is allowed (payment links are then disabled). */
    val revtagError: String? get() = if (revtag.isBlank()) null else RevolutLinkBuilder.revtagError(revtag)
    val isValid: Boolean get() = revtagError == null
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val contactRepository: ContactRepository,
    val geminiConfig: GeminiConfig,
) : ViewModel() {

    private val _form = MutableStateFlow<SettingsForm?>(null)
    val form: StateFlow<SettingsForm?> = _form.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    val contacts: StateFlow<List<ContactEntity>> =
        contactRepository.recent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val s = settingsRepository.get()
            _form.value = SettingsForm(s.revtag, s.currency, s.displayName, s.defaultTipPercent, s.messageTemplate)
        }
    }

    fun edit(transform: (SettingsForm) -> SettingsForm) = _form.update { it?.let(transform) }

    fun resetTemplate() = edit { it.copy(messageTemplate = UserSettingsEntity.DEFAULT_MESSAGE_TEMPLATE) }

    fun save() {
        val f = _form.value ?: return
        if (!f.isValid) return
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(
                    revtag = f.revtag,
                    currency = f.currency,
                    displayName = f.displayName,
                    defaultTipPercent = f.defaultTipPercent,
                    messageTemplate = f.messageTemplate,
                )
            }
            _saved.value = true
        }
    }

    fun deleteContact(contact: ContactEntity) {
        viewModelScope.launch { contactRepository.delete(contact) }
    }
}
