package com.omgore.nirvanaspace.feature.controls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
    val statusNotice: String? = null,
    val isErrorNotice: Boolean = false
)

class ControlsViewModel(
    private val deviceRepository: DeviceRepository,
    private val settingsRepository: SettingsRepository,
    private val settingsFlow: StateFlow<UserSettings>
) : ViewModel() {

    private val selectedSide = MutableStateFlow(GestureSide.LEFT)
    private val activeAncMode = MutableStateFlow<AncMode?>(null)
    private val statusNotice = MutableStateFlow<Pair<String, Boolean>?>(null)

    val uiState: StateFlow<ControlsUiState> = combine(
        deviceRepository.bluetoothSnapshot,
        settingsFlow,
        selectedSide,
        activeAncMode,
        statusNotice
    ) { bt, settings, side, anc, notice ->
        val device = bt.connectedDevice
        ControlsUiState(
            connectedDevice = device,
            capabilities = deviceRepository.capabilitiesFor(device),
            gestureProfile = settings.gestureProfile,
            selectedSide = side,
            activeAncMode = anc,
            statusNotice = notice?.first,
            isErrorNotice = notice?.second == true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ControlsUiState())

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
        private val settingsFlow: StateFlow<UserSettings>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ControlsViewModel(deviceRepository, settingsRepository, settingsFlow) as T
    }
}
