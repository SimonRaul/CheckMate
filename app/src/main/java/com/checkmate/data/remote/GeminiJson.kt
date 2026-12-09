package com.checkmate.data.remote

import kotlinx.serialization.json.Json

/** JSON settings shared by Retrofit and the receipt parser. */
val GeminiJson: Json = Json {
    ignoreUnknownKeys = true // Gemini adds fields over time
    explicitNulls = false // omit nulls in requests
    isLenient = true
    coerceInputValues = true
}
