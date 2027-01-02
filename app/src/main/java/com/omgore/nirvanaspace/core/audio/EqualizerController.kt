package com.omgore.nirvanaspace.core.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android global-mix DSP controller (sessionId = 0) wrapping:
 * - Equalizer (multi-band gain + presets)
 * - BassBoost (0..1000)
 * - Virtualizer (spatial width 0..1000)
 * - LoudnessEnhancer (0..1000 mB, capped at +10 dB for clean headroom)
 *
 * Gracefully reports unsupported status if an OEM HAL blocks session 0 effects.
 */
class EqualizerController {

    private val lock = Any()
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attached = false
    private var currentSettings: EqualizerSettings = EqualizerSettings()

    private val _snapshot = MutableStateFlow(EqualizerSnapshot())
    val snapshot: StateFlow<EqualizerSnapshot> = _snapshot.asStateFlow()

    fun attachAndApply(settings: EqualizerSettings) {
        synchronized(lock) {
            currentSettings = settings
            if (!attached) {
                initEffectsLocked()
            }
            applySettingsLocked(settings)
            publishSnapshotLocked()
        }
    }

    fun applySettings(settings: EqualizerSettings) {
        synchronized(lock) {
            currentSettings = settings
            if (!attached) {
                initEffectsLocked()
            }
            applySettingsLocked(settings)
            publishSnapshotLocked()
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            currentSettings = currentSettings.copy(enabled = enabled)
            if (!attached) initEffectsLocked()
            applySettingsLocked(currentSettings)
            publishSnapshotLocked()
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        synchronized(lock) {
            val eq = equalizer ?: return
            val range = runCatching { eq.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
            val clamped = levelMb.coerceIn(range[0].toInt(), range[1].toInt())
            val count = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            if (bandIndex !in 0 until count) return

            val updated = currentBandLevelsLocked(eq, range[0].toInt(), range[1].toInt()).toMutableList()
            updated[bandIndex] = clamped
            currentSettings = currentSettings.copy(
                preset = EqualizerPreset.CUSTOM,
                bandLevelsMb = updated
            )
            runCatching { eq.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
            publishSnapshotLocked()
        }
    }

    fun applyPreset(preset: EqualizerPreset): List<Int> {
        synchronized(lock) {
            val eq = equalizer
            if (eq == null) {
                val levels = EqualizerMath.presetLevelsForBands(preset, 5, -1500, 1500)
                currentSettings = currentSettings.copy(preset = preset, bandLevelsMb = levels)
                publishSnapshotLocked()
                return levels
            }
            val range = runCatching { eq.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
            val count = runCatching { eq.numberOfBands.toInt() }.getOrDefault(5)
            val levels = EqualizerMath.presetLevelsForBands(preset, count, range[0].toInt(), range[1].toInt())
            currentSettings = currentSettings.copy(preset = preset, bandLevelsMb = levels)
            levels.forEachIndexed { idx, mb ->
                runCatching { eq.setBandLevel(idx.toShort(), mb.toShort()) }
            }
            publishSnapshotLocked()
            return levels
        }
    }

    fun setBassBoost(strength: Int) {
        synchronized(lock) {
            val clamped = strength.coerceIn(0, 1000)
            currentSettings = currentSettings.copy(bassBoostStrength = clamped)
            applyBassBoostLocked(currentSettings.enabled, clamped)
            publishSnapshotLocked()
        }
    }

    fun setVirtualizer(strength: Int) {
        synchronized(lock) {
            val clamped = strength.coerceIn(0, 1000)
            currentSettings = currentSettings.copy(virtualizerStrength = clamped)
            applyVirtualizerLocked(currentSettings.enabled, clamped)
            publishSnapshotLocked()
        }
    }

    fun setLoudness(gainMb: Int) {
        synchronized(lock) {
            val clamped = gainMb.coerceIn(0, MAX_LOUDNESS_MB)
            currentSettings = currentSettings.copy(loudnessGainMb = clamped)
            applyLoudnessLocked(currentSettings.enabled, clamped)
            publishSnapshotLocked()
        }
    }

    fun release() {
        synchronized(lock) {
            runCatching { equalizer?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudnessEnhancer?.release() }
            equalizer = null
            bassBoost = null
            virtualizer = null
            loudnessEnhancer = null
            attached = false
        }
    }

    private fun initEffectsLocked() {
        attached = true
        equalizer = runCatching { Equalizer(0, 0) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, 0) }.getOrNull()
        @Suppress("DEPRECATION")
        virtualizer = runCatching { Virtualizer(0, 0) }.getOrNull()
        loudnessEnhancer = runCatching { LoudnessEnhancer(0) }.getOrNull()
    }

    private fun applySettingsLocked(settings: EqualizerSettings) {
        equalizer?.let { eq ->
            val range = runCatching { eq.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
            val count = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            val targetLevels = when {
                settings.bandLevelsMb.size == count && count > 0 -> settings.bandLevelsMb
                count > 0 -> EqualizerMath.presetLevelsForBands(
                    settings.preset,
                    count,
                    range[0].toInt(),
                    range[1].toInt()
                )
                else -> emptyList()
            }
            targetLevels.forEachIndexed { idx, mb ->
                val clamped = mb.coerceIn(range[0].toInt(), range[1].toInt())
                runCatching { eq.setBandLevel(idx.toShort(), clamped.toShort()) }
            }
            runCatching { eq.enabled = settings.enabled }
        }
        applyBassBoostLocked(settings.enabled, settings.bassBoostStrength)
        applyVirtualizerLocked(settings.enabled, settings.virtualizerStrength)
        applyLoudnessLocked(settings.enabled, settings.loudnessGainMb)
    }

    private fun applyBassBoostLocked(masterEnabled: Boolean, strength: Int) {
        bassBoost?.let { bb ->
            runCatching {
                val active = masterEnabled && strength > 0
                bb.setStrength(strength.coerceIn(0, 1000).toShort())
                bb.enabled = active
            }
        }
    }

    private fun applyVirtualizerLocked(masterEnabled: Boolean, strength: Int) {
        @Suppress("DEPRECATION")
        virtualizer?.let { virt ->
            runCatching {
                val active = masterEnabled && strength > 0
                if (virt.strengthSupported) {
                    virt.setStrength(strength.coerceIn(0, 1000).toShort())
                }
                virt.enabled = active
            }
        }
    }

    private fun applyLoudnessLocked(masterEnabled: Boolean, gainMb: Int) {
        loudnessEnhancer?.let { le ->
            runCatching {
                val active = masterEnabled && gainMb > 0
                le.setTargetGain(gainMb.coerceIn(0, MAX_LOUDNESS_MB))
                le.enabled = active
            }
        }
    }

    private fun currentBandLevelsLocked(eq: Equalizer, minMb: Int, maxMb: Int): List<Int> {
        val count = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
        return List(count) { idx ->
            runCatching { eq.getBandLevel(idx.toShort()).toInt() }
                .getOrDefault(0)
                .coerceIn(minMb, maxMb)
        }
    }

    private fun publishSnapshotLocked() {
        val eq = equalizer
        val range = runCatching { eq?.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()

        val bands = if (eq != null) {
            val count = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
            List(count) { idx ->
                val centerHz = runCatching { eq.getCenterFreq(idx.toShort()) / 1000 }.getOrDefault(0)
                val levelMb = runCatching { eq.getBandLevel(idx.toShort()).toInt() }
                    .getOrDefault(0)
                    .coerceIn(minMb, maxMb)
                EqualizerBand(
                    index = idx,
                    centerFreqHz = centerHz,
                    levelMb = levelMb,
                    label = EqualizerMath.formatFrequencyLabel(centerHz)
                )
            }
        } else {
            emptyList()
        }

        val eqSupported = eq != null && bands.isNotEmpty()
        val bbSupported = bassBoost?.let { runCatching { it.strengthSupported }.getOrDefault(false) } == true
        @Suppress("DEPRECATION")
        val virtSupported = virtualizer?.let { runCatching { it.strengthSupported }.getOrDefault(false) } == true
        val loudnessSupported = loudnessEnhancer != null

        val status = when {
            !eqSupported && !bbSupported && !loudnessSupported ->
                "Global audio effects are restricted on this Android build."
            currentSettings.enabled -> "Active on global audio output."
            else -> "Ready. Turn on to shape playback audio."
        }

        _snapshot.value = EqualizerSnapshot(
            isSupported = eqSupported,
            isEnabled = currentSettings.enabled && eqSupported,
            statusMessage = status,
            preset = currentSettings.preset,
            bands = bands,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bassBoostSupported = bbSupported,
            bassBoostStrength = currentSettings.bassBoostStrength,
            virtualizerSupported = virtSupported,
            virtualizerStrength = currentSettings.virtualizerStrength,
            loudnessSupported = loudnessSupported,
            loudnessGainMb = currentSettings.loudnessGainMb
        )
    }

    companion object {
        const val MAX_LOUDNESS_MB = 1000 // +10 dB cap to keep distortion low
    }
}
