package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioSnapshotTest {

    @Test
    fun volumeFractionAndPercent_zeroWhenMuted() {
        val snap = AudioSnapshot(currentVolume = 9, maxVolume = 15, isMuted = true)
        assertEquals(0f, snap.volumeFraction, 0.0001f)
        assertEquals(0, snap.volumePercent)
    }

    @Test
    fun volumePercent_roundsInsteadOfTruncating() {
        val snap = AudioSnapshot(currentVolume = 1, maxVolume = 15, isMuted = false)
        assertEquals(7, snap.volumePercent)
    }
}
