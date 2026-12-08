package com.checkmate.domain

import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class PaymentMessageBuilderTest {

    private val utc = ZoneOffset.UTC

    /** Same words as values/strings_core.xml; the app builds this from resources (L10N-1). */
    private val en = PaymentMessageStrings(
        yourShare = "your share",
        defaultMerchant = "dinner",
        groupHeader = "🧾 %1\$s: here's what everyone owes:",
        groupHeaderWithSender = "🧾 %1\$s: here's what everyone owes %2\$s:",
        signature = "— sent with CheckMate",
        locale = Locale.ENGLISH,
    )
    private val ro = PaymentMessageStrings(
        yourShare = "partea ta",
        defaultMerchant = "cină",
        groupHeader = "🧾 %1\$s: iată cât datorează fiecare:",
        groupHeaderWithSender = "🧾 %1\$s: iată cât are de dat fiecare către %2\$s:",
        signature = "— trimis cu CheckMate",
        locale = Locale.forLanguageTag("ro-RO"),
    )
    private val date = LocalDate.of(2026, 11, 11).atStartOfDay(utc).toInstant().toEpochMilli()

    private val me = DraftMate(key = "me", displayName = "Me", isPayer = true)
    private val ana = DraftMate(key = "ana", displayName = "Ana")
    private val bob = DraftMate(key = "bob", displayName = "Bob")
    private val draft = ReceiptDraft(
        merchantName = "Trattoria",
        receiptDate = date,
        currency = "RON",
        items = listOf(
            DraftItem(key = "pizza", name = "Pizza", unitPriceMinor = 4000, assignments = mapOf("ana" to 1)),
            DraftItem(key = "wine", name = "Wine", unitPriceMinor = 3000, assignments = mapOf("ana" to 1, "bob" to 1)),
            DraftItem(key = "beer", name = "Beer", unitPriceMinor = 3000, assignments = mapOf("bob" to 2, "me" to 1)),
        ),
        mates = listOf(me, ana, bob),
    )

    @Test
    fun defaultTemplateIsFilled() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 5500, 550), "raulal96w4")!!
        val message = PaymentMessageBuilder.build(UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE, request, en, utc)

        assertEquals(
            "Hey Ana! 🧾 Your share from Trattoria (11 Nov 2026) is 60.50 RON (Pizza, ½ Wine). " +
                "Tap to pay me on Revolut: https://revolut.me/raulal96w4?currency=RON&amount=6050\n" +
                "— sent with CheckMate",
            message,
        )
    }

    @Test
    fun itemLabelsShowFractions() {
        assertEquals(listOf("Pizza", "½ Wine"), PaymentMessageBuilder.itemLabelsFor(draft, "ana"))
        assertEquals(listOf("½ Wine", "⅔ Beer"), PaymentMessageBuilder.itemLabelsFor(draft, "bob"))
        assertEquals(listOf("⅓ Beer"), PaymentMessageBuilder.itemLabelsFor(draft, "me"))
    }

    @Test
    fun linkIsAppendedWhenTemplateHasNoLinkPlaceholder() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 1000, 0), "raulal96w4")!!
        val message = PaymentMessageBuilder.build("Pay me {amount} {currency} pls", request, en, utc)
        assertEquals("Pay me 10.00 RON pls\nhttps://revolut.me/raulal96w4?currency=RON&amount=1000", message)
    }

    @Test
    fun unknownPlaceholdersAndBracesInValuesAreLeftAlone() {
        val request = PaymentMessageBuilder.requestFor(
            draft.copy(merchantName = "{amount} Bar"), ana, MateShare("ana", 1000, 0), "raulal96w4",
        )!!
        val message = PaymentMessageBuilder.build("{name} {foo} {merchant} {link}", request, en, utc)
        assertEquals("Ana {foo} {amount} Bar https://revolut.me/raulal96w4?currency=RON&amount=1000", message)
    }

    @Test
    fun noRequestForPayerOrZeroAmount() {
        assertNull(PaymentMessageBuilder.requestFor(draft, me, MateShare("me", 1000, 100), "raulal96w4"))
        assertNull(PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 0, 0), "raulal96w4"))
    }

    // ---- PAY-2: Revtag is optional ------------------------------------------------

    @Test
    fun withoutRevtagTheRequestHasNoLink() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 1000, 0), "")!!
        assertNull(request.link)
    }

    @Test
    fun defaultTemplateWithoutRevtagDropsTheLinkSentenceCleanly() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 5500, 550), "")!!
        val message = PaymentMessageBuilder.build(UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE, request, en, utc)
        assertEquals(
            "Hey Ana! 🧾 Your share from Trattoria (11 Nov 2026) is 60.50 RON (Pizza, ½ Wine).\n" +
                "— sent with CheckMate",
            message,
        )
        assertFalse(message.contains("Revolut"))
        assertFalse(message.contains("{link}"))
    }

    @Test
    fun customTemplatesWithoutRevtag() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 1000, 0), "")!!
        // Link on its own line: the line goes.
        assertEquals("Pay me {amount} pls".replace("{amount}", "10.00"),
            PaymentMessageBuilder.build("Pay me {amount} pls\nRevolut: {link}", request, en, utc))
        // No {link} in the template: nothing is appended.
        assertEquals("Hi Ana, 10.00 RON", PaymentMessageBuilder.build("Hi {name}, {amount} {currency}", request, en, utc))
        // Link mid-paragraph: only its sentence goes.
        assertEquals("Hi Ana! Thanks.", PaymentMessageBuilder.build("Hi {name}! Pay here {link}. Thanks.", request, en, utc))
    }

    @Test
    fun groupMessageWithoutRevtagListsAmountsOnly() {
        val requests = listOf(ana, bob).mapNotNull {
            PaymentMessageBuilder.requestFor(draft, it, MateShare(it.key, 1000, 0), "")
        }
        val message = PaymentMessageBuilder.buildGroupMessage("Trattoria", requests, en)
        assertTrue(message.contains("• Ana: 10.00 RON\n"))
        assertFalse(message.contains("→"))
    }

    @Test
    fun groupMessageListsEveryone() {
        val shares = mapOf("ana" to MateShare("ana", 5500, 550), "bob" to MateShare("bob", 3500, 350))
        val requests = listOf(ana, bob).mapNotNull {
            PaymentMessageBuilder.requestFor(draft, it, shares.getValue(it.key), "raulal96w4")
        }
        val message = PaymentMessageBuilder.buildGroupMessage("Trattoria", requests, en)
        assertTrue(message.contains("• Ana: 60.50 RON → https://revolut.me/raulal96w4?currency=RON&amount=6050"))
        assertTrue(message.contains("• Bob: 38.50 RON → https://revolut.me/raulal96w4?currency=RON&amount=3850"))
    }

    @Test
    fun endToEndSplitToLinks() {
        // Calculator output feeds straight into the links, which add up to what the mates owe.
        val withTip = draft.copy(tipMinor = SplitCalculator.tipFromPercent(draft.subtotalMinor, 10.0))
        val split = SplitCalculator.calculate(withTip)
        val amounts = withTip.mates.mapNotNull { mate ->
            PaymentMessageBuilder.requestFor(withTip, mate, split.shareFor(mate.key)!!, "raulal96w4")
        }.map { it.link!!.substringAfter("amount=").toLong() }

        val payerTotal = split.shareFor("me")!!.totalMinor
        assertEquals(withTip.totalMinor - payerTotal, amounts.sum())
    }

    // ---- L10N-1 ---------------------------------------------------------------------

    @Test
    fun romanianStringsFormatAmountsDatesAndKeepTheLink() {
        val request = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 5500, 550), "raulal96w4")!!
        val template = "Salut, {name}! 🧾 Partea ta de la {merchant} ({date}) este {amount} {currency} ({items}). " +
            "Apasă aici ca să-mi plătești pe Revolut: {link}\n— trimis cu CheckMate"
        assertEquals(
            "Salut, Ana! 🧾 Partea ta de la Trattoria (11 nov. 2026) este 60,50 RON (Pizza, ½ Wine). " +
                "Apasă aici ca să-mi plătești pe Revolut: https://revolut.me/raulal96w4?currency=RON&amount=6050\n" +
                "— trimis cu CheckMate",
            PaymentMessageBuilder.build(template, request, ro, utc),
        )
        // Without a Revtag the link sentence still goes cleanly.
        val noLink = PaymentMessageBuilder.requestFor(draft, ana, MateShare("ana", 5500, 550), "")!!
        assertEquals(
            "Salut, Ana! 🧾 Partea ta de la Trattoria (11 nov. 2026) este 60,50 RON (Pizza, ½ Wine).\n— trimis cu CheckMate",
            PaymentMessageBuilder.build(template, noLink, ro, utc),
        )
    }

    @Test
    fun missingItemsAndMerchantUseTheGivenWords() {
        val noName = draft.copy(merchantName = "  ")
        val request = PaymentMessageBuilder.requestFor(noName, ana, MateShare("ana", 1000, 0), "")!!.copy(itemLabels = emptyList())
        assertEquals("dinner: your share", PaymentMessageBuilder.build("{merchant}: {items}", request, en, utc))
        assertEquals("cină: partea ta", PaymentMessageBuilder.build("{merchant}: {items}", request, ro, utc))
    }

    @Test
    fun groupMessageInRomanian() {
        val requests = listOf(ana, bob).mapNotNull {
            PaymentMessageBuilder.requestFor(draft, it, MateShare(it.key, 5335, 0), "")
        }
        assertEquals(
            "🧾 Trattoria: iată cât are de dat fiecare către Bianca:\n• Ana: 53,35 lei\n• Bob: 53,35 lei\n— trimis cu CheckMate",
            PaymentMessageBuilder.buildGroupMessage("Trattoria", requests, ro, senderName = " Bianca "),
        )
        assertEquals(
            "🧾 Trattoria: here's what everyone owes:\n• Ana: 53.35 RON\n• Bob: 53.35 RON\n— sent with CheckMate",
            PaymentMessageBuilder.buildGroupMessage("Trattoria", requests, en),
        )
    }

    @Test
    fun legacyEnglishDefaultCountsAsDefault() {
        assertTrue(UserSettingsEntity.isDefaultTemplate(UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE))
        assertTrue(UserSettingsEntity.isDefaultTemplate(UserSettingsEntity.USE_DEFAULT_TEMPLATE))
        assertTrue(UserSettingsEntity.DEFAULTS.usesDefaultTemplate)
        assertFalse(UserSettingsEntity.isDefaultTemplate("Pay me {amount}: {link}"))
    }
}
