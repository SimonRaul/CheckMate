package com.checkmate.config

import com.checkmate.BuildConfig

/**
 * Single access point for build-time configuration.
 *
 * Values come from the local `.env` file, which Gradle injects into [BuildConfig]
 * at build time (see app/build.gradle.kts). No secret is hardcoded in source.
 */
object AppConfig {
    val geminiApiKey: String get() = BuildConfig.GEMINI_API_KEY
    val geminiModel: String get() = BuildConfig.GEMINI_MODEL
    val geminiFallbackModel: String get() = BuildConfig.GEMINI_FALLBACK_MODEL

    /** False when no key was provided; the UI then falls back to manual entry. */
    val isGeminiConfigured: Boolean get() = geminiApiKey.isNotBlank()
}
