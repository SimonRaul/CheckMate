package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.checkmate.data.db.entity.UserSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM user_settings WHERE user_id = :userId")
    fun observe(userId: Long): Flow<UserSettingsEntity?>

    @Query("SELECT * FROM user_settings WHERE user_id = :userId")
    suspend fun get(userId: Long): UserSettingsEntity?

    @Insert
    suspend fun insert(settings: UserSettingsEntity): Long

    @Upsert
    suspend fun upsert(settings: UserSettingsEntity)
}
