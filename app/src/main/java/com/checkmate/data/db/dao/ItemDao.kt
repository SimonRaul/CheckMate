package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity

@Dao
interface ItemDao {
    @Insert
    suspend fun insertAll(items: List<ItemEntity>): List<Long>

    @Insert
    suspend fun insertAssignments(assignments: List<ItemAssignmentEntity>)

    /** FEAT-1: editing replaces the items; their assignments go with them (cascade). */
    @Query("DELETE FROM items WHERE receipt_id = :receiptId")
    suspend fun deleteForReceipt(receiptId: Long)
}
