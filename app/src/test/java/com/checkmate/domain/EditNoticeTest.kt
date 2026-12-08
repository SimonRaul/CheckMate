package com.checkmate.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditNoticeTest {
    @Test
    fun namesWhoWereMarkedUnpaid() {
        assertNull(EditNotice.markedUnpaid(emptyList()))
        assertEquals("Ana's share changed, so Ana is marked unpaid.", EditNotice.markedUnpaid(listOf("Ana")))
        assertEquals(
            "Ana's and Bob's shares changed, so they're marked unpaid.",
            EditNotice.markedUnpaid(listOf("Ana", "Bob")),
        )
        assertEquals(
            "Ana's, Bob's and Cris's shares changed, so they're marked unpaid.",
            EditNotice.markedUnpaid(listOf("Ana", "Bob", "Cris")),
        )
    }
}
