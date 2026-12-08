package com.checkmate.domain.model

/** Outcome of scanning a receipt photo. Drives the Scan screen's UI states. */
sealed interface ScanResult {
    data class Success(
        val draft: ReceiptDraft,
        /** Non-fatal issues to show on the Review screen (e.g. totals don't match). */
        val warnings: List<String> = emptyList(),
        /** Neutral information for the Review screen (e.g. a suggested tip that wasn't added). */
        val notes: List<String> = emptyList(),
    ) : ScanResult

    data class Failure(val error: ScanError, val detail: String? = null) : ScanResult
}

/** [retryable]: re-sending the same photo might work, so the error dialog offers "Try again" (FIX-2). */
enum class ScanError(val userMessage: String, val retryable: Boolean = true) {
    MISSING_API_KEY("AI key missing. Add GEMINI_API_KEY to .env and rebuild. You can still enter the bill manually.", retryable = false),
    OFFLINE("No internet connection. Check your connection or enter the bill manually."),
    INVALID_API_KEY("The Gemini API key was rejected. Check GEMINI_API_KEY in .env.", retryable = false),
    MODEL_UNAVAILABLE("The Gemini model set in GEMINI_MODEL isn't available. Update it in .env and rebuild.", retryable = false),
    QUOTA_EXCEEDED("Gemini is busy or the free quota is used up. Try again in a minute."),
    SERVER_ERROR("Gemini is overloaded or had a problem. Please try again in a moment."),
    TIMEOUT("Gemini took too long to answer. Please try again."),
    BLOCKED("Gemini refused to read this image.", retryable = false),
    NOT_A_RECEIPT("No items found. Try a sharper, well-lit photo of the whole receipt.", retryable = false),
    UNREADABLE_RESPONSE("Couldn't understand Gemini's answer. Please try again."),
    IMAGE_ERROR("Couldn't open that image.", retryable = false),
}
