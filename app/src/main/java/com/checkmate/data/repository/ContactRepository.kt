package com.checkmate.data.repository

import com.checkmate.data.db.dao.ContactDao
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.util.Clock
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue

/** Saved friends, re-used across receipts. */
@Singleton
class ContactRepository @Inject constructor(
    private val dao: ContactDao,
    private val clock: Clock,
) {
    val recent: Flow<List<ContactEntity>> = dao.observeRecent()

    /** Returns the contact with this name (case-insensitive), creating it if needed. */
    suspend fun findOrCreate(name: String): ContactEntity {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Contact name must not be blank" }
        dao.findByName(clean)?.let { return it }
        val contact = ContactEntity(name = clean, colorHex = colorFor(clean), lastUsedAt = clock.now())
        val id = dao.insert(contact)
        return if (id == -1L) checkNotNull(dao.findByName(clean)) else contact.copy(id = id)
    }

    suspend fun markUsed(id: Long) = dao.touch(id, clock.now())

    suspend fun update(contact: ContactEntity) = dao.update(contact.copy(name = contact.name.trim()))

    /** Past receipts keep the mate's name; their contact_id becomes NULL. */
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
