package com.checkmate.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.RevolutLinkBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val query: String = "",
    val receipts: List<ReceiptSummary> = emptyList(),
    val owedToYou: List<CurrencyTotal> = emptyList(),
    val revtagSet: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    receiptRepository: ReceiptRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HomeUiState> = combine(
        query,
        query.flatMapLatest { receiptRepository.observeHistory(it) },
        receiptRepository.observeOutstanding(),
        settingsRepository.settings,
    ) { q, receipts, owed, settings ->
        HomeUiState(
            loading = false,
            query = q,
            receipts = receipts,
            owedToYou = owed,
            revtagSet = RevolutLinkBuilder.isValidRevtag(settings.revtag),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setQuery(text: String) {
        query.value = text
    }
}
