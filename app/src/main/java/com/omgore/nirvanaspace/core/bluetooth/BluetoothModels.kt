package com.omgore.nirvanaspace.core.bluetooth

enum class DeviceConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING
}

enum class DeviceBondState {
    NONE,
    BONDING,
    BONDED
}

enum class AudioDeviceCategory {
    HEADPHONES,
    EARBUDS,
    SPEAKER,
    CAR_AUDIO,
    WEARABLE,
    UNKNOWN
}

data class BatteryTelemetry(
    val overallPercent: Int? = null,
    val leftPercent: Int? = null,
    val rightPercent: Int? = null,
    val casePercent: Int? = null,
    val isLeftCharging: Boolean = false,
    val isRightCharging: Boolean = false,
    val isCaseCharging: Boolean = false,
    val source: String = "Unavailable"
) {
    val hasAnyLevel: Boolean
        get() = overallPercent != null || leftPercent != null || rightPercent != null || casePercent != null
}

data class BluetoothAudioDevice(
    val address: String,
    val name: String,
    val alias: String?,
    val category: AudioDeviceCategory,
    val bondState: DeviceBondState,
    val connectionState: DeviceConnectionState,
    val supportsA2dp: Boolean,
    val supportsHfp: Boolean,
    val supportsLeAudio: Boolean,
    val supportsFastPairStream: Boolean = false,
    val supportsAirohaRace: Boolean = false,
    val activeCodecLabel: String? = null,
    val rssiDbm: Int? = null,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val deviceTypeLabel: String = "Bluetooth Audio"
) {
    val displayName: String
        get() = alias?.takeIf { it.isNotBlank() } ?: name.ifBlank { "Unnamed Audio Device" }

    val isConnected: Boolean
        get() = connectionState == DeviceConnectionState.CONNECTED

    val isTws: Boolean
        get() = category == AudioDeviceCategory.EARBUDS ||
            supportsFastPairStream ||
            battery.leftPercent != null ||
            battery.rightPercent != null ||
            battery.casePercent != null

    val formFactorLabel: String
        get() = when {
            isTws -> "TWS"
            category == AudioDeviceCategory.HEADPHONES -> "Headset"
            category == AudioDeviceCategory.SPEAKER -> "Speaker"
            category == AudioDeviceCategory.CAR_AUDIO -> "Car Audio"
            category == AudioDeviceCategory.WEARABLE -> "Wearable"
            else -> "Headset"
        }
}

sealed interface BluetoothAdapterStatus {
    data object Ready : BluetoothAdapterStatus
    data object Disabled : BluetoothAdapterStatus
    data object UnsupportedHardware : BluetoothAdapterStatus
    data object MissingPermission : BluetoothAdapterStatus
}

data class BluetoothSnapshot(
    val status: BluetoothAdapterStatus = BluetoothAdapterStatus.MissingPermission,
    val pairedDevices: List<BluetoothAudioDevice> = emptyList(),
    val discoveredDevices: List<BluetoothAudioDevice> = emptyList(),
    val connectedDevice: BluetoothAudioDevice? = null,
    val isScanning: Boolean = false,
    val statusMessage: String? = null,
    val lastUpdatedMillis: Long = 0L
)
