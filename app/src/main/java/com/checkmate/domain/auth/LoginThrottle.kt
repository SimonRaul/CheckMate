package com.checkmate.domain.auth

import com.checkmate.util.Clock

/**
 * Slows down password guessing on the login screen (AUTH-3): after [maxFailures]
 * failed attempts in a row, sign-in is locked for [lockMillis].
 */
class LoginThrottle(
    private val clock: Clock,
    private val maxFailures: Int = 5,
    private val lockMillis: Long = 30_000,
) {
    private var failures = 0
    private var lockedUntil = 0L

    /** Milliseconds left before sign-in is allowed again; 0 when not locked. */
    fun remainingLockMillis(): Long = (lockedUntil - clock.now()).coerceAtLeast(0)

    fun isLocked(): Boolean = remainingLockMillis() > 0

    fun onFailure() {
        failures++
        if (failures >= maxFailures) {
            lockedUntil = clock.now() + lockMillis
            failures = 0
        }
    }

    fun onSuccess() {
        failures = 0
        lockedUntil = 0
    }
}
