package com.checkmate.data.db.relation

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.data.db.entity.ReceiptEntity

/** An item plus who it is assigned to (and with what weight). */
data class ItemWithAssignments(
    @Embedded val item: ItemEntity,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val assignments: List<ItemAssignmentEntity>,
)

/** A full receipt: header, items (with assignments) and mates. Loaded in one @Transaction. */
data class ReceiptWithDetails(
    @Embedded val receipt: ReceiptEntity,
    @Relation(entity = ItemEntity::class, parentColumn = "id", entityColumn = "receipt_id")
    val items: List<ItemWithAssignments>,
    @Relation(parentColumn = "id", entityColumn = "receipt_id")
    val mates: List<MateEntity>,
)

/** One row of the History list (Home screen). Counts exclude the payer. */
data class ReceiptSummary(
    val id: Long,
    @ColumnInfo(name = "merchant_name") val merchantName: String,
    @ColumnInfo(name = "receipt_date") val receiptDate: Long,
    val currency: String,
    @ColumnInfo(name = "total_minor") val totalMinor: Long,
    @ColumnInfo(name = "mate_count") val mateCount: Int,
    @ColumnInfo(name = "paid_count") val paidCount: Int,
    @ColumnInfo(name = "outstanding_minor") val outstandingMinor: Long,
)

/** Money still owed to the user, grouped by currency (Home banner). */
data class CurrencyTotal(
    val currency: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
)
