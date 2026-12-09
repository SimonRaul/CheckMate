package com.checkmate.domain.model

import androidx.annotation.StringRes
import com.checkmate.R
import com.checkmate.text.UiText

/** Outcome of scanning a receipt photo. Drives the Scan screen's UI states. */
sealed interface ScanResult {
    data class Success(
        val draft: ReceiptDraft,
        /** Non-fatal issues to show on the Review screen (e.g. totals don't match). */
        val warnings: List<UiText> = emptyList(),
        /** Neutral information for the Review screen (e.g. a suggested tip that wasn't added). */
        val notes: List<UiText> = emptyList(),
    ) : ScanResult

    data class Failure(val error: ScanError, val detail: String? = null) : ScanResult
}

/**
 * [messageRes]: what the Scan screen tells the user (L10N-1: a string resource).
 * [retryable]: re-sending the same photo might work, so the error dialog offers "Try again" (FIX-2).
 */
enum class ScanError(@StringRes val messageRes: Int, val retryable: Boolean = true) {
    MISSING_API_KEY(R.string.scan_error_missing_api_key, retryable = false),
    OFFLINE(R.string.scan_error_offline),
    INVALID_API_KEY(R.string.scan_error_invalid_api_key, retryable = false),
    MODEL_UNAVAILABLE(R.string.scan_error_model_unavailable, retryable = false),
    QUOTA_EXCEEDED(R.string.scan_error_quota_exceeded),
    SERVER_ERROR(R.string.scan_error_server_error),
    TIMEOUT(R.string.scan_error_timeout),
    BLOCKED(R.string.scan_error_blocked, retryable = false),
    NOT_A_RECEIPT(R.string.scan_error_not_a_receipt, retryable = false),
    UNREADABLE_RESPONSE(R.string.scan_error_unreadable_response),
    IMAGE_ERROR(R.string.scan_error_image_error, retryable = false),
}
