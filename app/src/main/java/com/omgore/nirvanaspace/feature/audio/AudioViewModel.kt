package com.omgore.nirvanaspace.feature.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import com.omgore.nirvanaspace.core.audio.EqualizerController
import com.omgore.nirvanaspace.core.audio.EqualizerPreset
import com.omgore.nirvanaspace.core.audio.EqualizerSettings
import com.omgore.nirvanaspace.core.audio.EqualizerSnapshot
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.repository.AudioRepository
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AudioViewModel(
    private val audioRepository: AudioRepository,
    private val equalizerController: EqualizerController,
    private val settingsRepository: SettingsRepository,
    private val settingsFlow: StateFlow<UserSettings>
) : ViewModel() {

    val snapshot: StateFlow<AudioSnapshot> = audioRepository.audioSnapshot
    val eqSnapshot: StateFlow<EqualizerSnapshot> = equalizerController.snapshot

    fun refresh() = audioRepository.refresh()
    fun setVolume(index: Int) = audioRepository.setVolume(index)
    fun setVolumeFraction(fraction: Float) = audioRepository.setVolumeFraction(fraction)
    fun toggleMute() = audioRepository.toggleMute()
    fun togglePlayPause() = audioRepository.togglePlayPause()
    fun nextTrack() = audioRepository.nextTrack()
    fun previousTrack() = audioRepository.previousTrack()

    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerController.setEnabled(enabled)
        persistCurrentEq(settingsFlow.value.equalizer.copy(enabled = enabled))
    }

    fun selectPreset(preset: EqualizerPreset) {
        val levels = equalizerController.applyPreset(preset)
        persistCurrentEq(
            settingsFlow.value.equalizer.copy(
                preset = preset,
                bandLevelsMb = levels
            )
        )
    }

    fun previewBandLevel(bandIndex: Int, levelMb: Int) {
        equalizerController.setBandLevel(bandIndex, levelMb)
    }

    fun commitBandLevel() {
        val snap = equalizerController.snapshot.value
        persistCurrentEq(
            settingsFlow.value.equalizer.copy(
                preset = snap.preset,
                bandLevelsMb = snap.bands.map { it.levelMb }
            )
        )
    }

    fun previewBassBoost(strength: Int) = equalizerController.setBassBoost(strength)

    fun commitBassBoost(strength: Int) {
        equalizerController.setBassBoost(strength)
        persistCurrentEq(settingsFlow.value.equalizer.copy(bassBoostStrength = strength.coerceIn(0, 1000)))
    }

    fun previewVirtualizer(strength: Int) = equalizerController.setVirtualizer(strength)

    fun commitVirtualizer(strength: Int) {
        equalizerController.setVirtualizer(strength)
        persistCurrentEq(settingsFlow.value.equalizer.copy(virtualizerStrength = strength.coerceIn(0, 1000)))
    }

    fun previewLoudness(gainMb: Int) = equalizerController.setLoudness(gainMb)

    fun commitLoudness(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, EqualizerController.MAX_LOUDNESS_MB)
        equalizerController.setLoudness(clamped)
        persistCurrentEq(settingsFlow.value.equalizer.copy(loudnessGainMb = clamped))
    }

    fun resetEqualizer() {
        val defaults = EqualizerSettings(enabled = settingsFlow.value.equalizer.enabled)
        equalizerController.applySettings(defaults)
        persistCurrentEq(defaults)
    }

    private fun persistCurrentEq(settings: EqualizerSettings) {
        viewModelScope.launch {
            settingsRepository.setEqualizerSettings(settings)
        }
    }

    class Factory(
        private val audioRepository: AudioRepository,
        private val equalizerController: EqualizerController,
        private val settingsRepository: SettingsRepository,
        private val settingsFlow: StateFlow<UserSettings>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AudioViewModel(audioRepository, equalizerController, settingsRepository, settingsFlow) as T
    }
}
