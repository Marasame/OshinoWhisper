package com.kaoyan.bell.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.kaoyan.bell.core.model.BellSlot

@Dao
interface BellSlotDao {

    @Query("SELECT * FROM bell_slot WHERE groupId = :groupId ORDER BY sortOrder, timeMinutes")
    suspend fun getByGroup(groupId: Long): List<BellSlot>

    @Query("SELECT * FROM bell_slot WHERE id = :id")
    suspend fun getById(id: Long): BellSlot?

    @Query("DELETE FROM bell_slot WHERE groupId = :groupId")
    suspend fun deleteByGroup(groupId: Long)

    @Insert
    suspend fun insert(slot: BellSlot): Long

    @Update
    suspend fun update(slot: BellSlot)
}
