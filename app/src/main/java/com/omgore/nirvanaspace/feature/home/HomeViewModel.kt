package com.omgore.nirvanaspace.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAdapterStatus
import com.omgore.nirvanaspace.core.bluetooth.BluetoothSnapshot
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.model.DashboardSummary
import com.omgore.nirvanaspace.domain.repository.AudioRepository
import com.omgore.nirvanaspace.domain.repository.DeviceRepository
import com.omgore.nirvanaspace.domain.usecase.BatteryHealthEvaluator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val summary: DashboardSummary = DashboardSummary(
        deviceName = null,
        isConnected = false,
        connectionLabel = "Disconnected",
        leftBattery = null,
        rightBattery = null,
        caseBattery = null,
        overallBattery = null,
        audioOutputLabel = "Phone Speaker",
        ancModeLabel = "Not supported",
        ancSupported = false,
        ancMode = null,
        signalQualityLabel = "Unavailable"
    ),
    val bluetoothStatus: BluetoothAdapterStatus = BluetoothAdapterStatus.MissingPermission,
    val volumePercent: Int = 0,
    val isMuted: Boolean = false,
    val isMediaPlaying: Boolean = false,
    val isLeftCharging: Boolean = false,
    val isRightCharging: Boolean = false,
    val isCaseCharging: Boolean = false,
    val lastDeviceName: String? = null,
    val connectedAddress: String? = null,
    val activeCodecLabel: String? = null,
    val batterySource: String = "Unavailable"
)

class HomeViewModel(
    private val deviceRepository: DeviceRepository,
    private val audioRepository: AudioRepository,
    settingsFlow: StateFlow<UserSettings>,
    private val onRequestFastPairProbe: () -> Unit = {}
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        deviceRepository.bluetoothSnapshot,
        audioRepository.audioSnapshot,
        settingsFlow
    ) { bt, audio, settings ->
        mapToUiState(bt, audio, settings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun refresh() {
        deviceRepository.refresh()
        audioRepository.refresh()
        onRequestFastPairProbe()
    }

    fun toggleMute() = audioRepository.toggleMute()

    fun togglePlayPause() = audioRepository.togglePlayPause()

    fun openBluetoothSettings(): Boolean = deviceRepository.openSystemBluetoothSettings()

    private fun mapToUiState(
        bt: BluetoothSnapshot,
        audio: AudioSnapshot,
        settings: UserSettings
    ): HomeUiState {
        val connected = bt.connectedDevice
        val caps = deviceRepository.capabilitiesFor(connected)
        val connectionLabel = when {
            connected != null -> "Connected"
            bt.status is BluetoothAdapterStatus.Disabled -> "Bluetooth Off"
            bt.status is BluetoothAdapterStatus.MissingPermission -> "Permission Needed"
            bt.status is BluetoothAdapterStatus.UnsupportedHardware -> "No Bluetooth"
            else -> "Not Connected"
        }
        val signalLabel = when {
            connected?.rssiDbm != null -> "${connected.rssiDbm} dBm"
            connected != null -> "Standard Link"
            else -> "Unavailable"
        }
        val left = BatteryHealthEvaluator.sanitizePercent(connected?.battery?.leftPercent)
        val right = BatteryHealthEvaluator.sanitizePercent(connected?.battery?.rightPercent)
        val caseBatt = BatteryHealthEvaluator.sanitizePercent(connected?.battery?.casePercent)
        val overall = BatteryHealthEvaluator.sanitizePercent(connected?.battery?.overallPercent)

        // Prefer real MediaSession playing state when accessible to avoid counting TTS/system sounds as music
        val mediaPlaying = if (audio.hasMediaSessionAccess && audio.mediaInfo.hasActiveSession) {
            audio.mediaInfo.isPlaying
        } else {
            audio.isMusicActive
        }

        return HomeUiState(
            summary = DashboardSummary(
                deviceName = connected?.displayName,
                isConnected = connected != null,
                isTws = connected?.isTws == true,
                formFactorLabel = connected?.formFactorLabel ?: "Headset",
                connectionLabel = connectionLabel,
                leftBattery = left,
                rightBattery = right,
                caseBattery = caseBatt,
                overallBattery = overall,
                audioOutputLabel = audio.activeOutput.name,
                ancModeLabel = if (caps.hasHardwareAnc) "Available" else "Not supported",
                ancSupported = caps.hasHardwareAnc,
                ancMode = null,
                signalQualityLabel = signalLabel
            ),
            bluetoothStatus = bt.status,
            volumePercent = audio.volumePercent,
            isMuted = audio.isMuted,
            isMediaPlaying = mediaPlaying,
            isLeftCharging = connected?.battery?.isLeftCharging == true,
            isRightCharging = connected?.battery?.isRightCharging == true,
            isCaseCharging = connected?.battery?.isCaseCharging == true,
            lastDeviceName = settings.lastConnectedDeviceName,
            connectedAddress = connected?.address,
            activeCodecLabel = connected?.activeCodecLabel,
            batterySource = if (left != null || right != null || caseBatt != null || overall != null) {
                connected?.battery?.source ?: "Available"
            } else {
                "Unavailable"
            }
        )
    }

    class Factory(
        private val deviceRepository: DeviceRepository,
        private val audioRepository: AudioRepository,
        private val settingsFlow: StateFlow<UserSettings>,
        private val onRequestFastPairProbe: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(deviceRepository, audioRepository, settingsFlow, onRequestFastPairProbe) as T
    }
}
