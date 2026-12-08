package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import com.checkmate.data.db.entity.ItemAssignmentEntity
import com.checkmate.data.db.entity.ItemEntity

@Dao
interface ItemDao {
    @Insert
    suspend fun insertAll(items: List<ItemEntity>): List<Long>

    @Insert
    suspend fun insertAssignments(assignments: List<ItemAssignmentEntity>)
}
