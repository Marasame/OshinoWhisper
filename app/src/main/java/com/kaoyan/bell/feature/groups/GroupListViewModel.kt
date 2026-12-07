package com.kaoyan.bell.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.domain.GroupActivationEvaluator
import com.kaoyan.bell.core.domain.RescheduleUseCase
import com.kaoyan.bell.core.model.GroupWithSlots
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class GroupListViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val evaluator: GroupActivationEvaluator,
    private val rescheduleUseCase: RescheduleUseCase,
) : ViewModel() {

    val groups: StateFlow<List<GroupWithSlots>> = repository.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ids of groups that are currently active (manual or auto-matched). */
    val activeIds: StateFlow<Set<Long>> = groups
        .map { list ->
            evaluator.activeGroups(list.map { it.group }, LocalDate.now())
                .map { it.id }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleManual(groupId: Long, active: Boolean) {
        viewModelScope.launch {
            repository.setManualActive(groupId, active)
            rescheduleUseCase.reschedule()
        }
    }

    fun deleteGroup(groupId: Long) {
        viewModelScope.launch {
            repository.deleteGroup(groupId)
            rescheduleUseCase.reschedule()
        }
    }
}
