package com.checkmate.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: local accounts (AUTH-1).
 *
 * - adds `users`
 * - receipts / contacts get a nullable `user_id` FK (existing rows stay NULL until the
 *   first account registered on the phone claims them, see AuthRepository.register)
 * - contacts: a name is unique per user instead of globally
 * - user_settings becomes one row per user; `revtag` moves to users, `display_name`
 *   is replaced by the account's first name
 *
 * Foreign keys are not enforced while Room migrates, so tables can be rebuilt safely.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`first_name` TEXT NOT NULL, `last_name` TEXT NOT NULL, `username` TEXT NOT NULL COLLATE NOCASE, " +
                "`email` TEXT NOT NULL COLLATE NOCASE, `password_hash` TEXT NOT NULL, `password_salt` TEXT NOT NULL, " +
                "`revtag` TEXT, `created_at` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_email` ON `users` (`email`)")

        // receipts: owner column
        db.execSQL(
            "ALTER TABLE `receipts` ADD COLUMN `user_id` INTEGER " +
                "REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_receipts_user_id` ON `receipts` (`user_id`)")

        // contacts: owner column, name unique per user
        db.execSQL(
            "ALTER TABLE `contacts` ADD COLUMN `user_id` INTEGER " +
                "REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE",
        )
        db.execSQL("DROP INDEX IF EXISTS `index_contacts_name`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_contacts_user_id` ON `contacts` (`user_id`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_contacts_user_id_name` ON `contacts` (`user_id`, `name`)")

        // user_settings: rebuilt as one row per user, keeping the old preferences
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_settings_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`user_id` INTEGER, `currency` TEXT NOT NULL, `default_tip_percent` REAL NOT NULL, " +
                "`message_template` TEXT NOT NULL, FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `user_settings_new` (`id`, `user_id`, `currency`, `default_tip_percent`, `message_template`) " +
                "SELECT `id`, NULL, `currency`, `default_tip_percent`, `message_template` FROM `user_settings`",
        )
        db.execSQL("DROP TABLE `user_settings`")
        db.execSQL("ALTER TABLE `user_settings_new` RENAME TO `user_settings`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_user_settings_user_id` ON `user_settings` (`user_id`)")
    }
}

/**
 * v2 → v3: decimal quantities (FIX-6). `quantity` (whole units) becomes `quantity_milli`
 * (thousandths: 1000 = 1), so weighed items like 0.352 kg can be stored exactly.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `items` ADD COLUMN `quantity_milli` INTEGER NOT NULL DEFAULT 1000")
        db.execSQL("UPDATE `items` SET `quantity_milli` = `quantity` * 1000")
        db.execSQL("ALTER TABLE `items` DROP COLUMN `quantity`")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
