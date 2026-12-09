package com.checkmate.data.repository

import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.data.session.Session
import com.checkmate.data.session.requireUserId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The signed-in user's preferences (currency, default tip, message template). */
@Singleton
class SettingsRepository @Inject constructor(
    private val dao: SettingsDao,
    private val session: Session,
) {
    /** Never emits null: falls back to defaults if the row is somehow missing. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: Flow<UserSettingsEntity> = session.userId.flatMapLatest { id ->
        if (id == null) flowOf(UserSettingsEntity.DEFAULTS)
        else dao.observe(id).map { it ?: UserSettingsEntity.DEFAULTS.copy(userId = id) }
    }

    suspend fun get(): UserSettingsEntity {
        val id = session.userId.first() ?: return UserSettingsEntity.DEFAULTS
        return dao.get(id) ?: UserSettingsEntity.DEFAULTS.copy(userId = id)
    }

    /** Applies [transform] to the current settings, normalises and saves them. */
    suspend fun update(transform: (UserSettingsEntity) -> UserSettingsEntity) {
        val userId = session.requireUserId()
        val current = dao.get(userId) ?: UserSettingsEntity(userId = userId)
        dao.upsert(normalize(transform(current)).copy(id = current.id, userId = userId))
    }

    companion object {
        fun normalize(s: UserSettingsEntity): UserSettingsEntity = s.copy(
            currency = s.currency.trim().uppercase(),
            defaultTipPercent = s.defaultTipPercent.coerceIn(0.0, 100.0),
            // L10N-1: the default is stored as "use the default", so it follows the app's language.
            messageTemplate = if (s.usesDefaultTemplate) UserSettingsEntity.USE_DEFAULT_TEMPLATE else s.messageTemplate,
        )
    }
}
