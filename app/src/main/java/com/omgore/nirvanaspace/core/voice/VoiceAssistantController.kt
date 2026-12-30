package com.omgore.nirvanaspace.core.voice

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class VoiceUiState(
    val isListening: Boolean = false,
    val isSpeechAvailable: Boolean = true,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val rmsLevel: Float = 0f,
    val statusMessage: String? = null,
    val micPermissionGranted: Boolean = false
)

/**
 * Main-thread-safe, foreground-only speech-to-text controller with generation guards
 * and official digital assistant launch (ACTION_ASSIST first, then ACTION_VOICE_COMMAND).
 */
class VoiceAssistantController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var recognizerGeneration: Int = 0

    private val _state = MutableStateFlow(
        VoiceUiState(
            isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext),
            micPermissionGranted = PermissionHelper.hasRecordAudio(appContext)
        )
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    fun refreshPermissionState() {
        _state.update {
            it.copy(
                isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext),
                micPermissionGranted = PermissionHelper.hasRecordAudio(appContext)
            )
        }
    }

    fun startListening(languageTag: String) {
        runOnMain {
            refreshPermissionState()
            if (!PermissionHelper.hasRecordAudio(appContext)) {
                _state.update { it.copy(statusMessage = "Microphone permission is required for voice input.") }
                return@runOnMain
            }
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.update { it.copy(statusMessage = "Speech recognition service is not available on this device.") }
                return@runOnMain
            }

            destroyRecognizerOnMain(clearStatus = false)
            val generation = ++recognizerGeneration
            val speechRecognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }.getOrNull() ?: run {
                _state.update { it.copy(isListening = false, statusMessage = "Could not initialize speech recognizer.") }
                return@runOnMain
            }
            recognizer = speechRecognizer
            _state.update { it.copy(isListening = true, partialTranscript = "", statusMessage = "Starting microphone…") }

            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (generation != recognizerGeneration) return
                    _state.update { it.copy(isListening = true, statusMessage = "Listening…") }
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    if (generation != recognizerGeneration) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _state.update { it.copy(rmsLevel = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (generation != recognizerGeneration) return
                    _state.update { it.copy(rmsLevel = 0f, statusMessage = "Processing…") }
                }

                override fun onError(error: Int) {
                    if (generation != recognizerGeneration) return
                    destroyRecognizerOnMain(clearStatus = false)
                    _state.update {
                        it.copy(
                            isListening = false,
                            rmsLevel = 0f,
                            statusMessage = mapSpeechError(error)
                        )
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (generation != recognizerGeneration) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    destroyRecognizerOnMain(clearStatus = false)
                    _state.update {
                        it.copy(
                            isListening = false,
                            rmsLevel = 0f,
                            finalTranscript = text,
                            partialTranscript = "",
                            statusMessage = if (text.isNotEmpty()) "Captured transcript." else "No speech detected."
                        )
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (generation != recognizerGeneration) return
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotEmpty()) {
                        _state.update { it.copy(partialTranscript = text) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val localeTag = Locale.forLanguageTag(languageTag.ifBlank { "en-US" }).toLanguageTag()
                .takeIf { it != "und" } ?: "en-US"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }

            runCatching {
                speechRecognizer.startListening(intent)
            }.onFailure { err ->
                destroyRecognizerOnMain(clearStatus = false)
                _state.update {
                    it.copy(
                        isListening = false,
                        statusMessage = "Could not start voice input: ${err.message ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun stopListening() {
        runOnMain {
            destroyRecognizerOnMain(clearStatus = true)
        }
    }

    fun clearTranscript() {
        _state.update { it.copy(partialTranscript = "", finalTranscript = "", statusMessage = null) }
    }

    fun launchDefaultAssistant(activityContext: Activity? = null): Result<Unit> {
        val launchContext: Context = activityContext ?: appContext
        val flags = if (activityContext == null) Intent.FLAG_ACTIVITY_NEW_TASK else 0
        val assistIntent = Intent(Intent.ACTION_ASSIST).apply {
            if (flags != 0) addFlags(flags)
        }
        val voiceCommand = Intent(Intent.ACTION_VOICE_COMMAND).apply {
            if (flags != 0) addFlags(flags)
        }
        val pm = launchContext.packageManager
        val target = when {
            assistIntent.resolveActivity(pm) != null -> assistIntent
            voiceCommand.resolveActivity(pm) != null -> voiceCommand
            else -> return Result.failure(
                IllegalStateException("No default digital assistant is available on this device.")
            )
        }
        return runCatching { launchContext.startActivity(target) }
    }

    private fun destroyRecognizerOnMain(clearStatus: Boolean) {
        recognizerGeneration++
        val active = recognizer
        recognizer = null
        if (active != null) {
            runCatching { active.stopListening() }
            runCatching { active.cancel() }
            runCatching { active.destroy() }
        }
        _state.update {
            it.copy(
                isListening = false,
                rmsLevel = 0f,
                statusMessage = if (clearStatus && (it.statusMessage == "Listening…" || it.statusMessage == "Processing…" || it.statusMessage == "Starting microphone…")) {
                    null
                } else {
                    it.statusMessage
                }
            )
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
        SpeechRecognizer.ERROR_CLIENT -> "Voice capture stopped."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine is busy. Wait a moment."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard."
        else -> "Speech recognition unavailable."
    }
}
