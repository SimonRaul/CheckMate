package com.checkmate.util

/** Wall clock, injectable so tests can control timestamps. */
fun interface Clock {
    fun now(): Long

    companion object {
        val System = Clock { java.lang.System.currentTimeMillis() }
    }
}
