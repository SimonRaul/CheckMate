package com.checkmate.data.session

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Who is signed in on this phone. The app uses DataStore; tests use an in-memory one. */
interface Session {
    /** The signed-in user's id, or null when signed out. */
    val userId: Flow<Long?>

    suspend fun signIn(userId: Long)

    suspend fun signOut()
}

class NotSignedInException : IllegalStateException("No user is signed in")

suspend fun Session.requireUserId(): Long = userId.first() ?: throw NotSignedInException()
