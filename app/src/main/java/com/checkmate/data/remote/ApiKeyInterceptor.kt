package com.checkmate.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the Gemini API key as a request HEADER (not a ?key= query parameter),
 * so it never appears in URLs, URL logs or crash reports.
 * The key itself comes from BuildConfig, which Gradle fills from the local .env file.
 */
class ApiKeyInterceptor(private val apiKey: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val key = apiKey()
        val request = if (key.isBlank()) chain.request() else {
            chain.request().newBuilder().header(GeminiApi.API_KEY_HEADER, key).build()
        }
        return chain.proceed(request)
    }
}
