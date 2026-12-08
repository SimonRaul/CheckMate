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
