package com.checkmate.testing

import com.checkmate.text.StringResolver
import java.util.Locale

/**
 * JVM stand-in for the app's resources: [strings] maps a string id to its format, [plurals]
 * maps a plurals id to (count → format). Unknown ids resolve to "#<id>(args)" so a test can
 * still see what was asked for.
 */
class FakeStringResolver(
    private val strings: Map<Int, String> = emptyMap(),
    private val plurals: Map<Int, (Int) -> String> = emptyMap(),
    override val locale: Locale = Locale.US,
) : StringResolver {
    override fun get(id: Int, vararg args: Any): String =
        strings[id]?.let { String.format(locale, it, *args) } ?: "#$id${args.toList()}"

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val format = plurals[id]?.invoke(count) ?: return "#$id($count)${args.toList()}"
        return if (args.isEmpty()) String.format(locale, format, count) else String.format(locale, format, *args)
    }
}
