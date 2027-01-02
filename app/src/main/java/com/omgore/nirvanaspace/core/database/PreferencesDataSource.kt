package com.omgore.nirvanaspace.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.omgore.nirvanaspace.core.audio.EqualizerMath
import com.omgore.nirvanaspace.core.audio.EqualizerPreset
import com.omgore.nirvanaspace.core.audio.EqualizerSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.nirvanaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nirvana_space_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class PreferencesDataSource(context: Context) {

    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val VOICE_LANGUAGE_TAG = stringPreferencesKey("voice_language_tag")
        val VOICE_SPEECH_RATE = floatPreferencesKey("voice_speech_rate")
        val ANNOUNCEMENT_VOLUME = floatPreferencesKey("announcement_volume")
        val RESPECT_DND = booleanPreferencesKey("respect_dnd")
        val DUCK_MEDIA = booleanPreferencesKey("duck_media_during_announcement")
        val CALLER_ANNOUNCEMENT_MODE = stringPreferencesKey("caller_announcement_mode")
        val NOTIFICATION_ANNOUNCEMENTS = booleanPreferencesKey("notification_announcements_enabled")
        val NOTIFICATION_PACKAGES = stringSetPreferencesKey("selected_notification_packages")
        val ANNOUNCE_ON_CONNECT = booleanPreferencesKey("announce_on_connect")
        val ANNOUNCE_ON_DISCONNECT = booleanPreferencesKey("announce_on_disconnect")
        val CONNECTION_NOTIFICATIONS = booleanPreferencesKey("connection_notifications_enabled")
        val AUTO_OPEN_PROMPT = booleanPreferencesKey("auto_open_prompt_on_connect")
        val REMEMBERED_DEVICES = stringSetPreferencesKey("remembered_device_addresses")
        val LAST_DEVICE_NAME = stringPreferencesKey("last_connected_device_name")
        val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_connected_device_address")

        val G_L_SINGLE = stringPreferencesKey("gesture_left_single")
        val G_L_DOUBLE = stringPreferencesKey("gesture_left_double")
        val G_L_TRIPLE = stringPreferencesKey("gesture_left_triple")
        val G_L_LONG = stringPreferencesKey("gesture_left_long")
        val G_R_SINGLE = stringPreferencesKey("gesture_right_single")
        val G_R_DOUBLE = stringPreferencesKey("gesture_right_double")
        val G_R_TRIPLE = stringPreferencesKey("gesture_right_triple")
        val G_R_LONG = stringPreferencesKey("gesture_right_long")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands_mb")
        val EQ_BASS = intPreferencesKey("eq_bass_boost")
        val EQ_VIRTUALIZER = intPreferencesKey("eq_virtualizer")
        val EQ_LOUDNESS = intPreferencesKey("eq_loudness_mb")
    }

    val settingsFlow: Flow<UserSettings> = appContext.nirvanaDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toUserSettings() }

    suspend fun updateThemeMode(mode: ThemeMode) = safeEdit { it[Keys.THEME_MODE] = mode.name }

    suspend fun updateAccentPalette(palette: AccentPalette) = safeEdit { it[Keys.ACCENT_PALETTE] = palette.name }

    suspend fun updateAnimationIntensity(intensity: AnimationIntensity) = safeEdit { it[Keys.ANIMATION_INTENSITY] = intensity.name }

    suspend fun updateHapticsEnabled(enabled: Boolean) = safeEdit { it[Keys.HAPTICS_ENABLED] = enabled }

    suspend fun updateVoiceLanguage(languageTag: String) = safeEdit { it[Keys.VOICE_LANGUAGE_TAG] = languageTag }

    suspend fun updateVoiceSpeechRate(rate: Float) = safeEdit {
        it[Keys.VOICE_SPEECH_RATE] = sanitizeFloat(rate, 1.0f, 0.6f, 1.8f)
    }

    suspend fun updateAnnouncementVolume(volume: Float) = safeEdit {
        it[Keys.ANNOUNCEMENT_VOLUME] = sanitizeFloat(volume, 0.85f, 0.1f, 1.0f)
    }

    suspend fun updateRespectDnd(enabled: Boolean) = safeEdit { it[Keys.RESPECT_DND] = enabled }

    suspend fun updateDuckMedia(enabled: Boolean) = safeEdit { it[Keys.DUCK_MEDIA] = enabled }

    suspend fun updateCallerAnnouncementMode(mode: CallerAnnouncementMode) = safeEdit {
        it[Keys.CALLER_ANNOUNCEMENT_MODE] = mode.name
    }

    suspend fun updateNotificationAnnouncementsEnabled(enabled: Boolean) = safeEdit {
        it[Keys.NOTIFICATION_ANNOUNCEMENTS] = enabled
    }

    suspend fun toggleNotificationPackage(packageName: String, enabled: Boolean) = safeEdit { prefs ->
        val current = prefs[Keys.NOTIFICATION_PACKAGES]?.toMutableSet() ?: mutableSetOf()
        if (enabled) current.add(packageName) else current.remove(packageName)
        prefs[Keys.NOTIFICATION_PACKAGES] = current
    }

    suspend fun updateAnnounceOnConnect(enabled: Boolean) = safeEdit { it[Keys.ANNOUNCE_ON_CONNECT] = enabled }

    suspend fun updateAnnounceOnDisconnect(enabled: Boolean) = safeEdit { it[Keys.ANNOUNCE_ON_DISCONNECT] = enabled }

    suspend fun updateConnectionNotificationsEnabled(enabled: Boolean) = safeEdit {
        it[Keys.CONNECTION_NOTIFICATIONS] = enabled
    }

    suspend fun updateAutoOpenPromptOnConnect(enabled: Boolean) = safeEdit {
        it[Keys.AUTO_OPEN_PROMPT] = enabled
    }

    suspend fun updateGesture(side: GestureSide, trigger: GestureTrigger, action: GestureAction) = safeEdit { prefs ->
        prefs[gestureKey(side, trigger)] = action.name
    }

    suspend fun updateEqualizerSettings(settings: EqualizerSettings) = safeEdit { prefs ->
        prefs[Keys.EQ_ENABLED] = settings.enabled
        prefs[Keys.EQ_PRESET] = settings.preset.name
        prefs[Keys.EQ_BANDS] = EqualizerMath.encodeBands(settings.bandLevelsMb)
        prefs[Keys.EQ_BASS] = settings.bassBoostStrength.coerceIn(0, 1000)
        prefs[Keys.EQ_VIRTUALIZER] = settings.virtualizerStrength.coerceIn(0, 1000)
        prefs[Keys.EQ_LOUDNESS] = settings.loudnessGainMb.coerceIn(0, 1000)
    }

    suspend fun rememberDevice(name: String, address: String, updateLastConnected: Boolean = false) = safeEdit { prefs ->
        val updated = prefs[Keys.REMEMBERED_DEVICES]?.toMutableSet() ?: mutableSetOf()
        updated.add(address)
        prefs[Keys.REMEMBERED_DEVICES] = updated
        if (updateLastConnected) {
            prefs[Keys.LAST_DEVICE_NAME] = name
            prefs[Keys.LAST_DEVICE_ADDRESS] = address
        }
    }

    suspend fun forgetDevice(address: String) = safeEdit { prefs ->
        val updated = prefs[Keys.REMEMBERED_DEVICES]?.toMutableSet() ?: mutableSetOf()
        updated.remove(address)
        prefs[Keys.REMEMBERED_DEVICES] = updated
        if (prefs[Keys.LAST_DEVICE_ADDRESS] == address) {
            prefs.remove(Keys.LAST_DEVICE_ADDRESS)
            prefs.remove(Keys.LAST_DEVICE_NAME)
        }
    }

    suspend fun resetAll() = safeEdit { it.clear() }

    private suspend fun safeEdit(transform: (MutablePreferences) -> Unit) {
        runCatching {
            appContext.nirvanaDataStore.edit(transform)
        }
    }

    private fun sanitizeFloat(value: Float?, default: Float, min: Float, max: Float): Float {
        if (value == null || value.isNaN() || value.isInfinite()) return default
        return value.coerceIn(min, max)
    }

    private fun gestureKey(side: GestureSide, trigger: GestureTrigger): Preferences.Key<String> =
        when (side) {
            GestureSide.LEFT -> when (trigger) {
                GestureTrigger.SINGLE_TAP -> Keys.G_L_SINGLE
                GestureTrigger.DOUBLE_TAP -> Keys.G_L_DOUBLE
                GestureTrigger.TRIPLE_TAP -> Keys.G_L_TRIPLE
                GestureTrigger.LONG_PRESS -> Keys.G_L_LONG
            }
            GestureSide.RIGHT -> when (trigger) {
                GestureTrigger.SINGLE_TAP -> Keys.G_R_SINGLE
                GestureTrigger.DOUBLE_TAP -> Keys.G_R_DOUBLE
                GestureTrigger.TRIPLE_TAP -> Keys.G_R_TRIPLE
                GestureTrigger.LONG_PRESS -> Keys.G_R_LONG
            }
        }

    private fun Preferences.toUserSettings(): UserSettings {
        val defaultProfile = GestureProfile()
        return UserSettings(
            themeMode = enumOrDefault(this[Keys.THEME_MODE], ThemeMode.DARK),
            accentPalette = enumOrDefault(this[Keys.ACCENT_PALETTE], AccentPalette.MINT),
            animationIntensity = enumOrDefault(this[Keys.ANIMATION_INTENSITY], AnimationIntensity.STANDARD),
            hapticsEnabled = this[Keys.HAPTICS_ENABLED] ?: true,
            voiceLanguageTag = this[Keys.VOICE_LANGUAGE_TAG] ?: "en-US",
            voiceSpeechRate = sanitizeFloat(this[Keys.VOICE_SPEECH_RATE], 1.0f, 0.6f, 1.8f),
            announcementVolume = sanitizeFloat(this[Keys.ANNOUNCEMENT_VOLUME], 0.85f, 0.1f, 1.0f),
            respectDnd = this[Keys.RESPECT_DND] ?: true,
            duckMediaDuringAnnouncement = this[Keys.DUCK_MEDIA] ?: true,
            callerAnnouncementMode = enumOrDefault(
                this[Keys.CALLER_ANNOUNCEMENT_MODE],
                CallerAnnouncementMode.OFF
            ),
            notificationAnnouncementsEnabled = this[Keys.NOTIFICATION_ANNOUNCEMENTS] ?: false,
            selectedNotificationPackages = this[Keys.NOTIFICATION_PACKAGES] ?: emptySet(),
            announceOnConnect = this[Keys.ANNOUNCE_ON_CONNECT] ?: false,
            announceOnDisconnect = this[Keys.ANNOUNCE_ON_DISCONNECT] ?: false,
            connectionNotificationsEnabled = this[Keys.CONNECTION_NOTIFICATIONS] ?: false,
            autoOpenPromptOnConnect = this[Keys.AUTO_OPEN_PROMPT] ?: false,
            gestureProfile = GestureProfile(
                leftSingleTap = enumOrDefault(this[Keys.G_L_SINGLE], defaultProfile.leftSingleTap),
                leftDoubleTap = enumOrDefault(this[Keys.G_L_DOUBLE], defaultProfile.leftDoubleTap),
                leftTripleTap = enumOrDefault(this[Keys.G_L_TRIPLE], defaultProfile.leftTripleTap),
                leftLongPress = enumOrDefault(this[Keys.G_L_LONG], defaultProfile.leftLongPress),
                rightSingleTap = enumOrDefault(this[Keys.G_R_SINGLE], defaultProfile.rightSingleTap),
                rightDoubleTap = enumOrDefault(this[Keys.G_R_DOUBLE], defaultProfile.rightDoubleTap),
                rightTripleTap = enumOrDefault(this[Keys.G_R_TRIPLE], defaultProfile.rightTripleTap),
                rightLongPress = enumOrDefault(this[Keys.G_R_LONG], defaultProfile.rightLongPress)
            ),
            rememberedDeviceAddresses = this[Keys.REMEMBERED_DEVICES] ?: emptySet(),
            lastConnectedDeviceName = this[Keys.LAST_DEVICE_NAME],
            lastConnectedDeviceAddress = this[Keys.LAST_DEVICE_ADDRESS],
            equalizer = EqualizerSettings(
                enabled = this[Keys.EQ_ENABLED] ?: false,
                preset = EqualizerPreset.fromNameOrDefault(this[Keys.EQ_PRESET]),
                bandLevelsMb = EqualizerMath.decodeBands(this[Keys.EQ_BANDS]),
                bassBoostStrength = (this[Keys.EQ_BASS] ?: 0).coerceIn(0, 1000),
                virtualizerStrength = (this[Keys.EQ_VIRTUALIZER] ?: 0).coerceIn(0, 1000),
                loudnessGainMb = (this[Keys.EQ_LOUDNESS] ?: 0).coerceIn(0, 1000)
            )
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
