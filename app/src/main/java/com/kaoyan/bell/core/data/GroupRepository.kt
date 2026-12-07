package com.kaoyan.bell.core.data

import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.BellSlot
import com.kaoyan.bell.core.model.GroupWithSlots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

interface GroupRepository {
    fun observeGroups(): Flow<List<GroupWithSlots>>
    fun observeGroup(id: Long): Flow<GroupWithSlots?>
    suspend fun getGroup(id: Long): GroupWithSlots?
    suspend fun getSlot(slotId: Long): BellSlot?
    suspend fun getGroupsSnapshot(): List<GroupWithSlots>
    /** Inserts or updates a group and fully replaces its slots. Returns the group id. */
    suspend fun saveGroup(group: BellGroup, slots: List<BellSlot>): Long
    suspend fun deleteGroup(id: Long)
    suspend fun setManualActive(id: Long, active: Boolean)
}

@Singleton
class GroupRepositoryImpl @Inject constructor(
    private val groupDao: BellGroupDao,
    private val slotDao: BellSlotDao,
) : GroupRepository {

    override fun observeGroups(): Flow<List<GroupWithSlots>> = groupDao.observeAllWithSlots()

    override fun observeGroup(id: Long): Flow<GroupWithSlots?> = groupDao.observeByIdWithSlots(id)

    override suspend fun getGroup(id: Long): GroupWithSlots? =
        groupDao.observeByIdWithSlots(id).first()

    override suspend fun getGroupsSnapshot(): List<GroupWithSlots> =
        groupDao.observeAllWithSlots().first()

    override suspend fun getSlot(slotId: Long): BellSlot? = slotDao.getById(slotId)

    override suspend fun saveGroup(group: BellGroup, slots: List<BellSlot>): Long {
        val groupId = if (group.id == 0L) {
            groupDao.insert(group)
        } else {
            groupDao.update(group)
            group.id
        }
        slotDao.deleteByGroup(groupId)
        slots.forEachIndexed { index, slot ->
            slotDao.insert(slot.copy(groupId = groupId, sortOrder = index))
        }
        return groupId
    }

    override suspend fun deleteGroup(id: Long) {
        groupDao.getById(id)?.let { groupDao.delete(it) } // Slots removed via CASCADE.
    }

    override suspend fun setManualActive(id: Long, active: Boolean) =
        groupDao.setManualActive(id, active)
}
