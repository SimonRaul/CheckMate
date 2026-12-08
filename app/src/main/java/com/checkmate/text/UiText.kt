package com.checkmate.text

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * L10N-1: user-facing text described as data (a string resource plus its arguments), for code
 * that can't read resources itself: domain and data classes that run in JVM unit tests.
 * Resolve it with [StringResolver.resolve] in a ViewModel, or [asString] in a composable.
 *
 * Arguments may be plain values (String, Int, …), nested [UiText] or [MoneyArg]; nested ones
 * are resolved first, so a sentence can embed a localized list or amount.
 */
sealed interface UiText {
    /** A `<string>` resource; [args] fill its `%1$s`, `%2$s`, … */
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    /** A `<plurals>` resource picked by [count]. With no [args], [count] itself fills `%d`. */
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : UiText

    /** "Ana, Bob and Cris" / "Ana, Bob și Cris": [items] (Strings or UiTexts) joined in the app's language. */
    data class Joined(val items: List<Any>) : UiText
}

/** An amount used as an argument; formatted for the locale when resolved ("53,35 lei", "53.35 RON"). */
data class MoneyArg(val minor: Long, val currency: String)

/** Shorthand for [UiText.Res]: `uiText(R.string.friend_deleted, name)`. */
fun uiText(@StringRes id: Int, vararg args: Any): UiText = UiText.Res(id, args.toList())

/** Shorthand for [UiText.Plural]: `uiPlural(R.plurals.count_mates, n)`. */
fun uiPlural(@PluralsRes id: Int, count: Int, vararg args: Any): UiText = UiText.Plural(id, count, args.toList())
