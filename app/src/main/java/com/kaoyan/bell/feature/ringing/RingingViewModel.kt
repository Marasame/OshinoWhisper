package com.kaoyan.bell.feature.ringing

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.audio.HeadphoneMonitor
import com.kaoyan.bell.core.data.GroupRepository
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.model.HeadphoneState
import com.kaoyan.bell.core.model.NoHeadphoneBehavior
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RingingViewModel @Inject constructor(
    private val repository: GroupRepository,
    private val settingsRepo: SettingsRepo,
    private val headphoneMonitor: HeadphoneMonitor,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val slotLabel: String = "",
        val groupName: String = "",
        val ringtoneName: String? = null,
        val bellTime: String = "",
        val noHeadphone: Boolean = false,
        val vibrateOnly: Boolean = false,
        /** Ring background: the slot's own image, else the global one. */
        val bgImageUri: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** Slot already loaded, so a repeated [load] for the same ring is a no-op. */
    private var loadedSlotId = Long.MIN_VALUE

    fun load(slotId: Long, groupId: Long) {
        // AlarmActivity is singleInstance and the full-screen intent, the notification tap
        // and the OEM-fallback startActivity can all land on the same instance, so this runs
        // more than once per ring. Reloading would reset uiState to its blank initial value
        // and visibly flash the placeholder label and the current time.
        if (loadedSlotId == slotId) return
        loadedSlotId = slotId

        viewModelScope.launch {
            val settings = settingsRepo.settings.first()
            val headset = headphoneMonitor.current()
            val noHeadphone = headset == HeadphoneState.NONE
            val vibrateOnly =
                noHeadphone && settings.noHeadphoneBehavior == NoHeadphoneBehavior.VIBRATE_ONLY

            val slot = if (slotId > 0) repository.getSlot(slotId) else null
            val group = slot?.let { repository.getGroup(it.groupId)?.group }
                ?: if (groupId > 0) repository.getGroup(groupId)?.group else null

            _uiState.value = UiState(
                loading = false,
                slotLabel = slot?.label.orEmpty(),
                groupName = group?.name.orEmpty(),
                ringtoneName = slot?.ringtoneName,
                bellTime = slot?.let {
                    "%02d:%02d".format(it.timeMinutes / 60, it.timeMinutes % 60)
                }.orEmpty(),
                noHeadphone = noHeadphone,
                vibrateOnly = vibrateOnly,
                bgImageUri = slot?.bgImageUri?.takeIf { it.isNotBlank() }
                    ?: settings.globalBgUri?.takeIf { it.isNotBlank() },
            )
        }
    }

    fun stop() = sendAction(AlarmRingingService.ACTION_STOP)

    fun snooze() = sendAction(AlarmRingingService.ACTION_SNOOZE)

    private fun sendAction(action: String) {
        val service = Intent(context, AlarmRingingService::class.java).setAction(action)
        context.startService(service)
    }
}
