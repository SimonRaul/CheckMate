package com.checkmate.data.remote

import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path

/** Retrofit interface for the Gemini REST API (base URL in NetworkModule). */
interface GeminiApi {

    /** POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent */
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Body request: GenerateContentRequest,
    ): GenerateContentResponse

    companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/"
        const val API_KEY_HEADER = "x-goog-api-key"
    }
}
