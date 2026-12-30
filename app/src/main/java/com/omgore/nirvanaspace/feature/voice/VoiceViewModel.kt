package com.omgore.nirvanaspace.feature.voice

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omgore.nirvanaspace.core.audio.TtsAnnouncementEngine
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.core.notifications.InstalledAppSummary
import com.omgore.nirvanaspace.core.notifications.NotificationHelper
import com.omgore.nirvanaspace.core.voice.VoiceAssistantController
import com.omgore.nirvanaspace.core.voice.VoiceUiState
import com.omgore.nirvanaspace.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoiceScreenUiState(
    val voice: VoiceUiState = VoiceUiState(),
    val settings: UserSettings = UserSettings(),
    val isSpeaking: Boolean = false,
    val availableLanguages: List<Pair<String, String>> = emptyList(),
    val selectableApps: List<InstalledAppSummary> = emptyList(),
    val actionMessage: String? = null
)

class VoiceViewModel(
    private val appContext: Context,
    private val voiceController: VoiceAssistantController,
    private val ttsEngine: TtsAnnouncementEngine,
    private val settingsRepository: SettingsRepository,
    private val settingsFlow: StateFlow<UserSettings>,
    private val onSyncCallMonitor: () -> Unit
) : ViewModel() {

    private val apps = MutableStateFlow<List<InstalledAppSummary>>(emptyList())
    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<VoiceScreenUiState> = combine(
        voiceController.state,
        settingsFlow,
        ttsEngine.isSpeaking,
        ttsEngine.availableLanguages,
        apps
    ) { voice, settings, speaking, languages, appList ->
        VoiceScreenUiState(
            voice = voice,
            settings = settings,
            isSpeaking = speaking,
            availableLanguages = languages,
            selectableApps = appList.map { it.copy(isSelected = it.packageName in settings.selectedNotificationPackages) },
            actionMessage = actionMessage.value
        )
    }.combine(actionMessage) { state, msg ->
        state.copy(actionMessage = msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VoiceScreenUiState())

    init {
        refreshSelectableApps()
    }

    fun refreshPermissions() {
        voiceController.refreshPermissionState()
        onSyncCallMonitor()
    }

    fun refreshSelectableApps() {
        viewModelScope.launch {
            val selected = settingsFlow.value.selectedNotificationPackages
            val loaded = withContext(Dispatchers.IO) {
                NotificationHelper.loadSelectableApps(appContext, selected)
            }
            apps.value = loaded
        }
    }

    fun toggleListening() {
        if (voiceController.state.value.isListening) {
            voiceController.stopListening()
        } else {
            voiceController.startListening(settingsFlow.value.voiceLanguageTag)
        }
    }

    fun clearTranscript() = voiceController.clearTranscript()

    fun speakText(text: String) {
        val s = settingsFlow.value
        val started = ttsEngine.speak(
            text = text,
            languageTag = s.voiceLanguageTag,
            speechRate = s.voiceSpeechRate,
            volume = s.announcementVolume,
            duckMedia = s.duckMediaDuringAnnouncement,
            respectDnd = s.respectDnd
        )
        if (!started) {
            actionMessage.value = "Announcement skipped (empty text, DND active, or TTS engine error)."
        }
    }

    fun stopSpeaking() = ttsEngine.stop()

    fun launchAssistant(activityContext: Activity? = null) {
        val result = voiceController.launchDefaultAssistant(activityContext)
        if (result.isFailure) {
            actionMessage.value = result.exceptionOrNull()?.message
                ?: "No default assistant available on this device."
        }
    }

    fun setCallerMode(mode: CallerAnnouncementMode) {
        viewModelScope.launch {
            settingsRepository.setCallerAnnouncementMode(mode)
            onSyncCallMonitor()
        }
    }

    fun setLanguage(tag: String) {
        viewModelScope.launch { settingsRepository.setVoiceLanguage(tag) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { settingsRepository.setVoiceSpeechRate(rate) }
    }

    fun setAnnouncementVolume(volume: Float) {
        viewModelScope.launch { settingsRepository.setAnnouncementVolume(volume) }
    }

    fun setDuckMedia(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDuckMedia(enabled) }
    }

    fun setRespectDnd(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRespectDnd(enabled) }
    }

    fun setNotificationAnnouncements(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationAnnouncementsEnabled(enabled) }
    }

    fun toggleAppPackage(packageName: String, enabled: Boolean) {
        viewModelScope.launch { settingsRepository.toggleNotificationPackage(packageName, enabled) }
    }

    fun setActionMessage(message: String) {
        actionMessage.value = message
    }

    fun clearMessage() {
        actionMessage.value = null
    }

    override fun onCleared() {
        voiceController.stopListening()
        ttsEngine.stop()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val voiceController: VoiceAssistantController,
        private val ttsEngine: TtsAnnouncementEngine,
        private val settingsRepository: SettingsRepository,
        private val settingsFlow: StateFlow<UserSettings>,
        private val onSyncCallMonitor: () -> Unit
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            VoiceViewModel(appContext, voiceController, ttsEngine, settingsRepository, settingsFlow, onSyncCallMonitor) as T
    }
}
