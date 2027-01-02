package com.omgore.nirvanaspace.data.repository

import com.omgore.nirvanaspace.core.audio.AudioController
import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import com.omgore.nirvanaspace.core.audio.EqualizerSettings
import com.omgore.nirvanaspace.core.bluetooth.AncControlResult
import com.omgore.nirvanaspace.core.bluetooth.AncMode
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.BluetoothController
import com.omgore.nirvanaspace.core.bluetooth.BluetoothSnapshot
import com.omgore.nirvanaspace.core.bluetooth.VendorProviderRegistry
import com.omgore.nirvanaspace.core.database.AccentPalette
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.database.GestureAction
import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.core.database.GestureSide
import com.omgore.nirvanaspace.core.database.GestureTrigger
import com.omgore.nirvanaspace.core.database.PreferencesDataSource
import com.omgore.nirvanaspace.core.database.ThemeMode
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import com.omgore.nirvanaspace.domain.repository.AudioRepository
import com.omgore.nirvanaspace.domain.repository.DeviceRepository
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepositoryImpl(
    private val dataSource: PreferencesDataSource
) : SettingsRepository {
    override val settingsFlow: Flow<UserSettings> = dataSource.settingsFlow
    override suspend fun setThemeMode(mode: ThemeMode) = dataSource.updateThemeMode(mode)
    override suspend fun setAccentPalette(palette: AccentPalette) = dataSource.updateAccentPalette(palette)
    override suspend fun setAnimationIntensity(intensity: AnimationIntensity) = dataSource.updateAnimationIntensity(intensity)
    override suspend fun setHapticsEnabled(enabled: Boolean) = dataSource.updateHapticsEnabled(enabled)
    override suspend fun setVoiceLanguage(languageTag: String) = dataSource.updateVoiceLanguage(languageTag)
    override suspend fun setVoiceSpeechRate(rate: Float) = dataSource.updateVoiceSpeechRate(rate)
    override suspend fun setAnnouncementVolume(volume: Float) = dataSource.updateAnnouncementVolume(volume)
    override suspend fun setRespectDnd(enabled: Boolean) = dataSource.updateRespectDnd(enabled)
    override suspend fun setDuckMedia(enabled: Boolean) = dataSource.updateDuckMedia(enabled)
    override suspend fun setCallerAnnouncementMode(mode: CallerAnnouncementMode) = dataSource.updateCallerAnnouncementMode(mode)
    override suspend fun setNotificationAnnouncementsEnabled(enabled: Boolean) = dataSource.updateNotificationAnnouncementsEnabled(enabled)
    override suspend fun toggleNotificationPackage(packageName: String, enabled: Boolean) = dataSource.toggleNotificationPackage(packageName, enabled)
    override suspend fun setAnnounceOnConnect(enabled: Boolean) = dataSource.updateAnnounceOnConnect(enabled)
    override suspend fun setAnnounceOnDisconnect(enabled: Boolean) = dataSource.updateAnnounceOnDisconnect(enabled)
    override suspend fun setConnectionNotificationsEnabled(enabled: Boolean) = dataSource.updateConnectionNotificationsEnabled(enabled)
    override suspend fun setAutoOpenPromptOnConnect(enabled: Boolean) = dataSource.updateAutoOpenPromptOnConnect(enabled)
    override suspend fun setGesture(side: GestureSide, trigger: GestureTrigger, action: GestureAction) = dataSource.updateGesture(side, trigger, action)
    override suspend fun setEqualizerSettings(settings: EqualizerSettings) = dataSource.updateEqualizerSettings(settings)
    override suspend fun rememberDevice(name: String, address: String) = dataSource.rememberDevice(name, address)
    override suspend fun forgetDevice(address: String) = dataSource.forgetDevice(address)
    override suspend fun resetAll() = dataSource.resetAll()
}

class DeviceRepositoryImpl(
    private val bluetoothController: BluetoothController,
    private val vendorRegistry: VendorProviderRegistry
) : DeviceRepository {
    override val bluetoothSnapshot: StateFlow<BluetoothSnapshot> = bluetoothController.snapshot
    override fun startMonitoring() = bluetoothController.startMonitoring()
    override fun stopMonitoring() = bluetoothController.stopMonitoring()
    override fun refresh() = bluetoothController.refresh()
    override fun startDiscovery(): Boolean = bluetoothController.startDiscovery()
    override fun stopDiscovery() = bluetoothController.stopDiscovery()
    override fun requestBond(address: String): Result<Boolean> = bluetoothController.requestBond(address)
    override fun openSystemBluetoothSettings(): Boolean = bluetoothController.openSystemBluetoothSettings()

    override fun capabilitiesFor(device: BluetoothAudioDevice?): DeviceCapabilities {
        val provider = vendorRegistry.providerFor(device)
        return if (device != null) {
            provider.detectCapabilities(device)
        } else {
            com.omgore.nirvanaspace.domain.usecase.ResolveCapabilitiesUseCase.forStandardBluetooth(
                deviceName = null,
                hasA2dp = false,
                hasHfp = false,
                hasSingleBattery = false
            )
        }
    }

    override suspend fun applyAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult {
        return vendorRegistry.providerFor(device).setAncMode(device, mode)
    }

    override suspend fun applyGestureProfile(device: BluetoothAudioDevice, profile: GestureProfile): Result<Unit> {
        return vendorRegistry.providerFor(device).applyGestureProfile(device, profile)
    }
}

class AudioRepositoryImpl(
    private val audioController: AudioController
) : AudioRepository {
    override val audioSnapshot: StateFlow<AudioSnapshot> = audioController.snapshot
    override fun startMonitoring() = audioController.startMonitoring()
    override fun stopMonitoring() = audioController.stopMonitoring()
    override fun refresh() = audioController.refresh()
    override fun setVolume(index: Int) = audioController.setVolume(index)
    override fun setVolumeFraction(fraction: Float) = audioController.setVolumeFraction(fraction)
    override fun toggleMute() = audioController.toggleMute()
    override fun togglePlayPause() = audioController.togglePlayPause()
    override fun nextTrack() = audioController.nextTrack()
    override fun previousTrack() = audioController.previousTrack()
}
