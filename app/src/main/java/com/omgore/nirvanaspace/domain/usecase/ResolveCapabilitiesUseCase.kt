package com.omgore.nirvanaspace.domain.usecase

import com.omgore.nirvanaspace.domain.model.CapabilityEntry
import com.omgore.nirvanaspace.domain.model.CapabilityStatus
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities

object ResolveCapabilitiesUseCase {

    fun forStandardBluetooth(
        deviceName: String?,
        hasA2dp: Boolean,
        hasHfp: Boolean,
        hasSingleBattery: Boolean,
        hasLeAudio: Boolean = false
    ): DeviceCapabilities {
        val isConnected = !deviceName.isNullOrBlank()
        val a2dpStatus = if (hasA2dp) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED
        val hfpStatus = if (hasHfp) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED
        val batteryStatus = if (hasSingleBattery) CapabilityStatus.PARTIAL else CapabilityStatus.UNSUPPORTED

        val details = buildList {
            add(
                CapabilityEntry(
                    id = "a2dp",
                    label = "Media Audio (A2DP)",
                    status = a2dpStatus,
                    reason = when {
                        hasA2dp -> "Standard Bluetooth media streaming and Android volume control available."
                        !isConnected -> "Connect a Bluetooth audio device to inspect A2DP support."
                        else -> "A2DP audio profile not reported for this device."
                    }
                )
            )
            add(
                CapabilityEntry(
                    id = "hfp",
                    label = "Hands-Free Profile (HFP)",
                    status = hfpStatus,
                    reason = when {
                        hasHfp -> "Standard call audio routing supported. Call announcements use Android Telephony & TTS."
                        !isConnected -> "Connect a Bluetooth headset to inspect HFP support."
                        else -> "Hands-Free profile not reported for this device."
                    }
                )
            )
            if (hasLeAudio) {
                add(
                    CapabilityEntry(
                        id = "le_audio",
                        label = "Bluetooth LE Audio",
                        status = CapabilityStatus.SUPPORTED,
                        reason = "LE Audio profile advertised by the device (requires Android 13+ platform support)."
                    )
                )
            }
            add(
                CapabilityEntry(
                    id = "battery_overall",
                    label = "Headset Battery Level",
                    status = batteryStatus,
                    reason = when {
                        hasSingleBattery -> "Reported via Bluetooth HFP/GATT standard battery service when exposed by firmware."
                        !isConnected -> "Connect a Bluetooth audio device to check battery reporting."
                        else -> "Connected device did not expose a battery percentage through standard Android APIs."
                    }
                )
            )
            add(
                CapabilityEntry(
                    id = "battery_split",
                    label = "Per-Bud & Case Battery",
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "Requires a manufacturer-specific BLE protocol or vendor SDK integration."
                )
            )
            add(
                CapabilityEntry(
                    id = "anc",
                    label = "Hardware ANC Control",
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "Standard Android Bluetooth APIs do not expose ANC mode switching. Requires vendor integration or companion app."
                )
            )
            add(
                CapabilityEntry(
                    id = "gestures",
                    label = "Hardware Gesture Remapping",
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "Touch gesture firmware mapping requires manufacturer-specific protocol access."
                )
            )
        }

        return DeviceCapabilities(
            deviceName = deviceName,
            providerName = "Standard Android Bluetooth",
            a2dpAudio = a2dpStatus,
            headsetCalls = hfpStatus,
            singleBatteryLevel = batteryStatus,
            splitEarbudBattery = CapabilityStatus.UNSUPPORTED,
            caseBattery = CapabilityStatus.UNSUPPORTED,
            ancControl = CapabilityStatus.UNSUPPORTED,
            gestureRemapping = CapabilityStatus.UNSUPPORTED,
            details = details
        )
    }
}
