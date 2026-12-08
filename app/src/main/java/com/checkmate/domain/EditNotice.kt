package com.checkmate.domain

import com.checkmate.R
import com.checkmate.text.UiText

/**
 * FEAT-1: tells the user whose paid status an edit reset.
 *
 * L10N-1: English says "Ana's share changed, so Ana is marked unpaid." Romanian has no "'s" and
 * its participles agree with the subject, so it talks about "suma datorată de Ana" instead.
 * The plural resource gets both forms: %1$s = possessives ("Ana's and Bob's"),
 * %2$s = plain names ("Ana și Bob"); each language uses the one it needs.
 */
object EditNotice {
    /** Null when nobody was reset. */
    fun markedUnpaid(names: List<String>): UiText? {
        if (names.isEmpty()) return null
        val possessives = UiText.Joined(names.map { UiText.Res(R.string.edit_notice_possessive, listOf(it)) })
        return UiText.Plural(R.plurals.edit_notice_marked_unpaid, names.size, listOf(possessives, UiText.Joined(names)))
    }
}
