package com.kaoyan.bell.feature.groups

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.domain.BellTemplate
import com.kaoyan.bell.core.domain.RescheduleUseCase
import com.kaoyan.bell.core.model.BellGroup
import com.kaoyan.bell.core.model.BellSlot
import com.kaoyan.bell.core.model.SelectionMode
import com.kaoyan.bell.core.model.StopMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GroupEditViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val rescheduleUseCase: RescheduleUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    data class UiState(
        val loaded: Boolean = false,
        val group: BellGroup = BellGroup(name = ""),
        val slots: List<BellSlot> = emptyList(),
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val groupId: Long =
        savedStateHandle.get<String>("groupId")?.toLongOrNull() ?: 0L

    init {
        if (groupId != 0L) {
            viewModelScope.launch {
                repository.getGroup(groupId)?.let { gw ->
                    _uiState.value = UiState(loaded = true, group = gw.group, slots = gw.slots)
                }
            }
        } else {
            _uiState.value = UiState(loaded = true)
        }
    }

    fun setGroupName(name: String) = _uiState.update { it.copy(group = it.group.copy(name = name)) }

    fun setSelectionMode(mode: SelectionMode) =
        _uiState.update { it.copy(group = it.group.copy(selectionMode = mode)) }

    fun setWeekday(bit: Int, checked: Boolean) = _uiState.update { st ->
        val weekdays = if (checked) st.group.weekdays or bit else st.group.weekdays and bit.inv()
        st.copy(group = st.group.copy(weekdays = weekdays))
    }

    fun setDateRange(startEpochDay: Long?, endEpochDay: Long?) = _uiState.update { st ->
        st.copy(group = st.group.copy(startEpochDay = startEpochDay, endEpochDay = endEpochDay))
    }

    fun setStopMode(mode: StopMode) = _uiState.update { it.copy(group = it.group.copy(stopMode = mode)) }

    fun setDuration(seconds: Int) =
        _uiState.update { it.copy(group = it.group.copy(autoDurationSeconds = seconds)) }

    fun setDefault(value: Boolean) = _uiState.update { it.copy(group = it.group.copy(isDefault = value)) }

    fun setManualActive(value: Boolean) =
        _uiState.update { it.copy(group = it.group.copy(isManualActive = value)) }

    fun addSlot(timeMinutes: Int) = _uiState.update { st ->
        val slot = BellSlot(groupId = st.group.id, label = "", timeMinutes = timeMinutes)
        st.copy(slots = st.slots + slot)
    }

    /** Replaces all slots with a preset template's labelled schedule. */
    fun applyTemplate(template: BellTemplate) = _uiState.update { st ->
        st.copy(
            slots = template.buildSlots().map { (label, minutes) ->
                BellSlot(groupId = st.group.id, label = label, timeMinutes = minutes)
            },
        )
    }

    fun updateSlot(index: Int, slot: BellSlot) = _uiState.update { st ->
        val updated = st.slots.toMutableList()
        if (index in updated.indices) updated[index] = slot
        st.copy(slots = updated)
    }

    fun removeSlot(index: Int) = _uiState.update { st ->
        st.copy(slots = st.slots.filterIndexed { i, _ -> i != index })
    }

    /**
     * Patches only the resolved display name of a slot's ringtone.
     *
     * Name resolution runs off the main thread, so its result can land after the user has
     * edited something else on the same card. Re-reading the current slot here — rather
     * than writing back a snapshot captured before the lookup — keeps that concurrent edit
     * from being clobbered.
     */
    fun setRingtoneName(index: Int, name: String) = _uiState.update { st ->
        val current = st.slots.getOrNull(index) ?: return@update st
        val updated = st.slots.toMutableList()
        updated[index] = current.copy(ringtoneName = name)
        st.copy(slots = updated)
    }

    /** Moves a slot from [from] to [to]; persisted on save (slots are saved in list order). */
    fun moveSlot(from: Int, to: Int) = _uiState.update { st ->
        if (from == to || from !in st.slots.indices || to !in st.slots.indices) {
            st
        } else {
            val updated = st.slots.toMutableList()
            val item = updated.removeAt(from)
            updated.add(to, item)
            st.copy(slots = updated)
        }
    }

    fun save(onSaved: () -> Unit) {
        viewModelScope.launch {
            val st = _uiState.value
            repository.saveGroup(st.group, st.slots)
            rescheduleUseCase.reschedule()
            onSaved()
        }
    }
}
