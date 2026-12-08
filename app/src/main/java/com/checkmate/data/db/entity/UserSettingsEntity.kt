package com.checkmate.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Single-row table (id is always [SINGLETON_ID]) holding the user's preferences,
 * including the Revolut username and currency used to build payment links.
 */
@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    /** Revolut username without the leading '@'. Empty until the user sets it. */
    val revtag: String = "",
    /** ISO-4217 code used for new receipts and payment links. */
    val currency: String = "RON",
    @ColumnInfo(name = "display_name") val displayName: String = "",
    @ColumnInfo(name = "default_tip_percent") val defaultTipPercent: Double = 10.0,
    @ColumnInfo(name = "message_template") val messageTemplate: String = DEFAULT_MESSAGE_TEMPLATE,
) {
    companion object {
        const val SINGLETON_ID = 1

        /** Placeholders: {name} {merchant} {date} {amount} {currency} {items} {link} */
        const val DEFAULT_MESSAGE_TEMPLATE =
            "Hey {name}! 🧾 Your share from {merchant} ({date}) is {amount} {currency} " +
                "({items}). Tap to pay me on Revolut: {link}\n— sent with CheckMate"

        val DEFAULTS = UserSettingsEntity()
    }
}
