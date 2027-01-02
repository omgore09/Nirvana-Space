package com.omgore.nirvanaspace.feature.controls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.bluetooth.AirohaFeatureState
import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceProbe
import com.omgore.nirvanaspace.core.bluetooth.AncControlResult
import com.omgore.nirvanaspace.core.bluetooth.AncMode
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.database.GestureAction
import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.core.database.GestureSide
import com.omgore.nirvanaspace.core.database.GestureTrigger
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import com.omgore.nirvanaspace.domain.repository.DeviceRepository
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import com.omgore.nirvanaspace.domain.usecase.ResolveCapabilitiesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ControlsUiState(
    val connectedDevice: BluetoothAudioDevice? = null,
    val capabilities: DeviceCapabilities = ResolveCapabilitiesUseCase.forStandardBluetooth(
        deviceName = null,
        hasA2dp = false,
        hasHfp = false,
        hasSingleBattery = false
    ),
    val gestureProfile: GestureProfile = GestureProfile(),
    val selectedSide: GestureSide = GestureSide.LEFT,
    val activeAncMode: AncMode? = null,
    val airohaFeatures: AirohaFeatureState? = null,
    val isAirohaBusy: Boolean = false,
    val statusNotice: String? = null,
    val isErrorNotice: Boolean = false
)

