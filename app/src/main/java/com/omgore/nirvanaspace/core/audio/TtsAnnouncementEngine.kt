package com.omgore.nirvanaspace.core.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Thread-safe local Text-to-Speech engine using USAGE_ASSISTANCE_ACCESSIBILITY so muting
 * media does not silence announcements, with proper audio focus cleanup and init-failure recovery.
 */
class TtsAnnouncementEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val lock = Any()
    private val ttsAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private data class PendingUtterance(
        val text: String,
        val languageTag: String,
        val speechRate: Float,
        val volume: Float,
        val duckMedia: Boolean,
        val respectDnd: Boolean
    )

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var initGeneration = 0
    private var pendingUtterance: PendingUtterance? = null
    private var activeUtteranceId: String? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableLanguages = MutableStateFlow(
        listOf(
            "en-US" to "English (US)",
            "en-GB" to "English (UK)",
            "en-IN" to "English (India)",
            "hi-IN" to "Hindi (India)",
            "ja-JP" to "Japanese",
            "es-ES" to "Spanish",
            "de-DE" to "German"
        )
    )
    val availableLanguages: StateFlow<List<Pair<String, String>>> = _availableLanguages.asStateFlow()

    fun ensureInitialized() {
        synchronized(lock) {
            if (tts != null) return
            val generation = ++initGeneration
            var created: TextToSpeech? = null
            created = TextToSpeech(appContext) { status ->
                val toFlush: PendingUtterance?
                synchronized(lock) {
                    if (generation != initGeneration) {
                        runCatching { created?.shutdown() }
                        return@TextToSpeech
                    }
                    if (status != TextToSpeech.SUCCESS) {
                        runCatching { created?.shutdown() }
                        tts = null
                        isInitialized = false
                        pendingUtterance = null
                        return@TextToSpeech
                    }
                    isInitialized = true
                    created?.setAudioAttributes(ttsAttributes)
                    created?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            synchronized(lock) {
                                if (utteranceId == activeUtteranceId) {
                                    _isSpeaking.value = true
                                }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            handleUtteranceFinished(utteranceId)
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            handleUtteranceFinished(utteranceId)
                        }

                        @Deprecated("Deprecated in API 21")
                        override fun onError(utteranceId: String?) {
                            handleUtteranceFinished(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handleUtteranceFinished(utteranceId)
                        }
                    })
                    toFlush = pendingUtterance
                    pendingUtterance = null
                }
                toFlush?.let { req ->
                    speakInternal(req)
                }
            }
            tts = created
        }
    }

    fun speak(
        text: String,
        languageTag: String = "en-US",
        speechRate: Float = 1.0f,
        volume: Float = 0.85f,
        duckMedia: Boolean = true,
        respectDnd: Boolean = true
    ): Boolean {
        if (text.isBlank()) return false
        if (respectDnd && isDndActive()) return false

        val request = PendingUtterance(
            text = text,
            languageTag = languageTag.ifBlank { "en-US" },
            speechRate = if (speechRate.isNaN()) 1.0f else speechRate.coerceIn(0.6f, 1.8f),
            volume = if (volume.isNaN()) 0.85f else volume.coerceIn(0.1f, 1.0f),
            duckMedia = duckMedia,
            respectDnd = respectDnd
        )

        val ready: Boolean
        synchronized(lock) {
            ready = tts != null && isInitialized
            if (!ready) {
                pendingUtterance = request
            }
        }
        if (!ready) {
            ensureInitialized()
            return true
        }
        return speakInternal(request)
    }

    fun stop() {
        val engine: TextToSpeech?
        synchronized(lock) {
            engine = tts
            pendingUtterance = null
            activeUtteranceId = null
            _isSpeaking.value = false
            abandonDuckFocusLocked()
        }
        runCatching { engine?.stop() }
    }

    fun shutdown() {
        val engine: TextToSpeech?
        synchronized(lock) {
            initGeneration++
            engine = tts
            tts = null
            isInitialized = false
            pendingUtterance = null
            activeUtteranceId = null
            _isSpeaking.value = false
            abandonDuckFocusLocked()
        }
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
    }

    private fun handleUtteranceFinished(utteranceId: String?) {
        synchronized(lock) {
            if (utteranceId == null || utteranceId == activeUtteranceId) {
                activeUtteranceId = null
                _isSpeaking.value = false
                abandonDuckFocusLocked()
            }
        }
    }

    private fun speakInternal(request: PendingUtterance): Boolean {
        if (request.respectDnd && isDndActive()) return false
        val engine = synchronized(lock) { tts } ?: return false

        val utteranceId = UUID.randomUUID().toString()
        synchronized(lock) {
            val locale = Locale.forLanguageTag(request.languageTag)
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
            }
            engine.setSpeechRate(request.speechRate)
            engine.setAudioAttributes(ttsAttributes)

            abandonDuckFocusLocked()
            if (request.duckMedia) {
                requestDuckFocusLocked()
            }
            activeUtteranceId = utteranceId
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, request.volume)
        }
        val result = runCatching {
            engine.speak(request.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (result != TextToSpeech.SUCCESS) {
            handleUtteranceFinished(utteranceId)
            return false
        }
        return true
    }

    private fun isDndActive(): Boolean {
        val filter = notificationManager.currentInterruptionFilter
        return filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }

    private fun requestDuckFocusLocked() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(ttsAttributes)
            .setOnAudioFocusChangeListener { }
            .build()
        val status = runCatching { audioManager.requestAudioFocus(request) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (status == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focusRequest = request
        }
    }

    private fun abandonDuckFocusLocked() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }
}
