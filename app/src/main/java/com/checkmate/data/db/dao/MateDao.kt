package com.checkmate.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.checkmate.data.db.entity.MateEntity

@Dao
interface MateDao {
    @Insert
    suspend fun insertAll(mates: List<MateEntity>): List<Long>

    @Query("UPDATE mates SET contact_id = :contactId WHERE id = :mateId")
    suspend fun setContact(mateId: Long, contactId: Long?)

    @Query("UPDATE mates SET is_paid = :paid, paid_at = :paidAt WHERE id = :mateId")
    suspend fun setPaid(mateId: Long, paid: Boolean, paidAt: Long?)
}
