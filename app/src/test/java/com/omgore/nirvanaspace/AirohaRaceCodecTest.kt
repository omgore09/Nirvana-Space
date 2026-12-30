package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.bluetooth.AirohaRaceCodec
import com.omgore.nirvanaspace.core.bluetooth.FastPairMessageStreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirohaRaceCodecTest {

    @Test
    fun buildReadCommand_encodesLittleEndianLengthAndCommandId() {
        val getVersion = AirohaRaceCodec.buildReadCommand(AirohaRaceCodec.CMD_GET_BUILD_VERSION)
        assertEquals("05 5A 02 00 08 1E", FastPairMessageStreamParser.toHex(getVersion))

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
}
