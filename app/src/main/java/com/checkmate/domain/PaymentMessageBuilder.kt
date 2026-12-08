package com.checkmate.domain

import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.Money
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import com.checkmate.util.Dates
import java.time.ZoneId
import java.util.Locale

/** Everything needed to write one mate's payment request. */
data class PaymentRequest(
    val mateName: String,
    /** Blank when the check has no name: the message then uses [PaymentMessageStrings.defaultMerchant]. */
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
 * L10N-1: the builder's own words, and the locale for amounts and dates. The caller builds it
 * from string resources (see `StringResolver.paymentMessageStrings()`), so this stays pure Kotlin.
 */
data class PaymentMessageStrings(
    /** {items} when no item is listed: "your share". */
    val yourShare: String,
    /** {merchant} when the check has no name: "dinner". */
    val defaultMerchant: String,
    /** First line of the group message; `%1$s` = merchant. */
    val groupHeader: String,
    /** Same with the sender's name; `%1$s` = merchant, `%2$s` = sender. */
    val groupHeaderWithSender: String,
    /** Last line of the group message: "— sent with CheckMate". */
    val signature: String,
    /** Decimal separator, "lei" for RON in Romanian, month names. */
    val locale: Locale,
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

    fun build(
        template: String,
        request: PaymentRequest,
        strings: PaymentMessageStrings,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val link = request.link
        val source = if (link == null) removeLinkSentences(template) else template
        val values = mapOf(
            "{name}" to request.mateName,
            "{merchant}" to request.merchant.ifBlank { strings.defaultMerchant },
            "{date}" to Dates.format(request.dateMillis, zone, strings.locale),
            "{amount}" to Money.format(request.amountMinor, strings.locale),
            "{currency}" to request.currency,
            "{items}" to request.itemLabels.joinToString(", ").ifEmpty { strings.yourShare },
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
            merchant = draft.merchantName.trim(),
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
        strings: PaymentMessageStrings,
        senderName: String = "",
    ): String = buildString {
        val header = if (senderName.isBlank()) strings.groupHeader.format(strings.locale, merchant)
        else strings.groupHeaderWithSender.format(strings.locale, merchant, senderName.trim())
        appendLine(header)
        requests.forEach { r ->
            append("• ${r.mateName}: ${Money.format(r.amountMinor, r.currency, strings.locale)}")
            if (r.link != null) append(" → ${r.link}")
            appendLine()
        }
        append(strings.signature)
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