class ControlsViewModel(
    private val deviceRepository: DeviceRepository,
    private val settingsRepository: SettingsRepository,
    private val settingsFlow: StateFlow<UserSettings>,
    private val airohaRaceProbe: AirohaRaceProbe? = null
) : ViewModel() {

    private val selectedSide = MutableStateFlow(GestureSide.LEFT)
    private val activeAncMode = MutableStateFlow<AncMode?>(null)
    private val airohaFeatures = MutableStateFlow<AirohaFeatureState?>(null)
    private val isAirohaBusy = MutableStateFlow(false)
    private val statusNotice = MutableStateFlow<Pair<String, Boolean>?>(null)

    private var lastLoadedAirohaAddress: String? = null

    val uiState: StateFlow<ControlsUiState> = combine(
        deviceRepository.bluetoothSnapshot,
        settingsFlow,
        selectedSide,
        activeAncMode,
        combine(airohaFeatures, isAirohaBusy, statusNotice) { f, busy, notice -> Triple(f, busy, notice) }
    ) { bt, settings, side, anc, extra ->
        val device = bt.connectedDevice
        val (features, busy, notice) = extra
        ControlsUiState(
            connectedDevice = device,
            capabilities = deviceRepository.capabilitiesFor(device),
            gestureProfile = settings.gestureProfile,
            selectedSide = side,
            activeAncMode = anc,
            airohaFeatures = features,
            isAirohaBusy = busy,
            statusNotice = notice?.first,
            isErrorNotice = notice?.second == true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ControlsUiState())

    fun syncAirohaFeaturesIfNeeded(force: Boolean = false) {
        val probe = airohaRaceProbe ?: return
        val device = deviceRepository.bluetoothSnapshot.value.connectedDevice
        if (device == null || !device.supportsAirohaRace) {
            airohaFeatures.value = null
            lastLoadedAirohaAddress = null
            return
        }
        if (!force && lastLoadedAirohaAddress == device.address && airohaFeatures.value != null) return
        if (isAirohaBusy.value) return
        lastLoadedAirohaAddress = device.address
        isAirohaBusy.value = true
        viewModelScope.launch {
            val loaded = probe.readFeatureState(device)
            if (loaded != null) {
                airohaFeatures.value = loaded
                if (force) statusNotice.value = "Synced live states from ${device.displayName}." to false
            } else if (force) {
                statusNotice.value = "Could not read Airoha feature states from ${device.displayName}." to true
            }
            isAirohaBusy.value = false
        }
    }

    fun toggleSpatialAudio(enabled: Boolean) {
        val probe = airohaRaceProbe ?: return
        val device = deviceRepository.bluetoothSnapshot.value.connectedDevice ?: return
        if (isAirohaBusy.value) return
        isAirohaBusy.value = true
        viewModelScope.launch {
            val result = probe.setSpatialAudio(device, enabled)
            result.fold(
                onSuccess = {
                    airohaFeatures.value = (airohaFeatures.value ?: AirohaFeatureState()).copy(spatialAudioEnabled = enabled)
                    statusNotice.value = "360° Spatial Audio ${if (enabled) "enabled" else "disabled"} on ${device.displayName}." to false
                },
                onFailure = { statusNotice.value = (it.message ?: "Failed to toggle 360° Spatial Audio.") to true }
            )
            isAirohaBusy.value = false
        }
    }

    fun toggleAdaptiveEq(enabled: Boolean) {
        val probe = airohaRaceProbe ?: return
        val device = deviceRepository.bluetoothSnapshot.value.connectedDevice ?: return
        if (isAirohaBusy.value) return
        isAirohaBusy.value = true
        viewModelScope.launch {
            val result = probe.setAdaptiveEq(device, enabled)
            result.fold(
                onSuccess = {
                    airohaFeatures.value = (airohaFeatures.value ?: AirohaFeatureState()).copy(adaptiveEqEnabled = enabled)
                    statusNotice.value = "Adaptive EQ ${if (enabled) "enabled" else "disabled"} on both earbuds." to false
                },
                onFailure = { statusNotice.value = (it.message ?: "Failed to toggle Adaptive EQ.") to true }
            )
            isAirohaBusy.value = false
        }
    }

    fun toggleSpeakThrough(enabled: Boolean) {
        val probe = airohaRaceProbe ?: return
        val device = deviceRepository.bluetoothSnapshot.value.connectedDevice ?: return
        if (isAirohaBusy.value) return
        isAirohaBusy.value = true
        viewModelScope.launch {
            val result = probe.setSpeakThrough(device, enabled)
            result.fold(
                onSuccess = {
                    airohaFeatures.value = (airohaFeatures.value ?: AirohaFeatureState()).copy(speakThroughEnabled = enabled)
                    statusNotice.value = "Speak-Through ${if (enabled) "enabled" else "disabled"} on ${device.displayName}." to false
                },
                onFailure = { statusNotice.value = (it.message ?: "Failed to toggle Speak-Through Mode.") to true }
            )
            isAirohaBusy.value = false
        }
    }

    fun selectSide(side: GestureSide) {
        selectedSide.value = side
    }

    fun attemptAncMode(mode: AncMode) {
        val device = deviceRepository.bluetoothSnapshot.value.connectedDevice
        if (device == null) {
            statusNotice.value = "Connect a supported audio device first. ANC cannot be applied while disconnected." to true
            return
        }
        viewModelScope.launch {
            when (val result = deviceRepository.applyAncMode(device, mode)) {
                is AncControlResult.Applied -> {
                    activeAncMode.value = result.mode
                    statusNotice.value = "${result.mode.displayName} applied." to false
                }
                is AncControlResult.Unsupported -> statusNotice.value = result.reason to true
                is AncControlResult.Failed -> statusNotice.value = result.message to true
            }
        }
    }

    fun savePreferredGesture(side: GestureSide, trigger: GestureTrigger, action: GestureAction) {
        viewModelScope.launch {
            val updatedProfile = settingsFlow.value.gestureProfile.updated(side, trigger, action)
            settingsRepository.setGesture(side, trigger, action)
            val device = deviceRepository.bluetoothSnapshot.value.connectedDevice
            val caps = deviceRepository.capabilitiesFor(device)
            if (device != null && caps.hasHardwareGestures) {
                val syncResult = deviceRepository.applyGestureProfile(device, updatedProfile)
                statusNotice.value = syncResult.fold(
                    onSuccess = { "Synced ${trigger.displayName} to ${device.displayName}." to false },
                    onFailure = { (it.message ?: "Saved locally; hardware sync failed.") to true }
                )
            } else {
                statusNotice.value = "Saved ${side.displayName} ${trigger.displayName} → ${action.displayName} locally." to false
            }
        }
    }

    fun clearNotice() {
        statusNotice.value = null
    }

    class Factory(
        private val deviceRepository: DeviceRepository,
        private val settingsRepository: SettingsRepository,
        private val settingsFlow: StateFlow<UserSettings>,
        private val airohaRaceProbe: AirohaRaceProbe? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ControlsViewModel(deviceRepository, settingsRepository, settingsFlow, airohaRaceProbe) as T
    }
}
