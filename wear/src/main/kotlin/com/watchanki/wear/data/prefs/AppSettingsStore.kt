package com.watchanki.wear.data.prefs

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.watchanki.wear.gesture.GestureAction
import com.watchanki.wear.gesture.GestureMappingConfig
import com.watchanki.wear.gesture.WristSide
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.watchAnkiDataStore: DataStore<Preferences> by preferencesDataStore(name = "watchanki_settings")

enum class SyncMode(val label: String) {
    STANDALONE("Standalone AnkiWeb"),
    ANKIDROID_COMPANION("AnkiDroid Companion"),
}

@Immutable
data class AppSettings(
    /** Default ON — completely removes Hard & Easy from UI and gesture target picker. */
    val hideHardAndEasy: Boolean = true,
    val syncMode: SyncMode = SyncMode.STANDALONE,
    val autoPlayAudioFront: Boolean = true,
    val autoPlayAudioBack: Boolean = true,
    val keepScreenOnStudying: Boolean = true,
    val wristSide: WristSide = WristSide.LEFT,
    val imuGesturesEnabled: Boolean = true,
    val wearOsNativeGesturesEnabled: Boolean = true,
    val pinchThreshold: Float = 4.2f,
    val doublePinchWindowMs: Long = 380L,
    val wristTurnThresholdRadS: Float = 5.2f,
    val gestureMapping: GestureMappingConfig = GestureMappingConfig(),
    val lastSyncedAtMs: Long = 0L,
    val reviewedToday: Int = 0,
    val reviewedTodayEpochDay: Long = 0L,
    val collapsedDeckIds: Set<Long> = emptySet(),
)

class AppSettingsStore(private val context: Context) {

    private object Keys {
        val HIDE_HARD_AND_EASY = booleanPreferencesKey("hide_hard_and_easy")
        val SYNC_MODE = stringPreferencesKey("sync_mode")
        val AUTO_PLAY_FRONT = booleanPreferencesKey("auto_play_audio_front")
        val AUTO_PLAY_BACK = booleanPreferencesKey("auto_play_audio_back")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_studying")
        val WRIST_SIDE = stringPreferencesKey("wrist_side")
        val IMU_GESTURES_ENABLED = booleanPreferencesKey("imu_gestures_enabled")
        val WEAR_NATIVE_GESTURES = booleanPreferencesKey("wear_native_gestures_enabled")
        val PINCH_THRESHOLD = floatPreferencesKey("pinch_threshold")
        val DOUBLE_PINCH_WINDOW_MS = longPreferencesKey("double_pinch_window_ms")
        val WRIST_TURN_THRESHOLD = floatPreferencesKey("wrist_turn_threshold_rad_s")
        val FRONT_SINGLE = stringPreferencesKey("front_single_pinch")
        val FRONT_DOUBLE = stringPreferencesKey("front_double_pinch")
        val FRONT_WRIST = stringPreferencesKey("front_wrist_turn")
        val BACK_SINGLE = stringPreferencesKey("back_single_pinch")
        val BACK_DOUBLE = stringPreferencesKey("back_double_pinch")
        val BACK_WRIST = stringPreferencesKey("back_wrist_turn")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at_ms")
        val REVIEWED_TODAY = longPreferencesKey("reviewed_today")
        val REVIEWED_DAY = longPreferencesKey("reviewed_today_epoch_day")
        val COLLAPSED_DECK_IDS = stringSetPreferencesKey("collapsed_deck_ids")
    }

    val settings: Flow<AppSettings> = context.watchAnkiDataStore.data.map { prefs ->
        val today = currentEpochDay()
        val storedDay = prefs[Keys.REVIEWED_DAY] ?: today
        val reviewedToday = if (storedDay == today) (prefs[Keys.REVIEWED_TODAY] ?: 0L).toInt() else 0

        AppSettings(
            hideHardAndEasy = prefs[Keys.HIDE_HARD_AND_EASY] ?: true,
            syncMode = prefs[Keys.SYNC_MODE]?.let { runCatching { SyncMode.valueOf(it) }.getOrNull() }
                ?: SyncMode.STANDALONE,
            autoPlayAudioFront = prefs[Keys.AUTO_PLAY_FRONT] ?: true,
            autoPlayAudioBack = prefs[Keys.AUTO_PLAY_BACK] ?: true,
            keepScreenOnStudying = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            wristSide = prefs[Keys.WRIST_SIDE]?.let { runCatching { WristSide.valueOf(it) }.getOrNull() }
                ?: WristSide.LEFT,
            imuGesturesEnabled = prefs[Keys.IMU_GESTURES_ENABLED] ?: true,
            wearOsNativeGesturesEnabled = prefs[Keys.WEAR_NATIVE_GESTURES] ?: true,
            pinchThreshold = prefs[Keys.PINCH_THRESHOLD] ?: 4.2f,
            doublePinchWindowMs = prefs[Keys.DOUBLE_PINCH_WINDOW_MS] ?: 380L,
            wristTurnThresholdRadS = prefs[Keys.WRIST_TURN_THRESHOLD] ?: 5.2f,
            gestureMapping = GestureMappingConfig(
                frontSinglePinch = parseAction(prefs[Keys.FRONT_SINGLE], GestureAction.SHOW_ANSWER),
                frontDoublePinch = parseAction(prefs[Keys.FRONT_DOUBLE], GestureAction.NONE),
                frontWristTurn = parseAction(prefs[Keys.FRONT_WRIST], GestureAction.UNDO),
                backSinglePinch = parseAction(prefs[Keys.BACK_SINGLE], GestureAction.GOOD),
                backDoublePinch = parseAction(prefs[Keys.BACK_DOUBLE], GestureAction.AGAIN),
                backWristTurn = parseAction(prefs[Keys.BACK_WRIST], GestureAction.UNDO),
            ),
            lastSyncedAtMs = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            reviewedToday = reviewedToday,
            reviewedTodayEpochDay = today,
            collapsedDeckIds = prefs[Keys.COLLAPSED_DECK_IDS]
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet(),
        )
    }.distinctUntilChanged()

