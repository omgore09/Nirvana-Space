package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.bluetooth.AudioDeviceCategory
import com.omgore.nirvanaspace.core.bluetooth.BatteryTelemetry
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.DeviceBondState
import com.omgore.nirvanaspace.core.bluetooth.DeviceConnectionState
import com.omgore.nirvanaspace.core.design.components.BatteryDisplayMode
import com.omgore.nirvanaspace.core.design.components.resolveBatteryDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryDisplayModeTest {

    @Test
    fun resolveBatteryDisplayMode_distinguishesTwsAndHeadsetCleanly() {
        assertEquals(
            BatteryDisplayMode.DISCONNECTED,
            resolveBatteryDisplayMode(
                isConnected = false,
                isTws = true,
                leftPercent = 88,
                rightPercent = 90,
                casePercent = 21
            )
        )
        assertEquals(
            BatteryDisplayMode.TWS_SPLIT,
            resolveBatteryDisplayMode(
                isConnected = true,
                isTws = true,
                leftPercent = 88,
                rightPercent = 90,
                casePercent = 21
            )
        )
        assertEquals(
            BatteryDisplayMode.TWS_COMBINED,
            resolveBatteryDisplayMode(
                isConnected = true,
                isTws = true,
                leftPercent = null,
                rightPercent = null,
                casePercent = null
            )
        )
        assertEquals(
            BatteryDisplayMode.HEADSET_SINGLE,
            resolveBatteryDisplayMode(
                isConnected = true,
                isTws = false,
                leftPercent = null,
                rightPercent = null,
                casePercent = null
            )
        )
    }

    @Test
    fun bluetoothAudioDevice_formFactorLabelReportsTwsOrHeadset() {
        val tws = BluetoothAudioDevice(
            address = "00:11:22:33:44:55",
            name = "Nirvana Space",
            alias = null,
            category = AudioDeviceCategory.EARBUDS,
            bondState = DeviceBondState.BONDED,
            connectionState = DeviceConnectionState.CONNECTED,
            supportsA2dp = true,
            supportsHfp = true,
            supportsLeAudio = false,
            supportsFastPairStream = true,
            battery = BatteryTelemetry(leftPercent = 88, rightPercent = 90, casePercent = 21)
        )
        assertTrue(tws.isTws)
        assertEquals("TWS", tws.formFactorLabel)

        val headset = tws.copy(
            name = "Studio Headphones",
            category = AudioDeviceCategory.HEADPHONES,
            supportsFastPairStream = false,
            battery = BatteryTelemetry(overallPercent = 75)
        )
        assertFalse(headset.isTws)
        assertEquals("Headset", headset.formFactorLabel)
    }
}
