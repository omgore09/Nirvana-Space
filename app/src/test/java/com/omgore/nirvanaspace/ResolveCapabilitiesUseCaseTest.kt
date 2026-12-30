package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.bluetooth.AncControlResult
import com.omgore.nirvanaspace.core.bluetooth.AncMode
import com.omgore.nirvanaspace.core.bluetooth.AudioDeviceCategory
import com.omgore.nirvanaspace.core.bluetooth.BatteryTelemetry
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.DeviceBondState
import com.omgore.nirvanaspace.core.bluetooth.DeviceConnectionState
import com.omgore.nirvanaspace.core.bluetooth.StandardBluetoothCapabilityProvider
import com.omgore.nirvanaspace.domain.model.CapabilityStatus
import com.omgore.nirvanaspace.domain.usecase.ResolveCapabilitiesUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolveCapabilitiesUseCaseTest {

    @Test
    fun standardBluetooth_reportsUnsupportedHardwareControlsHonestly() {
        val caps = ResolveCapabilitiesUseCase.forStandardBluetooth(
            deviceName = "Studio Buds",
            hasA2dp = true,
            hasHfp = true,
            hasSingleBattery = true
        )
        assertEquals(CapabilityStatus.SUPPORTED, caps.a2dpAudio)
        assertEquals(CapabilityStatus.SUPPORTED, caps.headsetCalls)
        assertEquals(CapabilityStatus.PARTIAL, caps.singleBatteryLevel)
        assertEquals(CapabilityStatus.UNSUPPORTED, caps.splitEarbudBattery)
        assertEquals(CapabilityStatus.UNSUPPORTED, caps.caseBattery)
        assertEquals(CapabilityStatus.UNSUPPORTED, caps.ancControl)
        assertEquals(CapabilityStatus.UNSUPPORTED, caps.gestureRemapping)
        assertFalse(caps.hasHardwareAnc)
        assertFalse(caps.hasHardwareGestures)
        assertFalse(caps.hasSplitBattery)
    }

    @Test
    fun standardProvider_returnsUnsupportedForAncSwitch() = runTest {
        val provider = StandardBluetoothCapabilityProvider()
        val device = BluetoothAudioDevice(
            address = "AA:BB:CC:DD:EE:FF",
            name = "Test Headset",
            alias = null,
            category = AudioDeviceCategory.HEADPHONES,
            bondState = DeviceBondState.BONDED,
            connectionState = DeviceConnectionState.CONNECTED,
            supportsA2dp = true,
            supportsHfp = true,
            supportsLeAudio = false,
            battery = BatteryTelemetry(overallPercent = 78, source = "Test")
        )
        val result = provider.setAncMode(device, AncMode.ANC)
        assertTrue(result is AncControlResult.Unsupported)
    }
}
