package com.checkmate.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// ---------------------------------------------------------------------------
// Gemini REST API: generateContent request/response (only the fields we use)
// https://ai.google.dev/api/generate-content
// ---------------------------------------------------------------------------

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null,
)

@Serializable
data class Content(
    val role: String? = null,
    val parts: List<Part> = emptyList(),
)

@Serializable
data class Part(
    val text: String? = null,
    val inlineData: InlineData? = null,
)

@Serializable
data class InlineData(
    val mimeType: String,
    /** Base64-encoded bytes. */
    val data: String,
)

@Serializable
data class GenerationConfig(
    val temperature: Double? = null,
    val responseMimeType: String? = null,
    /** OpenAPI-style schema; forces the model to answer with matching JSON. */
    val responseSchema: JsonObject? = null,
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<Candidate> = emptyList(),
    val promptFeedback: PromptFeedback? = null,
) {
    /** Concatenated text of the first candidate, or null. */
    val firstText: String?
        get() = candidates.firstOrNull()?.content?.parts
            ?.mapNotNull { it.text }
            ?.joinToString("")
            ?.takeIf { it.isNotBlank() }
}

@Serializable
data class Candidate(
    val content: Content? = null,
    val finishReason: String? = null,
)

@Serializable
data class PromptFeedback(
    val blockReason: String? = null,
)

/** Error body: {"error": {"code": 400, "message": "...", "status": "INVALID_ARGUMENT"}} */
@Serializable
data class GeminiErrorEnvelope(val error: GeminiError? = null)

@Serializable
data class GeminiError(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null,
)

// ---------------------------------------------------------------------------
// The JSON we ask Gemini to return (see ReceiptPrompt.RESPONSE_SCHEMA).
// Prices are STRINGS so no floating-point rounding happens before BigDecimal.
// ---------------------------------------------------------------------------

@Serializable
data class OcrReceipt(
    val merchant: String? = null,
    /** Requested as YYYY-MM-DD. */
    val date: String? = null,
    val currency: String? = null,
    val items: List<OcrItem> = emptyList(),
    val subtotal: String? = null,
    val tax: String? = null,
    val tip: String? = null,
    /** A tip the bill only *suggests* ("Sugestie bacsis 17.00"), not charged (FIX-7). */
    @SerialName("suggested_tip") val suggestedTip: String? = null,
    val total: String? = null,
)

@Serializable
data class OcrItem(
    val name: String? = null,
    /** Can be fractional for weighed items: 0.352 (FIX-6). */
    val quantity: Double? = null,
    @SerialName("unit_price") val unitPrice: String? = null,
    @SerialName("total_price") val totalPrice: String? = null,
)
