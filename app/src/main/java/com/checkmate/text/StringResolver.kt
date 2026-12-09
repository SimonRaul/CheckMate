package com.checkmate.text

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.checkmate.R
import com.checkmate.domain.model.Money
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

/**
 * L10N-1: reads string resources outside composables (ViewModels, the scan parser). Inject it
 * and resolve to a plain String, so UI state stays `String`. In a composable use
 * `stringResource` / `pluralStringResource` (or [asString] for a [UiText]) instead.
 */
interface StringResolver {
    fun get(@StringRes id: Int, vararg args: Any): String

    /** With no [args], [count] fills the `%d` of the chosen quantity string. */
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String

    /** Locale of the resources, for formatting numbers and dates to match the text. */
    val locale: Locale get() = Locale.getDefault()
}

/** Reads the app's resources, so it follows the phone (or per-app) language. Bound in [com.checkmate.di.StringsModule]. */
class AndroidStringResolver @Inject constructor(
    @ApplicationContext private val context: Context,
) : StringResolver {
    // Read context.resources on every call: the language can change while the app runs.
    override fun get(id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.resources.getString(id) else context.resources.getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String =
        if (args.isEmpty()) context.resources.getQuantityString(id, count, count)
        else context.resources.getQuantityString(id, count, *args)

    override val locale: Locale get() = context.resources.configuration.locales[0] ?: Locale.getDefault()
}

/** Turns a [UiText] into the text to show, resolving nested arguments first. */
fun StringResolver.resolve(text: UiText): String = when (text) {
    is UiText.Res -> get(text.id, *resolveArgs(text.args))
    is UiText.Plural -> plural(text.id, text.count, *resolveArgs(text.args))
    is UiText.Joined -> joinList(text.items.map { resolveArg(it).toString() })
}

/** "Ana", "Ana and Bob", "Ana, Bob and Cris" in the app's language (no serial comma). */
fun StringResolver.joinList(items: List<String>): String = when (items.size) {
    0 -> ""
    1 -> items[0]
    else -> get(
        R.string.list_pair,
        items.dropLast(1).reduce { acc, next -> get(R.string.list_separator, acc, next) },
        items.last(),
    )
}

private fun StringResolver.resolveArgs(args: List<Any>): Array<Any> = args.map { resolveArg(it) }.toTypedArray()

private fun StringResolver.resolveArg(arg: Any): Any = when (arg) {
    is UiText -> resolve(arg)
    is MoneyArg -> Money.format(arg.minor, arg.currency, locale)
    else -> arg
}

/** Resolves every value of a map, e.g. field → error message. */
fun <K> StringResolver.resolveValues(texts: Map<K, UiText>): Map<K, String> = texts.mapValues { resolve(it.value) }
