package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A saved friend of one user, re-used across that user's checks. */
@Entity(
    tableName = "contacts",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("user_id"),
        // A user can't save two friends with the same name (case-insensitive via NOCASE).
        Index(value = ["user_id", "name"], unique = true),
    ],
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "user_id") val userId: Long? = null,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val phone: String? = null,
    /** Avatar colour, e.g. "#1D6B48". */
    @ColumnInfo(name = "color_hex") val colorHex: String,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
)
