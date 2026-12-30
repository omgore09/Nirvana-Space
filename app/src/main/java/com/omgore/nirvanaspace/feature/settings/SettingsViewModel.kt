package com.omgore.nirvanaspace.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.database.AccentPalette
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.database.ThemeMode
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    settingsFlow: StateFlow<UserSettings>
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsFlow,
        feedback
    ) { settings, msg ->
        SettingsUiState(settings = settings, feedbackMessage = msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setAccentPalette(palette: AccentPalette) = viewModelScope.launch { settingsRepository.setAccentPalette(palette) }
    fun setAnimationIntensity(intensity: AnimationIntensity) = viewModelScope.launch { settingsRepository.setAnimationIntensity(intensity) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
    fun setAnnounceOnConnect(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAnnounceOnConnect(enabled) }
    fun setAnnounceOnDisconnect(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAnnounceOnDisconnect(enabled) }
    fun setConnectionNotifications(enabled: Boolean) = viewModelScope.launch { settingsRepository.setConnectionNotificationsEnabled(enabled) }
    fun setAutoOpenPrompt(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAutoOpenPromptOnConnect(enabled) }
    fun setRespectDnd(enabled: Boolean) = viewModelScope.launch { settingsRepository.setRespectDnd(enabled) }
    fun setDuckMedia(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDuckMedia(enabled) }

    fun setFeedback(message: String) {
        feedback.value = message
    }

    fun resetAll() = viewModelScope.launch {
        settingsRepository.resetAll()
        feedback.value = "All preferences and remembered devices reset to defaults."
    }

    fun clearFeedback() {
        feedback.value = null
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val settingsFlow: StateFlow<UserSettings>
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(settingsRepository, settingsFlow) as T
    }
}
