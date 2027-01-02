package com.omgore.nirvanaspace.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.bluetooth.AirohaProbeReport
import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceProbe
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.BluetoothSnapshot
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import com.omgore.nirvanaspace.domain.repository.DeviceRepository
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DevicesUiState(
    val snapshot: BluetoothSnapshot = BluetoothSnapshot(),
    val rememberedAddresses: Set<String> = emptySet(),
    val actionFeedback: String? = null,
    val airohaProbeReport: AirohaProbeReport? = null,
    val isProbingAiroha: Boolean = false
)

class DevicesViewModel(
    private val deviceRepository: DeviceRepository,
    private val settingsRepository: SettingsRepository,
    settingsFlow: StateFlow<UserSettings>,
    private val airohaRaceProbe: AirohaRaceProbe? = null
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)
    private val airohaReport = MutableStateFlow<AirohaProbeReport?>(null)
    private val probingAiroha = MutableStateFlow(false)

    val uiState: StateFlow<DevicesUiState> = combine(
        deviceRepository.bluetoothSnapshot,
        settingsFlow,
        feedback,
        airohaReport,
        probingAiroha
    ) { bt, settings, message, report, isProbing ->
        DevicesUiState(
            snapshot = bt,
            rememberedAddresses = settings.rememberedDeviceAddresses,
            actionFeedback = message,
            airohaProbeReport = report,
            isProbingAiroha = isProbing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DevicesUiState())

    fun runAirohaProbe(device: BluetoothAudioDevice) {
        val probe = airohaRaceProbe ?: return
        if (probingAiroha.value) return
        viewModelScope.launch {
            probingAiroha.value = true
            airohaReport.value = null
            try {
                airohaReport.value = probe.runReadOnlyProbe(device)
            } finally {
                probingAiroha.value = false
            }
        }
    }

    fun listenAirohaEvents(device: BluetoothAudioDevice) {
        val probe = airohaRaceProbe ?: return
        if (probingAiroha.value) return
        viewModelScope.launch {
            probingAiroha.value = true
            airohaReport.value = null
            try {
                airohaReport.value = probe.listenPassively(device, listenMs = 10_000L)
            } finally {
                probingAiroha.value = false
            }
        }
    }

    fun refresh() = deviceRepository.refresh()

    fun startScan() {
        val started = deviceRepository.startDiscovery()
        feedback.value = if (started) null else deviceRepository.bluetoothSnapshot.value.statusMessage
    }

    fun stopScan() = deviceRepository.stopDiscovery()

    fun setFeedback(message: String) {
        feedback.value = message
    }

    fun pairDevice(device: BluetoothAudioDevice) {
        val result = deviceRepository.requestBond(device.address)
        feedback.value = result.fold(
            onSuccess = { started ->
                if (started) "Pairing request sent for ${device.displayName}."
                else "${device.displayName} is already pairing or paired."
            },
            onFailure = { it.message ?: "Pairing request declined by system." }
        )
    }

    fun openBluetoothSettings(): Boolean = deviceRepository.openSystemBluetoothSettings()

    fun toggleRemember(device: BluetoothAudioDevice, remembered: Boolean) {
        viewModelScope.launch {
            if (remembered) {
                settingsRepository.forgetDevice(device.address)
                feedback.value = "Removed ${device.displayName} from remembered devices."
            } else {
                settingsRepository.rememberDevice(device.displayName, device.address)
                feedback.value = "Remembered ${device.displayName}."
            }
        }
    }

    fun clearFeedback() {
        feedback.value = null
    }

    fun findDevice(address: String): BluetoothAudioDevice? {
        val snap = uiState.value.snapshot
        return snap.pairedDevices.firstOrNull { it.address == address }
            ?: snap.discoveredDevices.firstOrNull { it.address == address }
            ?: snap.connectedDevice?.takeIf { it.address == address }
    }

    fun capabilitiesFor(device: BluetoothAudioDevice?): DeviceCapabilities =
        deviceRepository.capabilitiesFor(device)

    class Factory(
        private val deviceRepository: DeviceRepository,
        private val settingsRepository: SettingsRepository,
        private val settingsFlow: StateFlow<UserSettings>,
        private val airohaRaceProbe: AirohaRaceProbe? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DevicesViewModel(deviceRepository, settingsRepository, settingsFlow, airohaRaceProbe) as T
    }
}
