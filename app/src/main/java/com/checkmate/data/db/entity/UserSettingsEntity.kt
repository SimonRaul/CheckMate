package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row of preferences per user (currency, default tip, message template).
 * The Revtag lives on [UserEntity.revtag].
 */
@Entity(
    tableName = "user_settings",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["user_id"], unique = true)],
)
data class UserSettingsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** NULL only for the settings row created before accounts existed. */
    @ColumnInfo(name = "user_id") val userId: Long? = null,
    /** ISO-4217 code used for new receipts. */
    val currency: String = "RON",
    @ColumnInfo(name = "default_tip_percent") val defaultTipPercent: Double = 10.0,
    @ColumnInfo(name = "message_template") val messageTemplate: String = DEFAULT_MESSAGE_TEMPLATE,
) {
    companion object {
        /** Placeholders: {name} {merchant} {date} {amount} {currency} {items} {link} */
        const val DEFAULT_MESSAGE_TEMPLATE =
            "Hey {name}! 🧾 Your share from {merchant} ({date}) is {amount} {currency} " +
                "({items}). Tap to pay me on Revolut: {link}\n— sent with CheckMate"

        val DEFAULTS = UserSettingsEntity()
    }
}
