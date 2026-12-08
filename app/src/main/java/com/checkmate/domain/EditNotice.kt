package com.checkmate.domain

/** FEAT-1: tells the user whose paid status an edit reset. */
object EditNotice {
    /** "Ana's share changed, so Ana is marked unpaid." Null when nobody was reset. */
    fun markedUnpaid(names: List<String>): String? = when (names.size) {
        0 -> null
        1 -> "${names[0]}'s share changed, so ${names[0]} is marked unpaid."
        else -> names.dropLast(1).joinToString(", ") { "$it's" } + " and ${names.last()}'s shares changed, " +
            "so they're marked unpaid."
    }
}
