package com.checkmate.ui.newreceipt

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.first
import com.checkmate.data.db.relation.toDraft
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.checkmate.R
import com.checkmate.config.GeminiConfig
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.remote.GeminiReceiptParser
import com.checkmate.data.repository.AuthRepository
import com.checkmate.data.repository.ContactRepository
import com.checkmate.data.session.AppPreferences
import com.checkmate.data.repository.ReceiptRepository
import com.checkmate.data.repository.SettingsRepository
import com.checkmate.domain.EditNotice
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.domain.RevolutLinkBuilder
import com.checkmate.domain.SplitCalculator
import com.checkmate.domain.SplitResult
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.Quantity
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.domain.model.ScanError
import com.checkmate.domain.model.ScanResult
import com.checkmate.text.StringResolver
import com.checkmate.text.messageTemplate
import com.checkmate.text.paymentMessageStrings
import com.checkmate.text.resolve
import com.checkmate.util.ImageProcessor
import com.checkmate.util.Dates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

sealed interface ScanState {
    data object Idle : ScanState
    data object Processing : ScanState
    data class Failed(val error: ScanError, val detail: String?) : ScanState {
        /** FIX-2: "Try again" re-sends the same photo, so it only shows when that could work. */
        val canRetry: Boolean get() = error.retryable
    }
}

/** The four screens of the new-check flow; each one-off event is addressed to one of them. */
enum class FlowScreen { Scan, Review, Assign, Summary }

/** FIX-9: an event waiting for its screen; it stays until that screen [NewReceiptViewModel.consume]s it. */
data class PendingEvent(val id: Long, val screen: FlowScreen, val event: NewReceiptEvent)

sealed interface NewReceiptEvent {
    data object OpenReview : NewReceiptEvent
    /** [notice]: FEAT-1 message for the detail screen, e.g. who was marked unpaid. */
    data class Saved(val receiptId: Long, val notice: String? = null) : NewReceiptEvent
    data class Message(val text: String) : NewReceiptEvent

    /** FRND-2. [created] is false when the name matched an existing friend (linked, nothing to undo). */
    /** FIX-4: a mate was removed on Assign; [undoRemoveMate] puts them back with their items. */
    data class MateRemoved(val mate: DraftMate, val index: Int, val assignments: Map<String, Int>) : NewReceiptEvent

    /** UI-3: an item was swiped away on Review; [restoreItem] puts it back. */
    data class ItemRemoved(val item: DraftItem, val index: Int) : NewReceiptEvent

    data class FriendSaved(val name: String, val mateKey: String, val contactId: Long, val created: Boolean) : NewReceiptEvent
}

data class NewReceiptUiState(
    val draft: ReceiptDraft = ReceiptDraft(),
    val split: SplitResult = SplitCalculator.calculate(ReceiptDraft()),
    val warnings: List<String> = emptyList(),
    /** Neutral notes from the scan, e.g. a suggested tip that wasn't added (FIX-7). */
    val notes: List<String> = emptyList(),
    val scan: ScanState = ScanState.Idle,
    val settings: UserSettingsEntity = UserSettingsEntity.DEFAULTS,
    val contacts: List<ContactEntity> = emptyList(),
    val saving: Boolean = false,
    val aiConfigured: Boolean = true,
    /** From the signed-in account; empty when no Revtag is set (it's optional). */
    val revtag: String = "",
    val firstName: String = "",
    val revtagHintDismissed: Boolean = true,
    /** FEAT-1: editing a saved check rather than making a new one. */
    val editing: Boolean = false,
    /** FEAT-1: the saved check was changed in this flow. */
    val editChanged: Boolean = false,
) {
    val itemsValid: Boolean
        get() = draft.items.isNotEmpty() && draft.items.all { it.name.isNotBlank() && it.totalPriceMinor >= 0 }
    val hasOtherMates: Boolean get() = draft.mates.any { !it.isPayer }
    val dateValid: Boolean get() = Dates.isReceiptDateValid(draft.receiptDate)
    val canSave: Boolean get() = dateValid && itemsValid && hasOtherMates && split.isComplete && !saving
    val revtagSet: Boolean get() = RevolutLinkBuilder.isValidRevtag(revtag)
    val showRevtagHint: Boolean get() = !revtagSet && !revtagHintDismissed

    /** FIX-3: something the person typed or scanned would be lost by leaving. */
    val hasUnsavedWork: Boolean
        get() = if (editing) editChanged else draft.items.any { it.name.isNotBlank() || it.totalPriceMinor > 0 } || draft.mates.any { !it.isPayer }

    /** Saved friends who are not in this split yet. */
    val suggestions: List<ContactEntity>
        get() = contacts.filter { c ->
            draft.mates.none { it.contactId == c.id || it.displayName.equals(c.name, ignoreCase = true) }
        }
}

