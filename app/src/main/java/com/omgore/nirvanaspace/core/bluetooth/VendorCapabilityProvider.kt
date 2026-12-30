package com.omgore.nirvanaspace.core.bluetooth

import com.omgore.nirvanaspace.core.database.GestureProfile
import com.omgore.nirvanaspace.domain.model.DeviceCapabilities
import com.omgore.nirvanaspace.domain.usecase.ResolveCapabilitiesUseCase

/**
 * Extension point for future manufacturer-specific Bluetooth / BLE GATT integrations
 * (e.g., Samsung Galaxy Buds, Sony, Nothing, boAt/Noise vendor protocols).
 */
interface VendorCapabilityProvider {
    val providerName: String

    fun supports(device: BluetoothAudioDevice): Boolean

    fun detectCapabilities(device: BluetoothAudioDevice): DeviceCapabilities

    suspend fun readDetailedBattery(device: BluetoothAudioDevice): BatteryTelemetry?

    suspend fun setAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult

    suspend fun applyGestureProfile(device: BluetoothAudioDevice, profile: GestureProfile): Result<Unit>
}

class StandardBluetoothCapabilityProvider : VendorCapabilityProvider {

    override val providerName: String = "Standard Android Bluetooth"

    override fun supports(device: BluetoothAudioDevice): Boolean = true

    override fun detectCapabilities(device: BluetoothAudioDevice): DeviceCapabilities {
        return ResolveCapabilitiesUseCase.forStandardBluetooth(
            deviceName = device.displayName,
            hasA2dp = device.supportsA2dp,
            hasHfp = device.supportsHfp,
            hasSingleBattery = device.battery.overallPercent != null,
            hasLeAudio = device.supportsLeAudio
        )
    }

    override suspend fun readDetailedBattery(device: BluetoothAudioDevice): BatteryTelemetry? {
        // Standard Android APIs do not expose split Left/Right/Case battery telemetry.
        return device.battery.takeIf { it.hasAnyLevel }
    }

    override suspend fun setAncMode(device: BluetoothAudioDevice, mode: AncMode): AncControlResult {
        return AncControlResult.Unsupported(
            "${device.displayName} does not expose ANC control through standard Android Bluetooth APIs. " +
                "Use the manufacturer's companion app or add a vendor protocol provider."
        )
    }

    override suspend fun applyGestureProfile(
        device: BluetoothAudioDevice,
        profile: GestureProfile
    ): Result<Unit> {
        return Result.failure(
            UnsupportedOperationException(
                "Hardware touch-gesture remapping requires a manufacturer-specific integration for ${device.displayName}."
            )
        )
    }
}

class VendorProviderRegistry(
    private val providers: List<VendorCapabilityProvider> = listOf(StandardBluetoothCapabilityProvider())
) {
    private val fallback = StandardBluetoothCapabilityProvider()

    fun providerFor(device: BluetoothAudioDevice?): VendorCapabilityProvider {
        if (device == null) return fallback
        return providers.firstOrNull { it.supports(device) } ?: fallback
    }
}
