package com.checkmate.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.checkmate.data.db.dao.ContactDao
import com.checkmate.data.db.dao.ItemDao
import com.checkmate.data.db.dao.MateDao
import com.checkmate.data.db.dao.ReceiptDao
import com.checkmate.data.db.dao.SettingsDao
import com.checkmate.data.db.dao.UserDao
import com.checkmate.data.db.entity.ContactEntity
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity
import com.checkmate.data.db.entity.MateEntity
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.entity.UserEntity
import com.checkmate.data.db.entity.UserSettingsEntity

/**
 * Local SQLite database (Room). Schema JSON is exported to app/schemas/ on every build.
 *
 * receipts 1──* items 1──* item_assignments *──1 mates *──1 receipts
 * users 1──* receipts, contacts, user_settings (each user sees only their own data)
 * contacts 1──* mates (optional)
 */
@Database(
    entities = [
        UserEntity::class,
        ReceiptEntity::class,
        ItemEntity::class,
        MateEntity::class,
        ItemAssignmentEntity::class,
        ContactEntity::class,
        UserSettingsEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class CheckMateDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao
    abstract fun itemDao(): ItemDao
    abstract fun mateDao(): MateDao
    abstract fun contactDao(): ContactDao
    abstract fun settingsDao(): SettingsDao
    abstract fun userDao(): UserDao

    companion object {
        const val NAME = "checkmate.db"

        /** Builds the on-disk database, or an in-memory one for tests. */
        fun create(context: Context, inMemory: Boolean = false): CheckMateDatabase {
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, CheckMateDatabase::class.java)
            } else {
                Room.databaseBuilder(context, CheckMateDatabase::class.java, NAME)
            }
            return builder.addMigrations(*ALL_MIGRATIONS).addCallback(Callbacks).build()
        }
    }

    private object Callbacks : Callback() {
        /** Make sure ON DELETE CASCADE / SET NULL are enforced. */
        override fun onOpen(db: SupportSQLiteDatabase) {
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }
}
