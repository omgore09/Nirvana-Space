package com.omgore.nirvanaspace.core.bluetooth

import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.domain.model.CapabilityEntry
import com.omgore.nirvanaspace.domain.model.CapabilityStatus
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities

/**
 * Universal VendorCapabilityProvider for ANY headset or TWS earbud exposing the
 * Airoha RACE RFCOMM UUID (00000000-0000-0000-0099-aabbccddeeff).
 *
 * Verified live behavior (strictly read-only):
 * - Build version query (0x1E08)
 * - Battery query / indication decoding (0x0CD6)
 * - Passive indication decoding (0x0901, 0x0024, 0x0004)
 *
 * Safety & honesty:
 * - Does NOT send unverified TX write commands to toggle ANC/Ambient/Off.
 * - Reports ANC as unsupported until exact verified TX opcodes are added.
 */
class AirohaRaceVendorProvider(
    private val raceProbe: AirohaRaceProbe
) : VendorCapabilityProvider {

    override val providerName: String = "Airoha RACE (Read-Only)"

    override fun supports(device: BluetoothAudioDevice): Boolean = device.supportsAirohaRace

    override fun detectCapabilities(device: BluetoothAudioDevice): DeviceCapabilities {
        val standard = StandardBluetoothCapabilityProvider().detectCapabilities(device)
        val hasBattery = device.battery.overallPercent != null

        val updatedDetails = standard.details.map { entry ->
            when (entry.id) {
                "battery_single" -> CapabilityEntry(
                    id = entry.id,
                    label = entry.label,
                    status = if (hasBattery) CapabilityStatus.SUPPORTED else CapabilityStatus.PARTIAL,
                    reason = if (hasBattery) {
                        "Live battery level read via ${device.battery.source}."
                    } else {
                        "Airoha RACE battery query (0x0CD6) supported; connect device to read live level."
                    }
                )
                "anc" -> CapabilityEntry(
                    id = entry.id,
                    label = entry.label,
                    status = CapabilityStatus.UNSUPPORTED,
                    reason = "360° Spatial Audio (0x0322), Adaptive EQ (0x0100), and Speak-Through (0x0320) are live under Controls; ANC/Ambient TX opcodes were not emitted in the capture."
                )
                else -> entry
            }
        } + CapabilityEntry(
            id = "airoha_race",
            label = "Airoha RACE Protocol",
            status = CapabilityStatus.SUPPORTED,
            reason = "UUID 00000000-0000-0000-0099-aabbccddeeff detected. Read-only firmware probe (0x1E08), battery (0x0CD6), and passive event capture available."
        )

        return standard.copy(
            providerName = providerName,
            singleBatteryLevel = if (hasBattery) CapabilityStatus.SUPPORTED else CapabilityStatus.PARTIAL,
            details = updatedDetails
        )
    }

    override suspend fun readDetailedBattery(device: BluetoothAudioDevice): BatteryTelemetry? {
        val pct = raceProbe.readBatteryPercent(device) ?: return null
        return BatteryTelemetry(
            overallPercent = pct,
            source = "Airoha RACE (0x0CD6)"
        )
    }

    override suspend fun setAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult {
        return AncControlResult.Unsupported(
            "${device.displayName} exposes Airoha RACE (00000099-...), and passive mode events (0x0024 / 0x0004) were observed, " +
                "but verified TX opcodes are required to safely switch ANC / Ambient / Off from the app. " +
                "Use the official companion app with Bluetooth HCI snoop log (adb bugreport) to verify the exact TX frames."
        )
    }

    override suspend fun applyGestureProfile(
        device: BluetoothAudioDevice,
        profile: GestureProfile
    ): Result<Unit> {
        return Result.failure(
            UnsupportedOperationException(
                "Hardware touch-gesture remapping requires verified Airoha write opcodes for ${device.displayName}."
            )
        )
    }
}
