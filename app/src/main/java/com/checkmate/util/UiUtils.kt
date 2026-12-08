package com.checkmate.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Date helpers. Receipt dates are stored as local start-of-day epoch millis. */
object Dates {
    private val DISPLAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    fun format(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DISPLAY.format(Instant.ofEpochMilli(millis).atZone(zone))

    private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    /** "12 Nov" — for "Paid 12 Nov". */
    fun formatShort(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        SHORT.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** Material DatePicker works in UTC midnight millis. */
    fun toPickerMillis(localMillis: Long): Long =
        Instant.ofEpochMilli(localMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromPickerMillis(utcMillis: Long): Long =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** Sharing payment requests through the Android share sheet / clipboard. */
object ShareUtils {
    fun shareText(context: Context, text: String, chooserTitle: String = "Send payment request") {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    fun copy(context: Context, text: String, label: String = "Payment request") {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
