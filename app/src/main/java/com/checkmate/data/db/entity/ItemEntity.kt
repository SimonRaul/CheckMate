package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A purchased line on a receipt. Deleted together with its receipt. */
@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receipt_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("receipt_id")],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "receipt_id") val receiptId: Long,
    val name: String,
    @ColumnInfo(defaultValue = "1") val quantity: Int = 1,
    @ColumnInfo(name = "unit_price_minor") val unitPriceMinor: Long,
    /** Line total (qty × unit, or as printed). This is what gets split. */
    @ColumnInfo(name = "total_price_minor") val totalPriceMinor: Long,
    /** Display order on the receipt. */
    val position: Int,
)
