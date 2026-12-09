package com.checkmate.data.repository

import androidx.room.withTransaction
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.db.dao.ItemDao
import com.checkmate.data.db.dao.MateDao
import com.checkmate.data.db.dao.ReceiptDao
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.data.db.relation.ReceiptWithDetails
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.util.Clock
import com.checkmate.data.session.Session
import com.checkmate.data.session.requireUserId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReceiptRepository @Inject constructor(
    private val db: CheckMateDatabase,
    private val receiptDao: ReceiptDao,
    private val itemDao: ItemDao,
    private val mateDao: MateDao,
    private val contacts: ContactRepository,
    private val session: Session,
    private val clock: Clock,
) {
    /** The signed-in user's checks, newest first. Empty when signed out. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeHistory(query: String = ""): Flow<List<ReceiptSummary>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else receiptDao.observeSummaries(id, query.trim())
    }

    /** Items come back in receipt order; the payer is listed first. Null if not this user's check. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeReceipt(id: Long): Flow<ReceiptWithDetails?> = session.userId.flatMapLatest { userId ->
        if (userId == null) flowOf(null) else receiptDao.observeById(userId, id).map { it?.sorted() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    /** [excluding]: checks waiting to be deleted (FIX-4), so the banner drops them at once. */
    fun observeOutstanding(excluding: Set<Long> = emptySet()): Flow<List<CurrencyTotal>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else receiptDao.observeOutstandingByCurrency(id, excluding)
    }

    /**
     * Saves a finished draft and its computed [shares] in ONE transaction:
     * receipt → items → mates (+ contacts) → item_assignments.
     * Either everything is written or nothing is.
     *
     * @return the new receipt id
     * @throws IllegalArgumentException if the draft is inconsistent
     */
    suspend fun saveReceipt(draft: ReceiptDraft, shares: List<MateShare>): Long {
        validate(draft, shares)
        val sharesByMate = shares.associateBy { it.mateKey }
        val now = clock.now()
        val userId = session.requireUserId()

        return db.withTransaction {
            val receiptId = receiptDao.insert(
                ReceiptEntity(
                    userId = userId,
                    merchantName = draft.merchantName.trim(), // the caller names an unnamed check (L10N-1)
                    receiptDate = draft.receiptDate,
                    createdAt = now,
                    currency = draft.currency.trim().uppercase(),
                    subtotalMinor = draft.subtotalMinor,
                    tipMinor = draft.tipMinor,
                    tipPercent = draft.tipPercent,
                    totalMinor = draft.totalMinor,
                    imagePath = draft.imagePath,
                    ocrRawJson = draft.ocrRawJson,
                    note = draft.note?.trim()?.ifEmpty { null },
                ),
            )

            insertContents(receiptId, draft, sharesByMate, now, previousMates = emptyMap())
            receiptId
        }
    }

    /** Outcome of [updateReceipt]: mates who had paid but whose share changed, so are unpaid again. */
    data class UpdateResult(val markedUnpaid: List<String>)

    /**
     * FEAT-1: replaces a saved check's items, mates and assignments in ONE transaction, keeping
     * its id, photo and creation date. A mate who had paid keeps that status if their amount is
     * the same; if it changed they are marked unpaid and named in the result.
     */
    suspend fun updateReceipt(id: Long, draft: ReceiptDraft, shares: List<MateShare>): UpdateResult {
        validate(draft, shares)
        val sharesByMate = shares.associateBy { it.mateKey }
        val now = clock.now()
        val userId = session.requireUserId()

        return db.withTransaction {
            val existing = requireNotNull(receiptDao.getById(userId, id)) { "Check not found" }
            receiptDao.update(
                existing.receipt.copy(
                    merchantName = draft.merchantName.trim(), // the caller names an unnamed check (L10N-1)
                    receiptDate = draft.receiptDate,
                    currency = draft.currency.trim().uppercase(),
                    subtotalMinor = draft.subtotalMinor,
                    tipMinor = draft.tipMinor,
                    tipPercent = draft.tipPercent,
                    totalMinor = draft.totalMinor,
                    note = draft.note?.trim()?.ifEmpty { null },
                ),
            )
            // Saved mates come back from toDraft() keyed by their id.
            val previous = existing.mates.associateBy { it.id.toString() }
            itemDao.deleteForReceipt(id)
            mateDao.deleteForReceipt(id)
            UpdateResult(insertContents(id, draft, sharesByMate, now, previous))
        }
    }

    /** Items → mates (+ contacts) → assignments. @return names of mates whose paid status was reset. */
    private suspend fun insertContents(
        receiptId: Long,
        draft: ReceiptDraft,
        sharesByMate: Map<String, MateShare>,
        now: Long,
        previousMates: Map<String, MateEntity>,
    ): List<String> {
        val itemIds = itemDao.insertAll(
            draft.items.mapIndexed { index, item ->
                ItemEntity(
                    receiptId = receiptId,
                    name = item.name.trim(),
                    quantityMilli = item.quantityMilli,
                    unitPriceMinor = item.unitPriceMinor,
                    totalPriceMinor = item.totalPriceMinor,
                    position = index,
                )
            },
        )
        val itemIdByKey = draft.items.map { it.key }.zip(itemIds).toMap()

        val markedUnpaid = mutableListOf<String>()
        val mateEntities = draft.mates.map { mate ->
            val share = sharesByMate.getValue(mate.key)
            // FRND-1: never create friends here. Only mates picked from saved friends
            // (or saved on purpose with "Save as friend") are linked to a contact.
            val contactId = if (mate.isPayer) null else mate.contactId?.also { contacts.markUsed(it) }
            val owed = if (mate.isPayer) 0 else share.totalMinor
            val before = previousMates[mate.key]
            val keepsPaid = before != null && before.isPaid && before.amountOwedMinor == owed
            if (!mate.isPayer && before != null && before.isPaid && !keepsPaid) markedUnpaid += mate.displayName.trim()
            MateEntity(
                receiptId = receiptId,
                contactId = contactId,
                displayName = mate.displayName.trim(),
                isPayer = mate.isPayer,
                subtotalMinor = share.subtotalMinor,
                tipShareMinor = share.tipShareMinor,
                amountOwedMinor = owed,
                // The payer has nothing to pay back.
                isPaid = mate.isPayer || keepsPaid,
                paidAt = when {
                    mate.isPayer -> before?.paidAt ?: now
                    keepsPaid -> before?.paidAt
                    else -> null
                },
            )
        }
        val mateIds = mateDao.insertAll(mateEntities)
        val mateIdByKey = draft.mates.map { it.key }.zip(mateIds).toMap()

        itemDao.insertAssignments(
            draft.items.flatMap { item ->
                item.assignments.map { (mateKey, weight) ->
                    ItemAssignmentEntity(
                        itemId = itemIdByKey.getValue(item.key),
                        mateId = mateIdByKey.getValue(mateKey),
                        shareWeight = weight,
                    )
                }
            },
        )
        return markedUnpaid
    }

    /** Links (or unlinks, with null) a mate on a saved check to a friend (FRND-2). */
    suspend fun linkMateToFriend(mateId: Long, contactId: Long?) = mateDao.setContact(mateId, contactId)

    suspend fun setMatePaid(mateId: Long, paid: Boolean) =
        mateDao.setPaid(mateId, paid, if (paid) clock.now() else null)

    /** Deletes the receipt (cascading to items/mates/assignments) and its photo. */
    suspend fun deleteReceipt(id: Long): Boolean {
        val userId = session.requireUserId()
        val imagePath = receiptDao.getImagePath(userId, id)
        val deleted = receiptDao.deleteById(userId, id) > 0
        if (deleted) imagePath?.let { File(it).delete() }
        return deleted
    }

    companion object {
        fun validate(draft: ReceiptDraft, shares: List<MateShare>) {
            require(draft.items.isNotEmpty()) { "Receipt has no items" }
            require(draft.mates.isNotEmpty()) { "Receipt has no mates" }
            require(draft.mates.count { it.isPayer } <= 1) { "Only one payer is allowed" }
            require(draft.mates.all { it.displayName.isNotBlank() }) { "Mate names must not be blank" }
            val names = draft.mates.map { it.displayName.trim().lowercase() }
            require(names.toSet().size == names.size) { "Mate names must be unique" }
            require(draft.tipMinor >= 0) { "Tip must not be negative" }

            val mateKeys = draft.mates.map { it.key }.toSet()
            draft.items.forEach { item ->
                require(item.name.isNotBlank()) { "Item name must not be blank" }
                require(item.totalPriceMinor >= 0) { "Item '${item.name}' has a negative price" }
                require(item.assignments.isNotEmpty()) { "Item '${item.name}' is not assigned" }
                require(item.assignments.keys.all { it in mateKeys }) { "Item '${item.name}' is assigned to an unknown mate" }
                require(item.assignments.values.all { it > 0 }) { "Share weights must be positive" }
            }

            require(shares.map { it.mateKey }.toSet() == mateKeys) { "Every mate needs exactly one share" }
            require(shares.sumOf { it.totalMinor } == draft.totalMinor) {
                "Shares (${shares.sumOf { it.totalMinor }}) do not add up to the bill total (${draft.totalMinor})"
            }
        }

        private fun ReceiptWithDetails.sorted() = copy(
            items = items.sortedBy { it.item.position },
            mates = mates.sortedWith(compareByDescending<MateEntity> { it.isPayer }.thenBy { it.id }),
        )
    }
}
