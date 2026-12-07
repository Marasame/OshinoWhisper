package com.kaoyan.bell.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kaoyan.bell.core.model.NoHeadphoneBehavior
import com.kaoyan.bell.core.model.StopMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "app_settings")

/** App-wide ringing settings, persisted in Preferences DataStore. */
@Singleton
class SettingsRepo @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class Settings(
        val noHeadphoneBehavior: NoHeadphoneBehavior = NoHeadphoneBehavior.VIBRATE_ONLY,
        val defaultStopMode: StopMode = StopMode.AUTO_DURATION,
        val defaultDurationSec: Int = 30,
        val vibrateWithRing: Boolean = true,
        /** Human-readable text for the next scheduled bell (drives the home card / widget). */
        val nextAlarmText: String = "",
        val nextAlarmMillis: Long = 0L,
        /** Identity of the next scheduled bell — lets GuardService ring it without re-querying Room. */
        val nextAlarmSlotId: Long = 0L,
        val nextAlarmGroupId: Long = 0L,
        val guardServiceEnabled: Boolean = true,
        /** At ring time, briefly occupy the headset's call channel to pull it back to
         *  this phone from another device (multipoint headsets only, best-effort). */
        val forceStealBtHeadset: Boolean = false,
        /** App-wide ring background (content:// URI); per-slot images take precedence. */
        val globalBgUri: String? = null,
    )

    private object Keys {
        val NO_HEADPHONE_BEHAVIOR = stringPreferencesKey("no_headphone_behavior")
        val DEFAULT_STOP_MODE = stringPreferencesKey("default_stop_mode")
        val DEFAULT_DURATION_SEC = intPreferencesKey("default_duration_sec")
        val VIBRATE_WITH_RING = booleanPreferencesKey("vibrate_with_ring")
        val NEXT_ALARM_TEXT = stringPreferencesKey("next_alarm_text")
        val NEXT_ALARM_MILLIS = longPreferencesKey("next_alarm_millis")
        val NEXT_ALARM_SLOT_ID = longPreferencesKey("next_alarm_slot_id")
        val NEXT_ALARM_GROUP_ID = longPreferencesKey("next_alarm_group_id")
        val GUARD_SERVICE_ENABLED = booleanPreferencesKey("guard_service_enabled")
        val FORCE_STEAL_BT_HEADSET = booleanPreferencesKey("force_steal_bt_headset")
        val GLOBAL_BG_URI = stringPreferencesKey("global_bg_uri")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            noHeadphoneBehavior = enumOr(p[Keys.NO_HEADPHONE_BEHAVIOR], NoHeadphoneBehavior.VIBRATE_ONLY),
            defaultStopMode = enumOr(p[Keys.DEFAULT_STOP_MODE], StopMode.AUTO_DURATION),
            defaultDurationSec = p[Keys.DEFAULT_DURATION_SEC] ?: 30,
            vibrateWithRing = p[Keys.VIBRATE_WITH_RING] ?: true,
            nextAlarmText = p[Keys.NEXT_ALARM_TEXT] ?: "",
            nextAlarmMillis = p[Keys.NEXT_ALARM_MILLIS] ?: 0L,
            nextAlarmSlotId = p[Keys.NEXT_ALARM_SLOT_ID] ?: 0L,
            nextAlarmGroupId = p[Keys.NEXT_ALARM_GROUP_ID] ?: 0L,
            guardServiceEnabled = p[Keys.GUARD_SERVICE_ENABLED] ?: true,
            forceStealBtHeadset = p[Keys.FORCE_STEAL_BT_HEADSET] ?: false,
            globalBgUri = p[Keys.GLOBAL_BG_URI],
        )
    }

    suspend fun setNoHeadphoneBehavior(value: NoHeadphoneBehavior) {
        context.dataStore.edit { it[Keys.NO_HEADPHONE_BEHAVIOR] = value.name }
    }

    suspend fun setDefaultStopMode(value: StopMode) {
        context.dataStore.edit { it[Keys.DEFAULT_STOP_MODE] = value.name }
    }

    suspend fun setDefaultDurationSec(seconds: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_DURATION_SEC] = seconds }
    }

    suspend fun setVibrateWithRing(value: Boolean) {
        context.dataStore.edit { it[Keys.VIBRATE_WITH_RING] = value }
    }

    suspend fun setNextAlarm(text: String, epochMillis: Long, slotId: Long, groupId: Long) {
        context.dataStore.edit {
            it[Keys.NEXT_ALARM_TEXT] = text
            it[Keys.NEXT_ALARM_MILLIS] = epochMillis
            it[Keys.NEXT_ALARM_SLOT_ID] = slotId
            it[Keys.NEXT_ALARM_GROUP_ID] = groupId
        }
    }

    suspend fun setGuardServiceEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.GUARD_SERVICE_ENABLED] = value }
    }

    suspend fun setForceStealBtHeadset(value: Boolean) {
        context.dataStore.edit { it[Keys.FORCE_STEAL_BT_HEADSET] = value }
    }

    suspend fun setGlobalBgUri(uri: String?) {
        context.dataStore.edit { p ->
            if (uri == null) p.remove(Keys.GLOBAL_BG_URI) else p[Keys.GLOBAL_BG_URI] = uri
        }
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        if (name == null) default else runCatching { enumValueOf<T>(name) }.getOrDefault(default)
}
