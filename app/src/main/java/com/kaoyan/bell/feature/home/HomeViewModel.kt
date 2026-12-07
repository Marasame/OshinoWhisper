package com.kaoyan.bell.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.domain.GroupActivationEvaluator
import com.kaoyan.bell.core.keepalive.AlarmReadinessChecker
import com.kaoyan.bell.core.model.GroupWithSlots
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val evaluator: GroupActivationEvaluator,
    settingsRepo: SettingsRepo,
    private val readinessChecker: AlarmReadinessChecker,
) : ViewModel() {

    data class TimelineEntry(
        val timeMinutes: Int,
        val label: String,
        val groupName: String,
        val ringtoneName: String?,
        val isUpcoming: Boolean,
        /** Group that owns this bell — tapping the entry opens that group for editing. */
        val groupId: Long,
    )

    data class UiState(
        val groups: List<GroupWithSlots> = emptyList(),
        val activeGroupNames: List<String> = emptyList(),
        val timeline: List<TimelineEntry> = emptyList(),
        val nextAlarmText: String = "",
        val nextAlarmMillis: Long = 0L,
        /** Group that owns the next bell (0 if none) — tapping the hero opens its editor. */
        val nextAlarmGroupId: Long = 0L,
        val hasAnyGroup: Boolean = false,
        val isEmpty: Boolean = true,
        /** Non-empty means this device, right now, cannot show the bell properly. */
        val permissionIssues: List<AlarmReadinessChecker.Issue> = emptyList(),
    )

    private val readinessIssues = MutableStateFlow<List<AlarmReadinessChecker.Issue>>(emptyList())

    /**
     * Re-reads the platform permission state. Called on ON_RESUME: these are changed in
     * system settings, and there is no callback the app can observe for all of them.
     */
    fun refreshReadiness() {
        readinessIssues.value = readinessChecker.issues()
    }

    val uiState: StateFlow<UiState> = combine(
        repository.observeGroups(),
        settingsRepo.settings,
        readinessIssues,
    ) { groups, settings, issues ->
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val active = evaluator.activeGroups(groups.map { it.group }, today)
        val activeIds = active.map { it.id }.toSet()
        val nowMinutes = now.atZone(zone).hour * 60 + now.atZone(zone).minute
        val activeGroups = groups.filter { it.group.id in activeIds }
        val timeline = buildTimeline(activeGroups, nowMinutes)
        UiState(
            groups = groups,
            activeGroupNames = active.map { it.name },
            timeline = timeline,
            nextAlarmText = settings.nextAlarmText,
            nextAlarmMillis = settings.nextAlarmMillis,
            nextAlarmGroupId = settings.nextAlarmGroupId,
            hasAnyGroup = groups.isNotEmpty(),
            isEmpty = timeline.isEmpty(),
            permissionIssues = issues,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private fun buildTimeline(active: List<GroupWithSlots>, nowMinutes: Int): List<TimelineEntry> {
        return active
            .flatMap { gw -> gw.enabledSlots.map { slot -> Triple(gw, slot, slot.timeMinutes) } }
            .groupBy { it.third }
            .values
            .map { entries -> entries.minBy { it.first.group.orderIndex } }
            .map { (gw, slot, _) ->
                TimelineEntry(
                    timeMinutes = slot.timeMinutes,
                    label = slot.label,
                    groupName = gw.group.name,
                    ringtoneName = slot.ringtoneName,
                    isUpcoming = slot.timeMinutes > nowMinutes,
                    groupId = gw.group.id,
                )
            }
            .sortedBy { it.timeMinutes }
    }
}
