package com.kaoyan.bell.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaoyan.bell.core.data.SettingsRepo
import com.kaoyan.bell.core.keepalive.GuardService
import com.kaoyan.bell.core.model.NoHeadphoneBehavior
import com.kaoyan.bell.core.model.StopMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepo,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val settings: StateFlow<SettingsRepo.Settings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepo.Settings())

    fun setNoHeadphoneBehavior(value: NoHeadphoneBehavior) {
        viewModelScope.launch { settingsRepo.setNoHeadphoneBehavior(value) }
    }

    fun setDefaultStopMode(value: StopMode) {
        viewModelScope.launch { settingsRepo.setDefaultStopMode(value) }
    }

    fun setDefaultDurationSec(seconds: Int) {
        viewModelScope.launch { settingsRepo.setDefaultDurationSec(seconds) }
    }

    fun setVibrateWithRing(value: Boolean) {
        viewModelScope.launch { settingsRepo.setVibrateWithRing(value) }
    }

    fun setGuardServiceEnabled(value: Boolean) {
        viewModelScope.launch {
            settingsRepo.setGuardServiceEnabled(value)
            if (value) GuardService.start(context) else GuardService.stop(context)
        }
    }

    fun setForceStealBtHeadset(value: Boolean) {
        viewModelScope.launch { settingsRepo.setForceStealBtHeadset(value) }
    }

    fun setGlobalBgUri(uri: String?) {
        viewModelScope.launch { settingsRepo.setGlobalBgUri(uri) }
    }
}
