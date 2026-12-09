package com.checkmate.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.appPrefs: DataStore<Preferences> by preferencesDataStore(name = "checkmate_prefs")

/** Keeps the signed-in user across restarts until they sign out (AUTH-3, AUTH-4). */
@Singleton
class DataStoreSession @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Session {
    private val store get() = context.appPrefs

    override val userId: Flow<Long?> = context.appPrefs.data.map { it[USER_ID] }.distinctUntilChanged()

    override suspend fun signIn(userId: Long) {
        store.edit { it[USER_ID] = userId }
    }

    override suspend fun signOut() {
        store.edit { it.remove(USER_ID) }
    }

    private companion object {
        val USER_ID = longPreferencesKey("signed_in_user_id")
    }
}

/** Small per-device UI preferences (dismissed hints). */
@Singleton
class AppPreferences @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    val revtagHintDismissed: Flow<Boolean> = context.appPrefs.data.map { it[REVTAG_HINT_DISMISSED] ?: false }

    suspend fun dismissRevtagHint() {
        context.appPrefs.edit { it[REVTAG_HINT_DISMISSED] = true }
    }

    private companion object {
        val REVTAG_HINT_DISMISSED = booleanPreferencesKey("revtag_hint_dismissed")
    }
}
