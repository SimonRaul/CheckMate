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
    /**
     * The user's own template, or [USE_DEFAULT_TEMPLATE] for the default in the app's language
     * (resource `default_message_template`, L10N-1). Placeholders:
     * {name} {merchant} {date} {amount} {currency} {items} {link}
     */
    @ColumnInfo(name = "message_template") val messageTemplate: String = USE_DEFAULT_TEMPLATE,
) {
    /** True when the message should use the default template for the current language. */
    val usesDefaultTemplate: Boolean get() = isDefaultTemplate(messageTemplate)

    companion object {
        /** Stored value meaning "the default template, in whatever language the app is in". */
        const val USE_DEFAULT_TEMPLATE = ""

        /**
         * The English default that was written into every settings row before L10N-1. A row that
         * still holds it exactly is treated as [USE_DEFAULT_TEMPLATE]. Data for that check only:
         * the text shown to users comes from `R.string.default_message_template`.
         */
        const val LEGACY_DEFAULT_MESSAGE_TEMPLATE =
            "Hey {name}! 🧾 Your share from {merchant} ({date}) is {amount} {currency} " +
                "({items}). Tap to pay me on Revolut: {link}\n— sent with CheckMate"

        fun isDefaultTemplate(template: String): Boolean =
            template.isBlank() || template == LEGACY_DEFAULT_MESSAGE_TEMPLATE

        val DEFAULTS = UserSettingsEntity()
    }
}
