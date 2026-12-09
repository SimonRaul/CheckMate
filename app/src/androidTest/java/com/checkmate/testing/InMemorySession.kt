package com.checkmate.testing

import com.checkmate.data.session.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Session for tests: no DataStore, so tests never touch the app's real sign-in. */
class InMemorySession(initial: Long? = null) : Session {
    private val id = MutableStateFlow(initial)
    override val userId: StateFlow<Long?> = id
    override suspend fun signIn(userId: Long) { id.value = userId }
    override suspend fun signOut() { id.value = null }
}
