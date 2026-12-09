package com.checkmate

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies that Gradle generated the .env-backed BuildConfig fields. */
class AppConfigTest {
    @Test
    fun buildConfigFieldsExist() {
        assertNotNull(BuildConfig.GEMINI_API_KEY)
        assertTrue(BuildConfig.GEMINI_MODEL.isNotBlank())
    }
}
