package com.omgore.nirvanaspace.domain.repository

import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import com.omgore.nirvanaspace.core.audio.EqualizerSettings
import com.omgore.nirvanaspace.core.bluetooth.AncControlResult
import com.omgore.nirvanaspace.core.bluetooth.AncMode
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.BluetoothSnapshot
import com.omgore.nirvanaspace.core.database.AccentPalette
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.database.GestureAction
import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.core.database.GestureSide
import com.omgore.nirvanaspace.core.database.GestureTrigger
import com.omgore.nirvanaspace.core.database.ThemeMode
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settingsFlow: Flow<UserSettings>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAccentPalette(palette: AccentPalette)
    suspend fun setAnimationIntensity(intensity: AnimationIntensity)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setVoiceLanguage(languageTag: String)
    suspend fun setVoiceSpeechRate(rate: Float)
    suspend fun setAnnouncementVolume(volume: Float)
    suspend fun setRespectDnd(enabled: Boolean)
    suspend fun setDuckMedia(enabled: Boolean)
    suspend fun setCallerAnnouncementMode(mode: CallerAnnouncementMode)
    suspend fun setNotificationAnnouncementsEnabled(enabled: Boolean)
    suspend fun toggleNotificationPackage(packageName: String, enabled: Boolean)
    suspend fun setAnnounceOnConnect(enabled: Boolean)
    suspend fun setAnnounceOnDisconnect(enabled: Boolean)
    suspend fun setConnectionNotificationsEnabled(enabled: Boolean)
    suspend fun setAutoOpenPromptOnConnect(enabled: Boolean)
    suspend fun setGesture(side: GestureSide, trigger: GestureTrigger, action: GestureAction)
    suspend fun setEqualizerSettings(settings: EqualizerSettings)
    suspend fun rememberDevice(name: String, address: String)
    suspend fun forgetDevice(address: String)
    suspend fun resetAll()
}

interface DeviceRepository {
    val bluetoothSnapshot: StateFlow<BluetoothSnapshot>
    fun startMonitoring()
    fun stopMonitoring()
    fun refresh()
    fun startDiscovery(): Boolean
    fun stopDiscovery()
    fun requestBond(address: String): Result<Boolean>
    fun openSystemBluetoothSettings(): Boolean
    fun capabilitiesFor(device: BluetoothAudioDevice?): DeviceCapabilities
    suspend fun applyAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult
    suspend fun applyGestureProfile(device: BluetoothAudioDevice, profile: GestureProfile): Result<Unit>
}

interface AudioRepository {
    val audioSnapshot: StateFlow<AudioSnapshot>
    fun startMonitoring()
    fun stopMonitoring()
    fun refresh()
    fun setVolume(index: Int)
    fun setVolumeFraction(fraction: Float)
    fun toggleMute()
    fun togglePlayPause()
    fun nextTrack()
    fun previousTrack()
}
