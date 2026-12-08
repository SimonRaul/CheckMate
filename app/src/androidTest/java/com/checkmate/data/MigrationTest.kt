package com.checkmate.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.checkmate.data.db.CheckMateDatabase
import com.checkmate.data.db.MIGRATION_1_2
import com.checkmate.data.repository.AuthRepository
import com.checkmate.domain.auth.AccountForm
import com.checkmate.testing.InMemorySession
import com.checkmate.util.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** v1 (before accounts) → v2: nothing is lost, and the first account claims it all. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), CheckMateDatabase::class.java)

    @Test
    fun migrate1To2KeepsDataAndTheFirstAccountClaimsIt() = runTest {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO user_settings (id, revtag, currency, display_name, default_tip_percent, message_template) VALUES (1, 'raul', 'EUR', 'Bianca', 15.0, 'Pay {amount}: {link}')")
            execSQL("INSERT INTO receipts (id, merchant_name, receipt_date, created_at, currency, subtotal_minor, tip_minor, total_minor) VALUES (1, 'Trattoria', 0, 0, 'RON', 7000, 700, 7700)")
            execSQL("INSERT INTO items (id, receipt_id, name, quantity, unit_price_minor, total_price_minor, position) VALUES (1, 1, 'Pizza', 1, 7000, 7000, 0)")
            execSQL("INSERT INTO contacts (id, name, color_hex, last_used_at) VALUES (1, 'Ana', '#1D6B48', 0)")
            execSQL("INSERT INTO mates (id, receipt_id, contact_id, display_name, is_payer, subtotal_minor, tip_share_minor, amount_owed_minor, is_paid) VALUES (1, 1, 1, 'Ana', 0, 7000, 700, 7700, 0)")
            execSQL("INSERT INTO item_assignments (item_id, mate_id, share_weight) VALUES (1, 1, 1)")
            close()
        }

        // Room checks the migrated schema matches the v2 entities exactly.
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).apply {
            query("SELECT user_id, merchant_name FROM receipts").use {
                assertTrue(it.moveToFirst()); assertTrue(it.isNull(0)); assertEquals("Trattoria", it.getString(1))
            }
            query("SELECT user_id, currency, default_tip_percent, message_template FROM user_settings").use {
                assertTrue(it.moveToFirst()); assertTrue(it.isNull(0))
                assertEquals("EUR", it.getString(1)); assertEquals(15.0, it.getDouble(2), 0.0)
                assertEquals("Pay {amount}: {link}", it.getString(3))
            }
            for (table in listOf("items", "mates", "item_assignments", "contacts")) {
                query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); assertEquals(table, 1, it.getInt(0)) }
            }
            close()
        }

        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), CheckMateDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2).build()
        try {
            val session = InMemorySession()
            AuthRepository(db, db.userDao(), db.settingsDao(), session, Clock.System)
                .register(AccountForm("Bianca", "Sava", "bianca", "b@uni.ro", "secret123", ""))
            val id = session.userId.value!!
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM receipts WHERE user_id = $id").use {
                it.moveToFirst(); assertEquals(1, it.getInt(0))
            }
            assertEquals("EUR", db.settingsDao().get(id)!!.currency)
        } finally {
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(dbName)
        }
    }
}
