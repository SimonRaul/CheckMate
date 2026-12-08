package com.checkmate.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.checkmate.data.db.dao.ContactDao
import com.checkmate.data.db.dao.ItemDao
import com.checkmate.data.db.dao.MateDao
import com.checkmate.data.db.dao.ReceiptDao
import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.entity.UserSettingsEntity

/**
 * Local SQLite database (Room). Schema JSON is exported to app/schemas/ on every build.
 *
 * receipts 1──* items 1──* item_assignments *──1 mates *──1 receipts
 * contacts 1──* mates (optional), user_settings = single row
 */
@Database(
    entities = [
        ReceiptEntity::class,
        ItemEntity::class,
        MateEntity::class,
        ItemAssignmentEntity::class,
        ContactEntity::class,
        UserSettingsEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class CheckMateDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao
    abstract fun itemDao(): ItemDao
    abstract fun mateDao(): MateDao
    abstract fun contactDao(): ContactDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        const val NAME = "checkmate.db"

        /** Builds the on-disk database, or an in-memory one for tests. */
        fun create(context: Context, inMemory: Boolean = false): CheckMateDatabase {
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, CheckMateDatabase::class.java)
            } else {
                Room.databaseBuilder(context, CheckMateDatabase::class.java, NAME)
            }
            return builder.addCallback(Callbacks).build()
        }
    }

    private object Callbacks : Callback() {
        /** Seed the single user_settings row with defaults on first creation. */
        override fun onCreate(db: SupportSQLiteDatabase) {
            val d = UserSettingsEntity.DEFAULTS
            val values = ContentValues().apply {
                put("id", d.id)
                put("revtag", d.revtag)
                put("currency", d.currency)
                put("display_name", d.displayName)
                put("default_tip_percent", d.defaultTipPercent)
                put("message_template", d.messageTemplate)
            }
            db.insert("user_settings", SQLiteDatabase.CONFLICT_IGNORE, values)
        }

        /** Make sure ON DELETE CASCADE / SET NULL are enforced. */
        override fun onOpen(db: SupportSQLiteDatabase) {
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }
}
