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
    /** Thousandths: 1000 = 1, 352 = 0.352 (FIX-6). */
    @ColumnInfo(name = "quantity_milli", defaultValue = "1000") val quantityMilli: Int = 1000,
    @ColumnInfo(name = "unit_price_minor") val unitPriceMinor: Long,
    /** Line total as printed (or qty × unit). This is what gets split. */
    @ColumnInfo(name = "total_price_minor") val totalPriceMinor: Long,
    /** Display order on the receipt. */
    val position: Int,
)
