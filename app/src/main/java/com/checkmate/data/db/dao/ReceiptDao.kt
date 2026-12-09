package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Transaction
import com.checkmate.data.db.entity.ReceiptEntity
import com.checkmate.data.db.relation.CurrencyTotal
import com.checkmate.data.db.relation.ReceiptSummary
import com.checkmate.data.db.relation.ReceiptWithDetails
import kotlinx.coroutines.flow.Flow

/** Every query is scoped to one user: a user never sees another user's checks. */
@Dao
interface ReceiptDao {

    @Insert
    suspend fun insert(receipt: ReceiptEntity): Long

    @Update
    suspend fun update(receipt: ReceiptEntity)

    /** History list, newest first, optionally filtered by merchant name. */
    @Query(
        """
        SELECT r.id, r.merchant_name, r.receipt_date, r.currency, r.total_minor,
               SUM(CASE WHEN m.is_payer = 0 THEN 1 ELSE 0 END) AS mate_count,
               SUM(CASE WHEN m.is_payer = 0 AND m.is_paid = 1 THEN 1 ELSE 0 END) AS paid_count,
               SUM(CASE WHEN m.is_payer = 0 AND m.is_paid = 0 THEN m.amount_owed_minor ELSE 0 END) AS outstanding_minor
        FROM receipts r
        LEFT JOIN mates m ON m.receipt_id = r.id
        WHERE r.user_id = :userId AND r.merchant_name LIKE '%' || :query || '%'
        GROUP BY r.id
        ORDER BY r.receipt_date DESC, r.id DESC
        """
    )
    fun observeSummaries(userId: Long, query: String = ""): Flow<List<ReceiptSummary>>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id AND user_id = :userId")
    fun observeById(userId: Long, id: Long): Flow<ReceiptWithDetails?>

    @Transaction
    @Query("SELECT * FROM receipts WHERE id = :id AND user_id = :userId")
    suspend fun getById(userId: Long, id: Long): ReceiptWithDetails?

    @Query("SELECT image_path FROM receipts WHERE id = :id AND user_id = :userId")
    suspend fun getImagePath(userId: Long, id: Long): String?

    /** Cascades to items, mates and item_assignments. */
    @Query("DELETE FROM receipts WHERE id = :id AND user_id = :userId")
    suspend fun deleteById(userId: Long, id: Long): Int

    @Query(
        """
        SELECT r.currency AS currency, SUM(m.amount_owed_minor) AS amount_minor
        FROM mates m JOIN receipts r ON r.id = m.receipt_id
        WHERE r.user_id = :userId AND m.is_payer = 0 AND m.is_paid = 0 AND r.id NOT IN (:excluded)
        GROUP BY r.currency
        HAVING amount_minor > 0
        ORDER BY amount_minor DESC
        """
    )
    fun observeOutstandingByCurrency(userId: Long, excluded: Set<Long> = emptySet()): Flow<List<CurrencyTotal>>
}
