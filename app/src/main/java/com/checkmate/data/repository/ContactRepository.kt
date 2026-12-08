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
        private val PALETTE = listOf(
            "#0F766E", "#B45309", "#7C3AED", "#DB2777", "#2563EB", "#059669", "#DC2626", "#4B5563",
        )

        /** Stable avatar colour derived from the name. */
        fun colorFor(name: String): String = PALETTE[name.lowercase().hashCode().absoluteValue % PALETTE.size]
    }
}
