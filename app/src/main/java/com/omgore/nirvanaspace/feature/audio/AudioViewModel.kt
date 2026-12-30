package com.omgore.nirvanaspace.feature.audio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.omgore.nirvanaspace.core.audio.AudioSnapshot
import com.omgore.nirvanaspace.domain.repository.AudioRepository
import kotlinx.coroutines.flow.StateFlow

class AudioViewModel(
    private val audioRepository: AudioRepository
) : ViewModel() {

    val snapshot: StateFlow<AudioSnapshot> = audioRepository.audioSnapshot

    fun refresh() = audioRepository.refresh()
    fun setVolume(index: Int) = audioRepository.setVolume(index)
    fun setVolumeFraction(fraction: Float) = audioRepository.setVolumeFraction(fraction)
    fun toggleMute() = audioRepository.toggleMute()
    fun togglePlayPause() = audioRepository.togglePlayPause()
    fun nextTrack() = audioRepository.nextTrack()
    fun previousTrack() = audioRepository.previousTrack()

    class Factory(private val audioRepository: AudioRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AudioViewModel(audioRepository) as T
    }
}
