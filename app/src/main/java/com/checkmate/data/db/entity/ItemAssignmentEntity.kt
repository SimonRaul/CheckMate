package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Junction table (M:N) between items and mates.
 * An item shared by several mates has several rows; [shareWeight] allows
 * uneven splits (e.g. weights 2 and 1 = two thirds / one third).
 */
@Entity(
    tableName = "item_assignments",
    primaryKeys = ["item_id", "mate_id"],
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MateEntity::class,
            parentColumns = ["id"],
            childColumns = ["mate_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("mate_id")],
)
data class ItemAssignmentEntity(
    @ColumnInfo(name = "item_id") val itemId: Long,
    @ColumnInfo(name = "mate_id") val mateId: Long,
    @ColumnInfo(name = "share_weight", defaultValue = "1") val shareWeight: Int = 1,
)
