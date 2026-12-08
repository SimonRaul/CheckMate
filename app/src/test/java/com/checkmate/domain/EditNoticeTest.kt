package com.checkmate.domain

import com.checkmate.R
import com.checkmate.testing.FakeStringResolver
import com.checkmate.text.UiText
import com.checkmate.text.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditNoticeTest {
    private fun possessive(name: String) = UiText.Res(R.string.edit_notice_possessive, listOf(name))

    @Test
    fun namesWhoWereMarkedUnpaid() {
        assertNull(EditNotice.markedUnpaid(emptyList()))
        assertEquals(
            UiText.Plural(
                R.plurals.edit_notice_marked_unpaid, 1,
                listOf(UiText.Joined(listOf(possessive("Ana"))), UiText.Joined(listOf("Ana"))),
            ),
            EditNotice.markedUnpaid(listOf("Ana")),
        )
        assertEquals(
            UiText.Plural(
                R.plurals.edit_notice_marked_unpaid, 3,
                listOf(
                    UiText.Joined(listOf(possessive("Ana"), possessive("Bob"), possessive("Cris"))),
                    UiText.Joined(listOf("Ana", "Bob", "Cris")),
                ),
            ),
            EditNotice.markedUnpaid(listOf("Ana", "Bob", "Cris")),
        )
    }

    /** The same resources as values/ and values-ro/, to check how the pieces fit together. */
    private fun resolver(romanian: Boolean) = FakeStringResolver(
        strings = mapOf(
            R.string.list_separator to "%1\$s, %2\$s",
            R.string.list_pair to if (romanian) "%1\$s și %2\$s" else "%1\$s and %2\$s",
            R.string.edit_notice_possessive to if (romanian) "%1\$s" else "%1\$s's",
        ),
        plurals = mapOf(
            R.plurals.edit_notice_marked_unpaid to { n ->
                when {
                    romanian && n == 1 -> "Suma datorată de %2\$s s-a schimbat, așa că a fost marcată ca neplătită."
                    romanian -> "Sumele datorate de %2\$s s-au schimbat, așa că au fost marcate ca neplătite."
                    n == 1 -> "%1\$s share changed, so %2\$s is marked unpaid."
                    else -> "%1\$s shares changed, so they're marked unpaid."
                }
            },
        ),
    )

    @Test
    fun englishWording() {
        val en = resolver(romanian = false)
        fun text(vararg names: String) = en.resolve(EditNotice.markedUnpaid(names.toList())!!)
        assertEquals("Ana's share changed, so Ana is marked unpaid.", text("Ana"))
        assertEquals("Ana's and Bob's shares changed, so they're marked unpaid.", text("Ana", "Bob"))
        assertEquals("Ana's, Bob's and Cris's shares changed, so they're marked unpaid.", text("Ana", "Bob", "Cris"))
    }

    @Test
    fun romanianWordingAvoidsThePossessive() {
        val ro = resolver(romanian = true)
        fun text(vararg names: String) = ro.resolve(EditNotice.markedUnpaid(names.toList())!!)
        assertEquals("Suma datorată de Ana s-a schimbat, așa că a fost marcată ca neplătită.", text("Ana"))
        assertEquals(
            "Sumele datorate de Ana, Bob și Cris s-au schimbat, așa că au fost marcate ca neplătite.",
            text("Ana", "Bob", "Cris"),
        )
    }
}
