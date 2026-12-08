package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A participant in one receipt, with their computed share.
 * The name is copied from the contact so history survives deleting the contact.
 */
@Entity(
    tableName = "mates",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receipt_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("receipt_id"),
        Index("contact_id"),
        Index(value = ["receipt_id", "display_name"], unique = true),
    ],
)
data class MateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "receipt_id") val receiptId: Long,
    @ColumnInfo(name = "contact_id") val contactId: Long? = null,
    @ColumnInfo(name = "display_name") val displayName: String,
    /** The app user who paid the bill: owes nothing, gets no payment link. */
    @ColumnInfo(name = "is_payer", defaultValue = "0") val isPayer: Boolean = false,
    @ColumnInfo(name = "subtotal_minor") val subtotalMinor: Long,
    @ColumnInfo(name = "tip_share_minor") val tipShareMinor: Long,
    @ColumnInfo(name = "amount_owed_minor") val amountOwedMinor: Long,
    @ColumnInfo(name = "is_paid", defaultValue = "0") val isPaid: Boolean = false,
    @ColumnInfo(name = "paid_at") val paidAt: Long? = null,
)