    suspend fun setHideHardAndEasy(hide: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.HIDE_HARD_AND_EASY] = hide }
    }

    suspend fun setSyncMode(mode: SyncMode) {
        context.watchAnkiDataStore.edit { it[Keys.SYNC_MODE] = mode.name }
    }

    suspend fun setAutoPlayAudioFront(enabled: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.AUTO_PLAY_FRONT] = enabled }
    }

    suspend fun setAutoPlayAudioBack(enabled: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.AUTO_PLAY_BACK] = enabled }
    }

    suspend fun setKeepScreenOnStudying(enabled: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setWristSide(side: WristSide) {
        context.watchAnkiDataStore.edit { it[Keys.WRIST_SIDE] = side.name }
    }

    suspend fun setImuGesturesEnabled(enabled: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.IMU_GESTURES_ENABLED] = enabled }
    }

    suspend fun setWearOsNativeGesturesEnabled(enabled: Boolean) {
        context.watchAnkiDataStore.edit { it[Keys.WEAR_NATIVE_GESTURES] = enabled }
    }

    suspend fun setPinchThreshold(value: Float) {
        context.watchAnkiDataStore.edit { it[Keys.PINCH_THRESHOLD] = value.coerceIn(1.5f, 9.0f) }
    }

    suspend fun setDoublePinchWindowMs(value: Long) {
        context.watchAnkiDataStore.edit { it[Keys.DOUBLE_PINCH_WINDOW_MS] = value.coerceIn(220L, 650L) }
    }

    suspend fun setWristTurnThresholdRadS(value: Float) {
        context.watchAnkiDataStore.edit { it[Keys.WRIST_TURN_THRESHOLD] = value.coerceIn(2.0f, 10.0f) }
    }

    suspend fun updateGestureMapping(mapping: GestureMappingConfig) {
        context.watchAnkiDataStore.edit {
            it[Keys.FRONT_SINGLE] = mapping.frontSinglePinch.name
            it[Keys.FRONT_DOUBLE] = mapping.frontDoublePinch.name
            it[Keys.FRONT_WRIST] = mapping.frontWristTurn.name
            it[Keys.BACK_SINGLE] = mapping.backSinglePinch.name
            it[Keys.BACK_DOUBLE] = mapping.backDoublePinch.name
            it[Keys.BACK_WRIST] = mapping.backWristTurn.name
        }
    }

    suspend fun setLastSyncedAtMs(timestampMs: Long) {
        context.watchAnkiDataStore.edit { it[Keys.LAST_SYNCED_AT] = timestampMs }
    }

    suspend fun incrementReviewedToday(delta: Int = 1) {
        val today = currentEpochDay()
        context.watchAnkiDataStore.edit { prefs ->
            val currentDay = prefs[Keys.REVIEWED_DAY] ?: today
            val currentCount = if (currentDay == today) prefs[Keys.REVIEWED_TODAY] ?: 0L else 0L
            prefs[Keys.REVIEWED_DAY] = today
            prefs[Keys.REVIEWED_TODAY] = (currentCount + delta).coerceAtLeast(0L)
        }
    }

    suspend fun toggleDeckCollapsed(deckId: Long) {
        val key = deckId.toString()
        context.watchAnkiDataStore.edit { prefs ->
            val current = prefs[Keys.COLLAPSED_DECK_IDS] ?: emptySet()
            prefs[Keys.COLLAPSED_DECK_IDS] = if (key in current) current - key else current + key
        }
    }

    private fun parseAction(raw: String?, fallback: GestureAction): GestureAction =
        raw?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() } ?: fallback

    private fun currentEpochDay(): Long = System.currentTimeMillis() / 86_400_000L
}
