package com.checkmate.domain.auth

import com.checkmate.util.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginThrottleTest {
    private var now = 1_000_000L
    private val throttle = LoginThrottle(Clock { now })

    @Test
    fun fiveFailuresLockFor30Seconds() {
        repeat(4) { throttle.onFailure() }
        assertFalse(throttle.isLocked())
        throttle.onFailure()
        assertTrue(throttle.isLocked())
        assertEquals(30_000L, throttle.remainingLockMillis())
        now += 29_999
        assertTrue(throttle.isLocked())
        now += 1
        assertFalse(throttle.isLocked())
    }

    @Test
    fun successResetsTheCount() {
        repeat(4) { throttle.onFailure() }
        throttle.onSuccess()
        repeat(4) { throttle.onFailure() }
        assertFalse(throttle.isLocked())
    }
}
