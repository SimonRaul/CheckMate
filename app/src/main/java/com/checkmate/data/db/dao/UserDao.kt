package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.checkmate.data.db.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)

    @Query("SELECT * FROM users WHERE id = :id")
    fun observeById(id: Long): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun getById(id: Long): UserEntity?

    /** Username OR email; both columns are NOCASE, so the match is case-insensitive. */
    @Query("SELECT * FROM users WHERE username = :identifier OR email = :identifier LIMIT 1")
    suspend fun findByLogin(identifier: String): UserEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM users WHERE username = :username AND id != :exceptId)")
    suspend fun usernameTaken(username: String, exceptId: Long = 0): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM users WHERE email = :email AND id != :exceptId)")
    suspend fun emailTaken(email: String, exceptId: Long = 0): Boolean

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int

    /** Cascades to the user's checks, friends and settings. */
    @Query("DELETE FROM users WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT image_path FROM receipts WHERE user_id = :userId AND image_path IS NOT NULL")
    suspend fun imagePaths(userId: Long): List<String>

    // ---- Data created before accounts existed is claimed by the first account (AUTH-1) ----

    @Query("UPDATE receipts SET user_id = :userId WHERE user_id IS NULL")
    suspend fun claimReceipts(userId: Long): Int

    @Query("UPDATE contacts SET user_id = :userId WHERE user_id IS NULL")
    suspend fun claimContacts(userId: Long): Int

    @Query("UPDATE user_settings SET user_id = :userId WHERE user_id IS NULL")
    suspend fun claimSettings(userId: Long): Int
}
