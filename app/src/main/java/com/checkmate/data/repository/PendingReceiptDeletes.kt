package com.checkmate.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FIX-4: deleting a check hides it at once and deletes it for real only after the Undo window.
 * Lives outside any screen so the delete still happens if the user moves on. If the app dies
 * inside the window, the check simply survives (the safe way round).
 */
@Singleton
class PendingReceiptDeletes(
    private val receipts: ReceiptRepository,
    private val scope: CoroutineScope,
    private val undoWindowMs: Long,
) {
    @Inject
    constructor(receipts: ReceiptRepository) :
        this(receipts, CoroutineScope(SupervisorJob() + Dispatchers.IO), UNDO_WINDOW_MS)

    private val jobs = mutableMapOf<Long, Job>()
    private val _ids = MutableStateFlow<Set<Long>>(emptySet())

    /** Checks waiting to be deleted; screens hide them. */
    val ids: StateFlow<Set<Long>> = _ids.asStateFlow()

    fun delete(id: Long) = synchronized(jobs) {
        if (id in jobs) return
        _ids.update { it + id }
        jobs[id] = scope.launch {
            delay(undoWindowMs)
            try {
                receipts.deleteReceipt(id)
            } finally {
                synchronized(jobs) { jobs.remove(id) }
                _ids.update { it - id }
            }
        }
    }

    /** @return true if the check was still waiting and is now back. */
    fun undo(id: Long): Boolean = synchronized(jobs) {
        val job = jobs.remove(id) ?: return false
        job.cancel()
        _ids.update { it - id }
        true
    }

    companion object {
        /** A little longer than a short snackbar (4 s), so Undo is never offered for a deleted check. */
        const val UNDO_WINDOW_MS = 5_000L
    }
}
