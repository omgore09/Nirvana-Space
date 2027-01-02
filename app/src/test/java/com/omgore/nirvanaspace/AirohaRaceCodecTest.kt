package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceCodec
import com.omgore.nirvanaspace.core.bluetooth.FastPairMessageStreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirohaRaceCodecTest {

    @Test
    fun buildReadCommand_encodesLittleEndianLengthAndCommandId() {
        val getVersion = AirohaRaceCodec.buildReadCommand(AirohaRaceCodec.CMD_GET_BUILD_VERSION)
        assertEquals("05 5A 02 00 08 1E", FastPairMessageStreamParser.toHex(getVersion))

        val getBattery = AirohaRaceCodec.buildGetBatteryCommand()
        assertEquals("05 5A 03 00 D6 0C 00", FastPairMessageStreamParser.toHex(getBattery))

        val appState = AirohaRaceCodec.buildReadCommand(
            AirohaRaceCodec.CMD_APP_STATE_QUERY,
            byteArrayOf(0x0A)
        )
        assertEquals("05 5A 03 00 00 21 0A", FastPairMessageStreamParser.toHex(appState))
    }

    @Test
    fun parseFrames_decodesResponsePayloadAndExtractsAscii() {
        val ascii = "AB1562\u0000SDK3.2\u0000".toByteArray(Charsets.US_ASCII)
        val len = 2 + ascii.size
        val raw = byteArrayOf(
            0x05, 0x5B,
            (len and 0xFF).toByte(), 0x00,
            0x08, 0x1E
        ) + ascii
        val frames = AirohaRaceCodec.parseFrames(raw)
        assertEquals(1, frames.size)
        assertEquals(AirohaRaceCodec.CMD_GET_BUILD_VERSION, frames[0].commandId)
        assertEquals(AirohaRaceCodec.TYPE_RESPONSE, frames[0].type)
        assertTrue(frames[0].asciiStrings.contains("AB1562"))
        assertTrue(frames[0].asciiStrings.contains("SDK3.2"))
    }

    @Test
    fun parseLiveCapturedSevenFrames_decodesBatteryAndModeEvents() {
        // Exact 69-byte passive capture recorded from boAt Nirvana Space (AB1562E_SDK_V3.2.0.c14sp_1)
        val hex = (
            "05 5D 05 00 D6 0C 00 00 53 " +
                "05 5D 06 00 24 00 02 01 01 00 " +
                "05 5D 06 00 04 00 01 00 01 01 " +
                "05 5D 06 00 04 00 01 00 01 01 " +
                "05 5D 06 00 24 00 02 01 01 00 " +
                "05 5D 06 00 04 00 01 00 01 00 " +
                "05 5D 06 00 04 00 01 00 01 00"
            ).split(" ").map { it.toInt(16).toByte() }.toByteArray()

        assertEquals(69, hex.size)
        val frames = AirohaRaceCodec.parseFrames(hex)
        assertEquals(7, frames.size)

        // Frame 0: 0x0CD6 battery = 0x53 (83%)
        assertEquals(AirohaRaceCodec.CMD_GET_BATTERY, frames[0].commandId)
        assertEquals(83, AirohaRaceCodec.parseBatteryLevel(frames[0]))
        assertTrue(AirohaRaceCodec.describeFrame(frames[0]).contains("BATTERY (83%)"))

        // Frames 1 & 4: 0x0024 state change
        assertEquals(AirohaRaceCodec.CMD_STATE_CHANGE_0024, frames[1].commandId)
        assertEquals(AirohaRaceCodec.CMD_STATE_CHANGE_0024, frames[4].commandId)

        // Frames 2-3 (0x01) vs 5-6 (0x00): 0x0004 mode event toggle
        assertTrue(AirohaRaceCodec.describeFrame(frames[2]).contains("val=0x01"))
        assertTrue(AirohaRaceCodec.describeFrame(frames[5]).contains("val=0x00"))
    }

    @Test
    fun parseBatteryLevel_rejectsInvalidOrNonBatteryFrames() {
        val outOfRange = AirohaRaceCodec.RaceFrame(
            head = 0x05,
            type = 0x5D,
            commandId = AirohaRaceCodec.CMD_GET_BATTERY,
            payload = byteArrayOf(0x00, 0x00, 0x65) // 101%
        )
        assertNull(AirohaRaceCodec.parseBatteryLevel(outOfRange))

        val tooShort = AirohaRaceCodec.RaceFrame(
            head = 0x05,
            type = 0x5D,
            commandId = AirohaRaceCodec.CMD_GET_BATTERY,
            payload = byteArrayOf(0x00, 0x53)
        )
        assertNull(AirohaRaceCodec.parseBatteryLevel(tooShort))

        val wrongCmd = AirohaRaceCodec.RaceFrame(
            head = 0x05,
            type = 0x5D,
            commandId = AirohaRaceCodec.CMD_MODE_EVENT_0004,
            payload = byteArrayOf(0x01, 0x00, 0x01, 0x01)
        )
        assertNull(AirohaRaceCodec.parseBatteryLevel(wrongCmd))
    }

    @Test
    fun verifiedBoatAirohaFeatureCommands_matchCapturedBtsnoopBytes() {
        assertEquals("05 5A 03 00 23 03 08", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildGetSpatialAudioCommand()))
        assertEquals("05 5A 04 00 22 03 08 01", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetSpatialAudioCommand(true)))
        assertEquals("05 5A 04 00 22 03 08 00", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetSpatialAudioCommand(false)))

        assertEquals("05 5A 03 00 01 01 01", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildGetAdaptiveEqCommand()))
        assertEquals("05 5A 04 00 00 01 01 01", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetAdaptiveEqCommand(true)))
        assertEquals("05 5A 04 00 00 01 01 00", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetAdaptiveEqCommand(false)))

        assertEquals("05 5A 03 00 21 03 03", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildGetSpeakThroughCommand()))
        assertEquals("05 5A 04 00 20 03 03 01", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetSpeakThroughCommand(true)))
        assertEquals("05 5A 04 00 20 03 03 00", FastPairMessageStreamParser.toHex(AirohaRaceCodec.buildSetSpeakThroughCommand(false)))

        val relay = AirohaRaceCodec.buildPeerRelayCommand(AirohaRaceCodec.buildSetAdaptiveEqCommand(true))
        assertEquals("05 5A 0C 00 01 0D 05 FF 05 5A 04 00 00 01 01 01", FastPairMessageStreamParser.toHex(relay))

        val fwBytes = "05 5D 0D 00 07 1C 00 01 FF 07 34 2E 30 2E 30 2E 38"
            .split(" ").map { it.toInt(16).toByte() }.toByteArray()
        val fwFrame = AirohaRaceCodec.parseFrames(fwBytes).single()
        assertEquals("4.0.0.8", AirohaRaceCodec.parseFirmwareVersion(fwFrame))

        val spatialResp = AirohaRaceCodec.parseFrames(
            byteArrayOf(0x05, 0x5B, 0x04, 0x00, 0x23, 0x03, 0x08, 0x01)
        ).single()
        assertEquals(true, AirohaRaceCodec.parseFeatureBoolean(spatialResp, AirohaRaceCodec.CMD_FEATURE_GET_0323, AirohaRaceCodec.KEY_SPATIAL_AUDIO))
    }
}
