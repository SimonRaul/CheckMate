package com.checkmate.domain

import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything needed to write one mate's payment request. */
data class PaymentRequest(
    val mateName: String,
    val merchant: String,
    val dateMillis: Long,
    val amountMinor: Long,
    val currency: String,
    /** e.g. ["Pizza", "½ Wine"] */
    val itemLabels: List<String>,
    /** Revolut link, or null when the user has no Revtag (it's optional). */
    val link: String?,
)

/**
 * Fills the user's message template (stored in user_settings.message_template).
 *
 * Placeholders: {name} {merchant} {date} {amount} {currency} {items} {link}
 * Unknown placeholders are left as they are. If the template has no {link},
 * the link is appended so the message is always payable. Without a Revtag there is
 * no link: the sentence that holds {link} is dropped cleanly (PAY-2).
 */
object PaymentMessageBuilder {

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    fun build(template: String, request: PaymentRequest, zone: ZoneId = ZoneId.systemDefault()): String {
        val link = request.link
        val source = if (link == null) removeLinkSentences(template) else template
        val date = DATE_FORMAT.format(Instant.ofEpochMilli(request.dateMillis).atZone(zone))
        val values = mapOf(
            "{name}" to request.mateName,
            "{merchant}" to request.merchant,
            "{date}" to date,
            "{amount}" to Money.format(request.amountMinor),
            "{currency}" to request.currency,
            "{items}" to request.itemLabels.joinToString(", ").ifEmpty { "your share" },
            "{link}" to (link ?: ""),
        )
        // Single pass so a value that happens to contain "{...}" is never substituted again.
        val filled = PLACEHOLDER.replace(source) { match -> values[match.value] ?: match.value }
        return if (link == null || "{link}" in template) filled else "$filled\n$link"
    }

    /**
     * Removes the sentence containing each {link} ("Tap to pay me on Revolut: {link}"),
     * and the whole line when nothing else is left on it. Works on the template, so dots
     * inside amounts or names can't confuse it.
     */
    internal fun removeLinkSentences(template: String): String =
        template.lines().mapNotNull { line ->
            var out = line
            while ("{link}" in out) {
                val at = out.indexOf("{link}")
                val start = SENTENCE_END.findAll(out.substring(0, at)).lastOrNull()?.range?.last?.plus(1) ?: 0
                var end = at + "{link}".length
                while (end < out.length && out[end] in ".!?") end++
                out = (out.substring(0, start).trimEnd() + " " + out.substring(end).trimStart()).trim()
            }
            out.ifBlank { null }
        }.joinToString("\n")

    private val SENTENCE_END = Regex("[.!?](\\s|$)")

    /**
     * Builds the request for one mate, or null when there is nothing to ask for
     * (the payer or a zero amount). Without a valid Revtag the request has no link.
     */
    fun requestFor(
        draft: ReceiptDraft,
        mate: DraftMate,
        share: MateShare,
        revtag: String,
    ): PaymentRequest? {
        if (mate.isPayer || share.totalMinor <= 0) return null
        val link = RevolutLinkBuilder.buildOrNull(revtag, draft.currency, share.totalMinor)
        return PaymentRequest(
            mateName = mate.displayName.trim(),
            merchant = draft.merchantName.trim().ifEmpty { "dinner" },
            dateMillis = draft.receiptDate,
            amountMinor = share.totalMinor,
            currency = draft.currency,
            itemLabels = itemLabelsFor(draft, mate.key),
            link = link,
        )
    }

    /** One message for a group chat: a line per mate with their amount and link. */
    fun buildGroupMessage(
        merchant: String,
        requests: List<PaymentRequest>,
        senderName: String = "",
    ): String = buildString {
        append("🧾 $merchant: here's what everyone owes")
        if (senderName.isNotBlank()) append(" ${senderName.trim()}")
        appendLine(":")
        requests.forEach { r ->
            append("• ${r.mateName}: ${Money.format(r.amountMinor, r.currency)}")
            if (r.link != null) append(" → ${r.link}")
            appendLine()
        }
        append("— sent with CheckMate")
    }

    /** "Pizza", "½ Wine", "⅔ Beer", "2/5 Platter" for the items a mate is part of. */
    fun itemLabelsFor(draft: ReceiptDraft, mateKey: String): List<String> =
        draft.items.mapNotNull { item ->
            val weight = item.assignments[mateKey]?.takeIf { it > 0 } ?: return@mapNotNull null
            val total = item.assignments.values.filter { it > 0 }.sum()
            val name = item.name.trim()
            if (weight == total) name else "${fraction(weight, total)} $name"
        }

    private fun fraction(numerator: Int, denominator: Int): String {
        val g = gcd(numerator, denominator)
        val n = numerator / g
        val d = denominator / g
        return VULGAR_FRACTIONS["$n/$d"] ?: "$n/$d"
    }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    private val PLACEHOLDER = Regex("\\{[a-z]+\\}")

    private val VULGAR_FRACTIONS = mapOf(
        "1/2" to "½", "1/3" to "⅓", "2/3" to "⅔", "1/4" to "¼", "3/4" to "¾",
        "1/5" to "⅕", "1/6" to "⅙", "1/8" to "⅛",
    )
}
