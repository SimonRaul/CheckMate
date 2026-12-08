package com.checkmate.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.checkmate.data.db.entity.ContactEntity
import kotlinx.coroutines.flow.Flow

data class FriendSummary(
    @Embedded val contact: ContactEntity,
    @ColumnInfo(name = "check_count") val checkCount: Int,
)

/** FRND-4: what one friend still owes, per currency. */
data class FriendBalance(
    @ColumnInfo(name = "contact_id") val contactId: Long,
    val currency: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
)

/** FRND-4: one check a friend is on, with their share. */
data class FriendCheck(
    @ColumnInfo(name = "receipt_id") val receiptId: Long,
    @ColumnInfo(name = "merchant_name") val merchantName: String,
    @ColumnInfo(name = "receipt_date") val receiptDate: Long,
    val currency: String,
    @ColumnInfo(name = "amount_owed_minor") val amountOwedMinor: Long,
    @ColumnInfo(name = "is_paid") val isPaid: Boolean,
    @ColumnInfo(name = "paid_at") val paidAt: Long?,
)

/** Saved friends, always scoped to one user. */
@Dao
interface ContactDao {
    /** Most recently used first (quick-add chips). */
    @Query("SELECT * FROM contacts WHERE user_id = :userId ORDER BY last_used_at DESC, name")
    fun observeRecent(userId: Long): Flow<List<ContactEntity>>

    /** Friends with how many of this user's checks each one is on (Friends screen). */
    @Query(
        """
        SELECT c.*, COUNT(m.id) AS check_count
        FROM contacts c LEFT JOIN mates m ON m.contact_id = c.id
        WHERE c.user_id = :userId
        GROUP BY c.id
        ORDER BY c.name COLLATE NOCASE
        """
    )
    fun observeWithCounts(userId: Long): Flow<List<FriendSummary>>

    @Query(
        """
        SELECT m.contact_id AS contact_id, r.currency AS currency, SUM(m.amount_owed_minor) AS amount_minor
        FROM mates m JOIN receipts r ON r.id = m.receipt_id
        WHERE r.user_id = :userId AND m.contact_id IS NOT NULL AND m.is_payer = 0 AND m.is_paid = 0
        GROUP BY m.contact_id, r.currency
        HAVING amount_minor > 0
        ORDER BY amount_minor DESC
        """
    )
    fun observeBalances(userId: Long): Flow<List<FriendBalance>>

    @Query(
        """
        SELECT r.id AS receipt_id, r.merchant_name, r.receipt_date, r.currency,
               m.amount_owed_minor, m.is_paid, m.paid_at
        FROM mates m JOIN receipts r ON r.id = m.receipt_id
        WHERE r.user_id = :userId AND m.contact_id = :contactId
        ORDER BY r.receipt_date DESC, r.id DESC
        """
    )
    fun observeChecks(userId: Long, contactId: Long): Flow<List<FriendCheck>>

    @Query("SELECT * FROM contacts WHERE user_id = :userId AND id = :id")
    fun observeById(userId: Long, id: Long): Flow<ContactEntity?>

    /** Case-insensitive thanks to the NOCASE collation on `name`. */
    @Query("SELECT * FROM contacts WHERE user_id = :userId AND name = :name LIMIT 1")
    suspend fun findByName(userId: Long, name: String): ContactEntity?

    /** Returns -1 if this user already has a friend with that name. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(contact: ContactEntity): Long

    @Query("UPDATE contacts SET last_used_at = :timestamp WHERE id = :id")
    suspend fun touch(id: Long, timestamp: Long)

    @Update
    suspend fun update(contact: ContactEntity)

    @Query("DELETE FROM contacts WHERE id = :id AND user_id = :userId")
    suspend fun deleteById(userId: Long, id: Long)

    @Delete
    suspend fun delete(contact: ContactEntity)
}
