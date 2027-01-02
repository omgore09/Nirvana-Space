package com.omgore.nirvanaspace.core.audio

import kotlin.math.roundToInt

enum class EqualizerPreset(
    val displayName: String,
    val shortLabel: String,
    /** Normalized shape across 5 canonical bands (-1f..1f). Interpolated for any device band count. */
    val curve: List<Float>
) {
    FLAT("Flat", "Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", "Bass", listOf(0.75f, 0.45f, 0.05f, 0f, 0.05f)),
    VOCAL("Vocal", "Vocal", listOf(-0.20f, 0.05f, 0.55f, 0.45f, 0.10f)),
    TREBLE("Treble", "Treble", listOf(-0.10f, 0f, 0.10f, 0.50f, 0.72f)),
    ROCK("Rock", "Rock", listOf(0.55f, 0.25f, -0.15f, 0.30f, 0.55f)),
    ELECTRONIC("Electronic", "EDM", listOf(0.70f, 0.35f, -0.10f, 0.25f, 0.65f)),
    PODCAST("Podcast", "Podcast", listOf(-0.35f, 0.10f, 0.60f, 0.35f, -0.10f)),
    CUSTOM("Custom", "Custom", listOf(0f, 0f, 0f, 0f, 0f));

    companion object {
        fun fromNameOrDefault(raw: String?): EqualizerPreset =
            raw?.let { name -> entries.firstOrNull { it.name == name } } ?: FLAT
    }
}

data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    /** Band gains in millibels (mB), aligned to device EQ bands. Empty means derive from preset. */
    val bandLevelsMb: List<Int> = emptyList(),
    /** 0..1000 matching Android BassBoost strength. */
    val bassBoostStrength: Int = 0,
    /** 0..1000 matching Android Virtualizer strength. */
    val virtualizerStrength: Int = 0,
    /** 0..1000 mB (0..+10 dB) matching Android LoudnessEnhancer target gain. */
    val loudnessGainMb: Int = 0
)

data class EqualizerBand(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
    val label: String
) {
    val levelDb: Float get() = levelMb / 100f
}

data class EqualizerSnapshot(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val statusMessage: String = "Initializing audio engine…",
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val bands: List<EqualizerBand> = emptyList(),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bassBoostSupported: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerSupported: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessSupported: Boolean = false,
    val loudnessGainMb: Int = 0
)

object EqualizerMath {

    fun formatFrequencyLabel(centerFreqHz: Int): String {
        return when {
            centerFreqHz >= 1000 -> {
                val khz = centerFreqHz / 1000.0
                if (khz >= 10.0 || khz % 1.0 == 0.0) {
                    "${khz.roundToInt()}k"
                } else {
                    "${"%.1f".format(khz)}k"
                }
            }
            else -> "${centerFreqHz}Hz"
        }
    }

    fun formatDb(levelMb: Int): String {
        val db = (levelMb / 100f)
        val rounded = (db * 10f).roundToInt() / 10f
        return when {
            rounded > 0f -> "+${if (rounded % 1f == 0f) rounded.toInt() else rounded}"
            rounded == 0f -> "0"
            else -> "${if (rounded % 1f == 0f) rounded.toInt() else rounded}"
        }
    }

    /**
     * Maps a 5-point normalized preset curve (-1..1) onto any device band count within minMb..maxMb.
     * Uses safe headroom (0.75× max range) so presets sound crisp without clipping.
     */
    fun presetLevelsForBands(
        preset: EqualizerPreset,
        bandCount: Int,
        minMb: Int,
        maxMb: Int
    ): List<Int> {
        if (bandCount <= 0) return emptyList()
        val curve = preset.curve
        val maxPos = (maxMb * 0.75f)
        val maxNeg = (minMb * 0.75f) // negative value

        return List(bandCount) { idx ->
            val t = if (bandCount == 1) 0f else idx.toFloat() / (bandCount - 1).toFloat()
            val scaledPos = t * (curve.size - 1)
            val lo = scaledPos.toInt().coerceIn(0, curve.lastIndex)
            val hi = (lo + 1).coerceIn(0, curve.lastIndex)
            val frac = scaledPos - lo
            val normalized = curve[lo] + (curve[hi] - curve[lo]) * frac
            val rawMb = if (normalized >= 0f) normalized * maxPos else (-normalized) * maxNeg
            rawMb.roundToInt().coerceIn(minMb, maxMb)
        }
    }

    fun encodeBands(levels: List<Int>): String = levels.joinToString(",")

    fun decodeBands(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }
}
