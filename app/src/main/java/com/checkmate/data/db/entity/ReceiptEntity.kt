package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One scanned (or manually entered) bill, owned by one user.
 * All money columns are Long minor units (bani/cents) — never floating point.
 */
@Entity(
    tableName = "receipts",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("receipt_date"), Index("user_id")],
)
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Owner. NULL only for checks created before accounts existed (claimed by the first account). */
    @ColumnInfo(name = "user_id") val userId: Long? = null,
    @ColumnInfo(name = "merchant_name") val merchantName: String,
    /** Date printed on the bill, epoch millis. */
    @ColumnInfo(name = "receipt_date") val receiptDate: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** ISO-4217 code, e.g. "RON". */
    val currency: String,
    @ColumnInfo(name = "subtotal_minor") val subtotalMinor: Long,
    @ColumnInfo(name = "tip_minor", defaultValue = "0") val tipMinor: Long = 0,
    /** Set when the tip was chosen as a percentage; null for a fixed tip. */
    @ColumnInfo(name = "tip_percent") val tipPercent: Double? = null,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    /** Absolute path of the compressed photo in app-private storage. */
    @ColumnInfo(name = "image_path") val imagePath: String? = null,
    /** Raw Gemini JSON response, kept for debugging/re-parsing. */
    @ColumnInfo(name = "ocr_raw_json") val ocrRawJson: String? = null,
    val note: String? = null,
)
