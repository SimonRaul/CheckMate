package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.checkmate.data.db.entity.UserSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM user_settings WHERE id = ${UserSettingsEntity.SINGLETON_ID}")
    fun observe(): Flow<UserSettingsEntity?>

    @Query("SELECT * FROM user_settings WHERE id = ${UserSettingsEntity.SINGLETON_ID}")
    suspend fun get(): UserSettingsEntity?

    /** Always writes the single row (id is forced to SINGLETON_ID by the repository). */
    @Upsert
    suspend fun upsert(settings: UserSettingsEntity)
}
