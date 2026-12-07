package com.kaoyan.bell.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.GroupWithSlots
import kotlinx.coroutines.flow.Flow

@Dao
interface BellGroupDao {

    @Transaction
    @Query("SELECT * FROM bell_group ORDER BY orderIndex")
    fun observeAllWithSlots(): Flow<List<GroupWithSlots>>

    @Transaction
    @Query("SELECT * FROM bell_group WHERE id = :id")
    fun observeByIdWithSlots(id: Long): Flow<GroupWithSlots?>

    @Query("SELECT * FROM bell_group WHERE id = :id")
    suspend fun getById(id: Long): BellGroup?

    @Query("SELECT * FROM bell_group WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): BellGroup?

    @Insert
    suspend fun insert(group: BellGroup): Long

    @Update
    suspend fun update(group: BellGroup)

    @Delete
    suspend fun delete(group: BellGroup)

    @Query("UPDATE bell_group SET isManualActive = :active WHERE id = :id")
    suspend fun setManualActive(id: Long, active: Boolean)
}
