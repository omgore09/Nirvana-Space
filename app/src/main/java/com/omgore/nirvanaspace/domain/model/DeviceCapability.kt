package com.omgore.nirvanaspace.domain.model

enum class CapabilityStatus {
    SUPPORTED,
    PARTIAL,
    UNSUPPORTED
}

data class CapabilityEntry(
    val id: String,
    val label: String,
    val status: CapabilityStatus,
    val reason: String
)

data class DeviceCapabilities(
    val deviceName: String?,
    val providerName: String,
    val a2dpAudio: CapabilityStatus,
    val headsetCalls: CapabilityStatus,
    val singleBatteryLevel: CapabilityStatus,
    val splitEarbudBattery: CapabilityStatus,
    val caseBattery: CapabilityStatus,
    val ancControl: CapabilityStatus,
    val gestureRemapping: CapabilityStatus,
    val details: List<CapabilityEntry>
) {
    val hasHardwareAnc: Boolean get() = ancControl != CapabilityStatus.UNSUPPORTED
    val hasHardwareGestures: Boolean get() = gestureRemapping != CapabilityStatus.UNSUPPORTED
    val hasSplitBattery: Boolean get() = splitEarbudBattery != CapabilityStatus.UNSUPPORTED
}