/**
 * Holds the in-memory draft for the whole Scan → Review → Assign → Summary flow
 * (scoped to the nested nav graph). Nothing is written to Room until [save].
 */
@HiltViewModel
class NewReceiptViewModel @Inject constructor(
    private val parser: GeminiReceiptParser,
    private val images: ImageProcessor,
    private val settingsRepository: SettingsRepository,
    private val contactRepository: ContactRepository,
    private val receiptRepository: ReceiptRepository,
    authRepository: AuthRepository,
    private val appPreferences: AppPreferences,
    geminiConfig: GeminiConfig,
    /** L10N-1: every message this ViewModel emits is read from resources. */
    private val strings: StringResolver,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    /** FEAT-1: set when the flow was opened with Edit on a saved check (EditReceiptGraph). */
    private val editingId: Long? = savedStateHandle.get<Long>(EDIT_RECEIPT_ID)


    private val draft = MutableStateFlow(ReceiptDraft())
    private val warnings = MutableStateFlow<List<String>>(emptyList())
    private val notes = MutableStateFlow<List<String>>(emptyList())
    private val scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    private val saving = MutableStateFlow(false)
    private val aiConfigured = geminiConfig.isConfigured

    /** Photo of the current draft; deleted if the flow is abandoned. */
    private var imagePath: String? = null
    private var saved = false

    /** FEAT-1: the check as loaded, to tell whether anything was changed. */
    @Volatile private var originalDraft: ReceiptDraft? = null

    /** A saved check's photo belongs to that check: editing never deletes it. */
    private val ownsImage: Boolean get() = editingId == null

    init {
        editingId?.let { id ->
            viewModelScope.launch {
                val saved = receiptRepository.observeReceipt(id).first() ?: return@launch
                val loaded = withTip(saved.toDraft())
                originalDraft = loaded
                draft.value = loaded
            }
        }
    }

    // FIX-9: events are state addressed to one screen, not one Channel shared by four screens,
    // so a screen that is animating out can't swallow a snackbar meant for the next one.
    private val pending = MutableStateFlow<List<PendingEvent>>(emptyList())
    private val nextEventId = AtomicLong()

    /** Oldest unhandled event for [screen]. Call [consume] with its id once handled. */
    fun events(screen: FlowScreen): Flow<PendingEvent> =
        pending.map { list -> list.firstOrNull { it.screen == screen } }.filterNotNull().distinctUntilChangedBy { it.id }

    fun consume(id: Long) = pending.update { list -> list.filterNot { it.id == id } }

    private fun post(screen: FlowScreen, event: NewReceiptEvent) =
        pending.update { it + PendingEvent(nextEventId.getAndIncrement(), screen, event) }

    /** The running Gemini request, so it can be cancelled (FIX-1). */
    private var scanJob: Job? = null

    private data class Local(
        val draft: ReceiptDraft,
        val warnings: List<String>,
        val notes: List<String>,
        val scan: ScanState,
        val saving: Boolean,
    )

    val uiState: StateFlow<NewReceiptUiState> = combine(
        combine(draft, warnings, notes, scanState, saving, ::Local),
        settingsRepository.settings,
        contactRepository.recent,
        authRepository.currentUser,
        appPreferences.revtagHintDismissed,
    ) { local, settings, contacts, user, hintDismissed ->
        NewReceiptUiState(
            draft = local.draft,
            split = SplitCalculator.calculate(local.draft),
            warnings = local.warnings,
            notes = local.notes,
            scan = local.scan,
            settings = settings,
            contacts = contacts,
            saving = local.saving,
            aiConfigured = aiConfigured,
            revtag = user?.revtag.orEmpty(),
            firstName = user?.firstName.orEmpty(),
            revtagHintDismissed = hintDismissed,
            editing = editingId != null,
            editChanged = editingId != null && originalDraft != null && local.draft != originalDraft,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NewReceiptUiState(aiConfigured = aiConfigured))

    // ---- Scan ------------------------------------------------------------------

    fun newCaptureFile(): File = images.newCaptureFile()

    fun scanCapture(file: File) = scan(Uri.fromFile(file), deleteAfter = file)

    fun scan(uri: Uri, deleteAfter: File? = null) {
        if (scanState.value == ScanState.Processing) return
        scanState.value = ScanState.Processing
        scanJob = viewModelScope.launch {
            val image = try {
                images.process(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanState.value = ScanState.Failed(ScanError.IMAGE_ERROR, e.message)
                return@launch
            } finally {
                deleteAfter?.delete()
            }
            replaceImage(image.file.path)
            parse(image.bytes, image.file.path)
        }
    }

    /** FIX-2: send the same photo again, without picking it again. */
    fun retryScan() {
        val path = imagePath ?: return dismissScanError()
        if (scanState.value == ScanState.Processing) return
        scanState.value = ScanState.Processing
        scanJob = viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { File(path).readBytes() }.getOrNull() }
            if (bytes == null) {
                scanState.value = ScanState.Failed(ScanError.IMAGE_ERROR, "The photo is no longer available.")
                return@launch
            }
            parse(bytes, path)
        }
    }

    /** FIX-1: stop reading the bill, delete its photo and go back to the camera. */
    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        images.delete(imagePath)
        imagePath = null
        scanState.value = ScanState.Idle
    }

    private suspend fun parse(bytes: ByteArray, path: String) {
        val settings = settingsRepository.get()
        when (val result = parser.parse(bytes, settings.currency, path)) {
            is ScanResult.Success -> {
                startDraft(result.draft, settings)
                warnings.value = result.warnings.map(strings::resolve)
                notes.value = result.notes.map(strings::resolve)
                scanState.value = ScanState.Idle
                post(FlowScreen.Scan, NewReceiptEvent.OpenReview)
            }
            is ScanResult.Failure -> scanState.value = ScanState.Failed(result.error, result.detail)
        }
    }

    fun onCaptureFailed(message: String?) {
        scanState.value = ScanState.Failed(ScanError.IMAGE_ERROR, message)
    }

    fun dismissScanError() {
        scanState.value = ScanState.Idle
    }

    /** Start with one empty item (keeps the photo if a scan just failed). */
    fun startManual() {
        viewModelScope.launch {
            val settings = settingsRepository.get()
            startDraft(
                ReceiptDraft(currency = settings.currency, items = listOf(DraftItem(name = "", unitPriceMinor = 0))),
                settings,
            )
            warnings.value = emptyList()
            notes.value = emptyList()
            scanState.value = ScanState.Idle
            post(FlowScreen.Scan, NewReceiptEvent.OpenReview)
        }
    }

    private fun startDraft(base: ReceiptDraft, settings: UserSettingsEntity) {
        val payer = DraftMate(key = PAYER_KEY, displayName = strings.get(R.string.newcheck_payer_you), isPayer = true)
        // A tip printed on the receipt wins; otherwise use the default percentage.
        val tipPercent = if (base.tipMinor > 0) null else settings.defaultTipPercent
        draft.value = withTip(base.copy(mates = listOf(payer), tipPercent = tipPercent, imagePath = imagePath))
    }

    private fun replaceImage(path: String) {
        if (imagePath != path) images.delete(imagePath)
        imagePath = path
    }

    // ---- Review ----------------------------------------------------------------

    fun setMerchant(name: String) = edit { it.copy(merchantName = name) }

    fun setDate(millis: Long) {
        if (!Dates.isReceiptDateValid(millis)) {
            message(FlowScreen.Review, strings.get(R.string.review_error_future_date))
            return
        }
        edit { it.copy(receiptDate = millis) }
    }

    fun setCurrency(code: String) = edit { it.copy(currency = code) }

    fun updateItem(key: String, name: String? = null, quantityMilli: Int? = null, unitPriceMinor: Long? = null) = edit { d ->
        d.copy(
            items = d.items.map { item ->
                if (item.key != key) return@map item
                val qty = (quantityMilli ?: item.quantityMilli).coerceIn(1, Quantity.MAX)
                val unit = unitPriceMinor ?: item.unitPriceMinor
                val priceChanged = quantityMilli != null || unitPriceMinor != null
                item.copy(
                    name = name ?: item.name,
                    quantityMilli = qty,
                    unitPriceMinor = unit,
                    totalPriceMinor = if (priceChanged) Quantity.lineTotal(unit, qty) else item.totalPriceMinor,
                )
            },
        )
    }

    /** @return the new item's key, so Review can open it for editing. */
    fun addItem(): String {
        val item = DraftItem(name = "", unitPriceMinor = 0)
        edit { it.copy(items = it.items + item) }
        return item.key
    }

    fun removeItem(key: String) {
        val d = draft.value
        val index = d.items.indexOfFirst { it.key == key }.takeIf { it >= 0 } ?: return
        val item = d.items[index]
        edit { it.copy(items = it.items.filterNot { i -> i.key == key }) }
        // An untouched empty row needs no Undo.
        if (item.name.isNotBlank() || item.totalPriceMinor != 0L) post(FlowScreen.Review, NewReceiptEvent.ItemRemoved(item, index))
    }

    fun restoreItem(event: NewReceiptEvent.ItemRemoved) = edit { d ->
        if (d.items.any { it.key == event.item.key }) return@edit d
        // Drop assignments to mates removed in the meantime.
        val mates = d.mates.map { it.key }.toSet()
        val item = event.item.copy(assignments = event.item.assignments.filterKeys { it in mates })
        d.copy(items = d.items.toMutableList().apply { add(event.index.coerceIn(0, size), item) })
    }

    // ---- Assign ----------------------------------------------------------------

    /** @return false if the name is blank or already used. [saveToFriends]: FRND-2 checkbox. */
    fun addMate(name: String, contactId: Long? = null, saveToFriends: Boolean = false): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        if (draft.value.mates.any { it.displayName.equals(clean, ignoreCase = true) }) {
            message(FlowScreen.Assign, strings.get(R.string.newcheck_mate_already_added, clean))
            return false
        }
        val mate = DraftMate(displayName = clean, contactId = contactId)
        edit { it.copy(mates = it.mates + mate) }
        if (saveToFriends && contactId == null) saveAsFriend(mate.key)
        return true
    }

    /** FRND-2: save a mate as a friend on purpose (links to an existing friend with that name). */
    fun saveAsFriend(mateKey: String) {
        val mate = draft.value.mates.firstOrNull { it.key == mateKey && !it.isPayer && it.contactId == null } ?: return
        viewModelScope.launch {
            val existing = contactRepository.find(mate.displayName)
            val contact = existing ?: contactRepository.findOrCreate(mate.displayName)
            setMateContact(mateKey, contact.id)
            post(FlowScreen.Assign, NewReceiptEvent.FriendSaved(mate.displayName, mateKey, contact.id, created = existing == null))
        }
    }

    fun undoSaveFriend(event: NewReceiptEvent.FriendSaved) {
        viewModelScope.launch {
            if (event.created) contactRepository.deleteById(event.contactId)
            setMateContact(event.mateKey, null)
        }
    }

    private fun setMateContact(mateKey: String, contactId: Long?) = edit { d ->
        d.copy(mates = d.mates.map { if (it.key == mateKey) it.copy(contactId = contactId) else it })
    }

    /** FIX-3 / FIX-10: throw the draft away and delete its photo. The screen then leaves the flow. */
    fun discard() {
        if (ownsImage) images.delete(imagePath)
        imagePath = null
        scanJob?.cancel()
        draft.value = ReceiptDraft()
        warnings.value = emptyList()
        notes.value = emptyList()
        scanState.value = ScanState.Idle
    }

    fun removeMate(key: String) {
        val d = draft.value
        if (d.mates.firstOrNull { it.key == key }?.isPayer != false) return
        val index = d.mates.indexOfFirst { it.key == key }.takeIf { it >= 0 } ?: return
        val mate = d.mates[index]
        val assignments = d.items.mapNotNull { item -> item.assignments[key]?.let { item.key to it } }.toMap()
        edit { current ->
            current.copy(
                mates = current.mates.filterNot { it.key == key },
                items = current.items.map { it.copy(assignments = it.assignments - key) },
            )
        }
        post(FlowScreen.Assign, NewReceiptEvent.MateRemoved(mate, index, assignments))
    }

    /** FIX-4: put a removed mate back, with their share of the items that are still there. */
    fun undoRemoveMate(event: NewReceiptEvent.MateRemoved) = edit { d ->
        if (d.mates.any { it.key == event.mate.key || it.displayName.equals(event.mate.displayName, ignoreCase = true) }) {
            return@edit d
        }
        d.copy(
            mates = d.mates.toMutableList().apply { add(event.index.coerceIn(0, size), event.mate) },
            items = d.items.map { item ->
                event.assignments[item.key]?.let { item.copy(assignments = item.assignments + (event.mate.key to it)) } ?: item
            },
        )
    }

    fun toggleAssignment(itemKey: String, mateKey: String) = editItem(itemKey) { item ->
        val updated = if (mateKey in item.assignments) item.assignments - mateKey else item.assignments + (mateKey to 1)
        item.copy(assignments = updated)
    }

    /** Assigns the item to everyone, or clears it if everyone already has it. */
    fun toggleEveryone(itemKey: String) {
        val everyone = draft.value.mates.map { it.key }.toSet()
        editItem(itemKey) { item ->
            if (item.assignments.keys == everyone) item.copy(assignments = emptyMap())
            else item.copy(assignments = everyone.associateWith { 1 })
        }
    }

    fun setShareWeight(itemKey: String, mateKey: String, weight: Int) = editItem(itemKey) { item ->
        if (mateKey !in item.assignments) item
        else item.copy(assignments = item.assignments + (mateKey to weight.coerceIn(1, 20)))
    }

    // ---- Summary ---------------------------------------------------------------

    fun setTipPercent(percent: Double) = edit { it.copy(tipPercent = percent.coerceIn(0.0, 100.0)) }

    fun setTipFixed(minor: Long) = edit { it.copy(tipPercent = null, tipMinor = minor.coerceAtLeast(0)) }

    /** Ready-to-send message for one mate, or null (payer, nothing owed, or no revtag). */
    fun paymentMessage(mateKey: String): String? {
        val state = uiState.value
        val mate = state.draft.mates.firstOrNull { it.key == mateKey } ?: return null
        val share = state.split.shareFor(mateKey) ?: return null
        val request = PaymentMessageBuilder.requestFor(state.draft, mate, share, state.revtag) ?: return null
        return PaymentMessageBuilder.build(strings.messageTemplate(state.settings), request, strings.paymentMessageStrings())
    }

    /** One message listing everyone, for a group chat. */
    fun groupMessage(): String? {
        val state = uiState.value
        val requests = state.draft.mates.mapNotNull { mate ->
            state.split.shareFor(mate.key)?.let { share ->
                PaymentMessageBuilder.requestFor(state.draft, mate, share, state.revtag)
            }
        }
        if (requests.isEmpty()) return null
        return PaymentMessageBuilder.buildGroupMessage(
            state.draft.merchantName.ifBlank { strings.get(R.string.newcheck_group_default_merchant) },
            requests,
            strings.paymentMessageStrings(),
            state.firstName,
        )
    }

    fun dismissRevtagHint() {
        viewModelScope.launch { appPreferences.dismissRevtagHint() }
    }

    fun save() {
        val state = uiState.value
        if (!state.canSave) return
        saving.value = true
        // An unnamed check is saved under a name in the app's language.
        val toSave = if (state.draft.merchantName.isNotBlank()) state.draft
        else state.draft.copy(merchantName = strings.get(R.string.newcheck_unknown_merchant))
        viewModelScope.launch {
            try {
                val editing = editingId
                if (editing == null) {
                    val id = receiptRepository.saveReceipt(toSave, state.split.shares)
                    saved = true
                    post(FlowScreen.Summary, NewReceiptEvent.Saved(id))
                } else {
                    val result = receiptRepository.updateReceipt(editing, toSave, state.split.shares)
                    saved = true
                    val notice = EditNotice.markedUnpaid(result.markedUnpaid)?.let(strings::resolve)
                    post(FlowScreen.Summary, NewReceiptEvent.Saved(editing, notice))
                }
            } catch (e: IllegalArgumentException) {
                // The repository's messages are for developers; the user gets one clear sentence.
                message(FlowScreen.Summary, strings.get(R.string.newcheck_save_failed))
            } finally {
                saving.value = false
            }
        }
    }

    override fun onCleared() {
        // Flow abandoned before saving: don't leave the photo behind.
        if (!saved && ownsImage) images.delete(imagePath)
    }

    // ---- helpers -----------------------------------------------------------------

    /** Every change goes through here so a percentage tip follows the subtotal. */
    private fun edit(transform: (ReceiptDraft) -> ReceiptDraft) = draft.update { withTip(transform(it)) }

    private fun editItem(key: String, transform: (DraftItem) -> DraftItem) = edit { d ->
        d.copy(items = d.items.map { if (it.key == key) transform(it) else it })
    }

    private fun withTip(d: ReceiptDraft): ReceiptDraft =
        d.tipPercent?.let { d.copy(tipMinor = SplitCalculator.tipFromPercent(d.subtotalMinor, it)) } ?: d

    private fun message(screen: FlowScreen, text: String) = post(screen, NewReceiptEvent.Message(text))

    companion object {
        const val PAYER_KEY = "payer"

        /** Argument name of EditReceiptGraph (FEAT-1). */
        const val EDIT_RECEIPT_ID = "receiptId"
    }
}
