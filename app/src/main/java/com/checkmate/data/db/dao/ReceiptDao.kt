package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.data.db.relation.ReceiptWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {

    @Insert
    suspend fun insert(receipt: ReceiptEntity): Long

    /** History list, newest first, optionally filtered by merchant name. */
    @Query(
        """
        SELECT r.id, r.merchant_name, r.receipt_date, r.currency, r.total_minor,
               SUM(CASE WHEN m.is_payer = 0 THEN 1 ELSE 0 END) AS mate_count,
               SUM(CASE WHEN m.is_payer = 0 AND m.is_paid = 1 THEN 1 ELSE 0 END) AS paid_count,
               SUM(CASE WHEN m.is_payer = 0 AND m.is_paid = 0 THEN m.amount_owed_minor ELSE 0 END) AS outstanding_minor
        FROM receipts r
        LEFT JOIN mates m ON m.receipt_id = r.id
        WHERE r.merchant_name LIKE '%' || :query || '%'
        GROUP BY r.id
        ORDER BY r.receipt_date DESC, r.id DESC
        """
    )
    fun observeSummaries(query: String = ""): Flow<List<ReceiptSummary>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id")
    fun observeById(id: Long): Flow<ReceiptWithDetails?>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun getById(id: Long): ReceiptWithDetails?

    @Query("SELECT image_path FROM receipts WHERE id = :id")
    suspend fun getImagePath(id: Long): String?

    /** Cascades to items, mates and item_assignments. */
    @Query("DELETE FROM receipts WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query(
        """
        SELECT r.currency AS currency, SUM(m.amount_owed_minor) AS amount_minor
        FROM mates m JOIN receipts r ON r.id = m.receipt_id
        WHERE m.is_payer = 0 AND m.is_paid = 0
        GROUP BY r.currency
        HAVING amount_minor > 0
        ORDER BY amount_minor DESC
        """
    )
    fun observeOutstandingByCurrency(): Flow<List<CurrencyTotal>>
}
