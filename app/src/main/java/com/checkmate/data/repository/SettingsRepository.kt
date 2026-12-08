package com.checkmate.data.repository

import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.entity.UserSettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Reads/writes the single user_settings row (revtag, currency, defaults). */
@Singleton
class SettingsRepository @Inject constructor(
    private val dao: SettingsDao,
) {
    /** Never emits null: falls back to defaults if the row is somehow missing. */
    val settings: Flow<UserSettingsEntity> = dao.observe().map { it ?: UserSettingsEntity.DEFAULTS }

    suspend fun get(): UserSettingsEntity = dao.get() ?: UserSettingsEntity.DEFAULTS

    /** Applies [transform] to the current settings, normalises and saves them. */
    suspend fun update(transform: (UserSettingsEntity) -> UserSettingsEntity) {
        dao.upsert(normalize(transform(get())))
    }

    companion object {
        fun normalize(s: UserSettingsEntity): UserSettingsEntity = s.copy(
            id = UserSettingsEntity.SINGLETON_ID,
            revtag = s.revtag.trim().removePrefix("@").lowercase(),
            currency = s.currency.trim().uppercase(),
            displayName = s.displayName.trim(),
            defaultTipPercent = s.defaultTipPercent.coerceIn(0.0, 100.0),
            messageTemplate = s.messageTemplate.ifBlank { UserSettingsEntity.DEFAULT_MESSAGE_TEMPLATE },
        )
    }
}
