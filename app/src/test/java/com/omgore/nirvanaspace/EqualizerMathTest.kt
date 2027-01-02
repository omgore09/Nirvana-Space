package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.audio.EqualizerMath
import com.omgore.nirvanaspace.core.audio.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerMathTest {

    @Test
    fun formatFrequencyLabel_handlesHzAndKhzCleanly() {
        assertEquals("60Hz", EqualizerMath.formatFrequencyLabel(60))
        assertEquals("230Hz", EqualizerMath.formatFrequencyLabel(230))
        assertEquals("910Hz", EqualizerMath.formatFrequencyLabel(910))
        assertEquals("3.6k", EqualizerMath.formatFrequencyLabel(3600))
        assertEquals("14k", EqualizerMath.formatFrequencyLabel(14000))
    }

    @Test
    fun presetLevelsForBands_staysWithinSafeRangeAndShapesCurve() {
        val bass = EqualizerMath.presetLevelsForBands(EqualizerPreset.BASS_BOOST, 5, -1500, 1500)
        assertEquals(5, bass.size)
        assertTrue(bass[0] > bass[2])
        assertTrue(bass.all { it in -1500..1500 })

        val flat = EqualizerMath.presetLevelsForBands(EqualizerPreset.FLAT, 5, -1500, 1500)
        assertEquals(listOf(0, 0, 0, 0, 0), flat)
    }

    @Test
    fun encodeAndDecodeBands_roundTripsSafely() {
        val input = listOf(600, 300, 0, -200, 450)
        val encoded = EqualizerMath.encodeBands(input)
        assertEquals("600,300,0,-200,450", encoded)
        assertEquals(input, EqualizerMath.decodeBands(encoded))
        assertTrue(EqualizerMath.decodeBands("invalid,").isEmpty())
    }
}
