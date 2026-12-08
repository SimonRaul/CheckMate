package com.checkmate.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PasswordHasherTest {

    @Test
    fun samePasswordTwoSaltsGivesTwoHashes() {
        val a = PasswordHasher.hash("secret123")
        val b = PasswordHasher.hash("secret123")
        assertNotEquals(a.salt, b.salt)
        assertNotEquals(a.hash, b.hash)
    }

    @Test
    fun verifyAcceptsOnlyTheRightPassword() {
        val h = PasswordHasher.hash("secret123")
        assertTrue(PasswordHasher.verify("secret123", h.hash, h.salt))
        assertFalse(PasswordHasher.verify("secret124", h.hash, h.salt))
        assertFalse(PasswordHasher.verify("", h.hash, h.salt))
    }

    @Test
    fun saltIs16BytesAndKeyIs256Bits() {
        val h = PasswordHasher.hash("secret123")
        assertEquals(16, Base64.getDecoder().decode(h.salt).size)
        assertEquals(32, Base64.getDecoder().decode(h.hash).size)
        assertTrue(PasswordHasher.ITERATIONS >= 120_000)
    }

    @Test
    fun hashIsNotThePassword() {
        val h = PasswordHasher.hash("secret123")
        assertFalse(h.hash.contains("secret123"))
    }

    @Test
    fun corruptStoredValuesDoNotCrash() {
        assertFalse(PasswordHasher.verify("secret123", "%%%not-base64", "%%%"))
    }
}
