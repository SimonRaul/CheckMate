package com.checkmate.text

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.checkmate.R
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.domain.EditNotice
import com.checkmate.domain.PaymentMessageBuilder
import com.checkmate.domain.PaymentRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** L10N-1: the real English and Romanian resources, resolved the way ViewModels do it. */
@RunWith(AndroidJUnit4::class)
class LocalizationTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    private fun resolverFor(tag: String): AndroidStringResolver {
        val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return AndroidStringResolver(app.createConfigurationContext(config))
    }

    private val en = resolverFor("en-US")
    private val ro = resolverFor("ro-RO")

    @Test
    fun editNoticeInBothLanguages() {
        fun text(r: StringResolver, vararg names: String) = r.resolve(EditNotice.markedUnpaid(names.toList())!!)
        assertEquals("Ana's share changed, so Ana is marked unpaid.", text(en, "Ana"))
        assertEquals("Ana's and Bob's shares changed, so they're marked unpaid.", text(en, "Ana", "Bob"))
        assertEquals("Ana's, Bob's and Cris's shares changed, so they're marked unpaid.", text(en, "Ana", "Bob", "Cris"))
        assertEquals("Suma datorată de Ana s-a schimbat, așa că a fost marcată ca neplătită.", text(ro, "Ana"))
        assertEquals(
            "Sumele datorate de Ana și Bob s-au schimbat, așa că au fost marcate ca neplătite.",
            text(ro, "Ana", "Bob"),
        )
        assertEquals(
            "Sumele datorate de Ana, Bob și Cris s-au schimbat, așa că au fost marcate ca neplătite.",
            text(ro, "Ana", "Bob", "Cris"),
        )
    }

    @Test
    fun romanianPluralsUseOneFewOther() {
        assertEquals("1 notă", ro.plural(R.plurals.count_checks, 1))
        assertEquals("2 note", ro.plural(R.plurals.count_checks, 2))
        assertEquals("19 note", ro.plural(R.plurals.count_checks, 19))
        assertEquals("20 de note", ro.plural(R.plurals.count_checks, 20))
        assertEquals("1 mate", en.plural(R.plurals.count_mates, 1))
        assertEquals("3 mates", en.plural(R.plurals.count_mates, 3))
    }

    @Test
    fun amountsInTextFollowTheLanguage() {
        val note = uiText(R.string.scan_note_suggested_tip, MoneyArg(1700, "RON"))
        assertEquals(
            "This bill suggests a 17.00 RON tip. It wasn't added; set your tip on the next screen.",
            en.resolve(note),
        )
        assertTrue(ro.resolve(note), ro.resolve(note).contains("17,00 lei"))
    }

    @Test
    fun defaultTemplatesKeepEveryPlaceholder() {
        assertEquals(UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE, en.defaultMessageTemplate())
        val roTemplate = ro.defaultMessageTemplate()
        listOf("{name}", "{merchant}", "{date}", "{amount}", "{currency}", "{items}", "{link}").forEach {
            assertTrue(it, it in roTemplate)
        }
        // A stored "use the default" follows the language; a custom template doesn't.
        assertEquals(roTemplate, ro.messageTemplate(UserSettingsEntity.DEFAULTS))
        assertEquals(roTemplate, ro.messageTemplate(UserSettingsEntity(messageTemplate = UserSettingsEntity.LEGACY_DEFAULT_MESSAGE_TEMPLATE)))
        assertEquals("Pay {amount}", ro.messageTemplate(UserSettingsEntity(messageTemplate = "Pay {amount}")))
    }

    @Test
    fun romanianPaymentMessage() {
        val date = LocalDate.of(2026, 11, 12).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val request = PaymentRequest("Ana", "Trattoria", date, 5335, "RON", listOf("Pizza"), link = null)
        val message = PaymentMessageBuilder.build(ro.defaultMessageTemplate(), request, ro.paymentMessageStrings(), ZoneOffset.UTC)
        assertTrue(message, message.contains("12 nov. 2026"))
        assertTrue(message, message.contains("53,35 RON"))
        assertTrue(message, !message.contains("{link}") && !message.contains("Revolut"))
        val group = PaymentMessageBuilder.buildGroupMessage("Trattoria", listOf(request), ro.paymentMessageStrings(), "Bianca")
        assertTrue(group, group.contains("• Ana: 53,35 lei"))
    }

    /** Every Romanian string uses only arguments its English original has, so formatting can't break. */
    @Test
    fun translationsUseTheSameArguments() {
        val arg = Regex("%(\\d+)\\$")
        R.string::class.java.fields.forEach { field ->
            val id = field.getInt(null)
            val english = arg.findAll(en.get(id)).map { it.groupValues[1] }.toSet()
            val romanian = arg.findAll(ro.get(id)).map { it.groupValues[1] }.toSet()
            assertTrue("${field.name}: $romanian vs $english", english.containsAll(romanian))
        }
    }
}
