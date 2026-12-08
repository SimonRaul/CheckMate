package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.checkmate.data.db.entity.ContactEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    /** Most recently used first (quick-add chips). */
    @Query("SELECT * FROM contacts ORDER BY last_used_at DESC, name")
    fun observeRecent(): Flow<List<ContactEntity>>

    /** Case-insensitive thanks to the NOCASE collation on `name`. */
    @Query("SELECT * FROM contacts WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): ContactEntity?

    /** Returns -1 if a contact with the same name already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(contact: ContactEntity): Long

    @Query("UPDATE contacts SET last_used_at = :timestamp WHERE id = :id")
    suspend fun touch(id: Long, timestamp: Long)

    @Update
    suspend fun update(contact: ContactEntity)

    @Delete
    suspend fun delete(contact: ContactEntity)
}
