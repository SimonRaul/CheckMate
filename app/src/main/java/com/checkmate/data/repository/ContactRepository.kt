package com.checkmate.data.repository

import com.checkmate.data.db.dao.ContactDao
import com.checkmate.data.db.dao.FriendBalance
import com.checkmate.data.db.dao.FriendCheck
import com.checkmate.data.db.dao.FriendSummary
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.session.Session
import com.checkmate.data.session.requireUserId
import com.checkmate.util.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue

/** The signed-in user's saved friends. */
@Singleton
class ContactRepository @Inject constructor(
    private val dao: ContactDao,
    private val session: Session,
    private val clock: Clock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val recent: Flow<List<ContactEntity>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.observeRecent(id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val withCounts: Flow<List<FriendSummary>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.observeWithCounts(id)
    }

    /** FRND-4: what each friend still owes, per currency. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val balances: Flow<List<FriendBalance>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.observeBalances(id)
    }

    /** FRND-4: the checks [contactId] is on, newest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun checksFor(contactId: Long): Flow<List<FriendCheck>> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.observeChecks(id, contactId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(contactId: Long): Flow<ContactEntity?> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(null) else dao.observeById(id, contactId)
    }

    suspend fun find(name: String): ContactEntity? = dao.findByName(session.requireUserId(), name.trim())

    /** Returns the friend with this name (case-insensitive), creating it if needed. */
    suspend fun findOrCreate(name: String, phone: String? = null): ContactEntity {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Contact name must not be blank" }
        val userId = session.requireUserId()
        dao.findByName(userId, clean)?.let { return it }
        val contact = ContactEntity(
            userId = userId,
            name = clean,
            phone = phone?.trim()?.ifEmpty { null },
            colorHex = colorFor(clean),
            lastUsedAt = clock.now(),
        )
        val id = dao.insert(contact)
        return if (id == -1L) checkNotNull(dao.findByName(userId, clean)) else contact.copy(id = id)
    }

    suspend fun markUsed(id: Long) = dao.touch(id, clock.now())

    suspend fun update(contact: ContactEntity) = dao.update(contact.copy(name = contact.name.trim()))

    /** Undo for "Save as friend". */
    suspend fun deleteById(id: Long) = dao.deleteById(session.requireUserId(), id)

    /** Past checks keep the mate's name; their contact_id becomes NULL. */
    suspend fun delete(contact: ContactEntity) = dao.delete(contact)

    companion object {
        // Muted to sit with the "guest check" palette; white initials are >= 6.1:1 on each.
        private val PALETTE = listOf(
            "#1D6B48", "#8F5300", "#34558A", "#7D3C62", "#5A4A8A", "#2C6A70", "#74492A", "#4A5A51",
        )

        /** Stable avatar colour derived from the name. */
        fun colorFor(name: String): String = PALETTE[name.lowercase().hashCode().absoluteValue % PALETTE.size]
    }
}
