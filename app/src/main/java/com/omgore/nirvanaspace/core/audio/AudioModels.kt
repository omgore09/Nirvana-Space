package com.omgore.nirvanaspace.core.audio

import kotlin.math.roundToInt

data class MediaTrackInfo(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val packageName: String? = null,
    val isPlaying: Boolean = false,
    val hasActiveSession: Boolean = false
)

data class AudioOutputInfo(
    val name: String,
    val typeLabel: String,
    val isBluetooth: Boolean,
    val isWired: Boolean,
    val sampleRateLabel: String
)

data class AudioSnapshot(
    val currentVolume: Int = 0,
    val maxVolume: Int = 15,
    val isMuted: Boolean = false,
    val isMusicActive: Boolean = false,
    val activeOutput: AudioOutputInfo = AudioOutputInfo(
        name = "Phone Speaker",
        typeLabel = "Built-in Speaker",
        isBluetooth = false,
        isWired = false,
        sampleRateLabel = "System Default"
    ),
    val allOutputs: List<AudioOutputInfo> = emptyList(),
    val mediaInfo: MediaTrackInfo = MediaTrackInfo(),
    val hasMediaSessionAccess: Boolean = false
) {
    val volumeFraction: Float
        get() = when {
            isMuted || maxVolume <= 0 -> 0f
            else -> (currentVolume.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        }
    val volumePercent: Int
        get() = (volumeFraction * 100f).roundToInt()
}
