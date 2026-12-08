package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A saved friend that can be re-used across receipts (quick-add chips). */
@Entity(
    tableName = "contacts",
    indices = [Index(value = ["name"], unique = true)],
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Case-insensitive unique: "Ana" and "ana" are the same contact. */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val phone: String? = null,
    /** Avatar colour, e.g. "#0F766E". */
    @ColumnInfo(name = "color_hex") val colorHex: String,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
)
