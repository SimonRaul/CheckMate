package com.checkmate.config

/** Gemini settings, injected so tests can supply their own values. */
data class GeminiConfig(
    val apiKey: String,
    val model: String,
    /** Tried when [model] is overloaded, times out or is retired. Blank = retry [model]. */
    val fallbackModel: String = "",
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()

    companion object {
        /** Real values: from .env via BuildConfig. */
        fun fromBuildConfig() = GeminiConfig(AppConfig.geminiApiKey, AppConfig.geminiModel, AppConfig.geminiFallbackModel)
    }
}
