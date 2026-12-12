package com.checkmate.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.checkmate.R
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date helpers. Receipt dates are stored as local start-of-day epoch millis.
 * Month names follow the locale (L10N-1): "12 Nov 2026" in English, "12 nov. 2026" in Romanian.
 */
object Dates {
    /** "12 Nov 2026" / "12 nov. 2026" */
    fun format(millis: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(Instant.ofEpochMilli(millis).atZone(zone))

    /** "12 Nov" / "12 nov." — for "Paid 12 Nov". */
    fun formatShort(millis: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("d MMM", locale).format(Instant.ofEpochMilli(millis).atZone(zone))

    /** Material DatePicker works in UTC midnight millis. */
    fun toPickerMillis(localMillis: Long): Long =
        Instant.ofEpochMilli(localMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromPickerMillis(utcMillis: Long): Long =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** ENH-04: A receipt cannot have a future calendar date. */
    fun isReceiptDateValid(
        millis: Long,
        nowMillis: Long = Clock.System.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val receiptDate = Instant.ofEpochMilli(millis)
            .atZone(zone)
            .toLocalDate()

        val today = Instant.ofEpochMilli(nowMillis)
            .atZone(zone)
            .toLocalDate()

        return !receiptDate.isAfter(today)
    }
}

/** Sharing payment requests through the Android share sheet / clipboard. */
object ShareUtils {
    fun shareText(context: Context, text: String, chooserTitle: String = context.getString(R.string.share_chooser_title)) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    fun copy(context: Context, text: String, label: String = context.getString(R.string.share_clip_label)) {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
