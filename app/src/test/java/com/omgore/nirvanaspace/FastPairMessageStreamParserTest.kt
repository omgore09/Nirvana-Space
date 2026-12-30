package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.bluetooth.FastPairMessageStreamParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastPairMessageStreamParserTest {

    @Test
    fun parseBatteryFrame_decodesLeftRightCaseAndChargingFlags() {
        // Group 0x03, Code 0x03, Len 0x0003, L=85 (not chg), R=0x80|90 (chg), Case=40 (not chg)
        val packet = byteArrayOf(
            0x03, 0x03, 0x00, 0x03,
            85.toByte(),
            (0x80 or 90).toByte(),
            40.toByte()
        )
        val parsed = FastPairMessageStreamParser.parseBatteryFrame(packet)
        assertNotNull(parsed)
        assertEquals(85, parsed!!.left.percent)
        assertFalse(parsed.left.isCharging)
        assertEquals(90, parsed.right.percent)
        assertTrue(parsed.right.isCharging)
        assertEquals(40, parsed.case.percent)
        assertFalse(parsed.case.isCharging)

        val telemetry = parsed.toTelemetry()
        assertNotNull(telemetry)
        assertEquals(85, telemetry!!.overallPercent)
        assertEquals("Google Fast Pair RFCOMM", telemetry.source)
    }

    @Test
    fun parseBatteryFrame_handlesUnknownComponentsAndNoisyPrefix() {
        // Prefix bytes + Group 0x03, Code 0x03, Len 0x0003, L=0x7F (unknown), R=70, Case=0xFF (unknown+chg)
        val packet = byteArrayOf(
            0x01, 0x02,
            0x03, 0x03, 0x00, 0x03,
            0x7F,
            70.toByte(),
            0xFF.toByte()
        )
        val parsed = FastPairMessageStreamParser.parseBatteryFrame(packet)
        assertNotNull(parsed)
        assertNull(parsed!!.left.percent)
        assertEquals(70, parsed.right.percent)
        assertNull(parsed.case.percent)
        assertTrue(parsed.case.isCharging)
    }

    @Test
    fun parseBatteryFrame_returnsNullWhenIncomplete() {
        val truncated = byteArrayOf(0x03, 0x03, 0x00, 0x03, 50)
        assertNull(FastPairMessageStreamParser.parseBatteryFrame(truncated))
    }

    @Test
    fun buildAckPacket_matchesFastPairSpec() {
        val ack = FastPairMessageStreamParser.buildAckPacket(0x03, 0x03)
        assertEquals(6, ack.size)
        assertEquals("FF 01 00 02 03 03", FastPairMessageStreamParser.toHex(ack))
    }
}
