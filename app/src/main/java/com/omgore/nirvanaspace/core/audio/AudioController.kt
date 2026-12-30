package com.omgore.nirvanaspace.core.audio

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.omgore.nirvanaspace.core.notifications.NirvanaNotificationListenerService
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Manages real Android AudioManager volume, mute, output routing inspection,
 * and MediaSession / media-key playback control with proper lifecycle & thread safety.
 */
class AudioController(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val stateLock = Any()

    @Volatile
    private var monitoringActive = false

    @Volatile
    private var activeMediaController: MediaController? = null

    private var previousVolumeBeforeMute: Int = 0
    private var receiversRegistered = false
    private var deviceCallbackRegistered = false
    private var sessionListenerRegistered = false
    private var pendingRefreshRunnable: Runnable? = null

    private val _snapshot = MutableStateFlow(AudioSnapshot())
    val snapshot: StateFlow<AudioSnapshot> = _snapshot.asStateFlow()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == VOLUME_CHANGED_ACTION || intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                refresh()
            }
        }
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshMediaSession()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshMediaSession()
        override fun onSessionDestroyed() {
            synchronized(stateLock) {
                activeMediaController = null
            }
            refreshMediaSession()
        }
    }

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindActiveController(controllers)
        refresh()
    }

    fun startMonitoring() {
        synchronized(stateLock) {
            if (monitoringActive) return
            monitoringActive = true
            if (!deviceCallbackRegistered) {
                audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
                deviceCallbackRegistered = true
            }
            if (!receiversRegistered) {
                val filter = IntentFilter().apply {
                    addAction(VOLUME_CHANGED_ACTION)
                    addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                }
                ContextCompat.registerReceiver(
                    appContext,
                    volumeReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiversRegistered = true
            }
        }
        attachMediaSessionListenerIfPermitted()
        refresh()
    }

    fun stopMonitoring() {
        synchronized(stateLock) {
            if (!monitoringActive) return
            monitoringActive = false
            pendingRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRefreshRunnable = null
            if (deviceCallbackRegistered) {
                runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
                deviceCallbackRegistered = false
            }
            if (receiversRegistered) {
                runCatching { appContext.unregisterReceiver(volumeReceiver) }
                receiversRegistered = false
            }
        }
        detachMediaSessionListener()
    }

    fun refresh() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val muted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC) || current == 0
        if (!muted && current > 0) {
            synchronized(stateLock) { previousVolumeBeforeMute = 0 }
        }

        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .map { info -> info.type to mapAudioOutput(info) }
            .distinctBy { "${it.second.typeLabel}:${it.second.name}" }

        // Query Android's real media output route on API 33+ via safe reflection (getDevicesForAttributes is @SystemApi)
        val routedMediaDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val mediaAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val method = audioManager.javaClass.getMethod(
                    "getDevicesForAttributes",
                    AudioAttributes::class.java
                )
                val list = method.invoke(audioManager, mediaAttrs) as? List<*>
                val first = list?.firstOrNull()
                if (first is AudioDeviceInfo) {
                    mapAudioOutput(first)
                } else {
                    // Match returned AudioDeviceAttributes type/address against known GET_DEVICES_OUTPUTS
                    first?.let { attr ->
                        val getType = attr.javaClass.getMethod("getType")
                        val attrType = getType.invoke(attr) as? Int
                        if (attrType != null) {
                            outputs.firstOrNull { it.first == attrType }?.second
                        } else null
                    }
                }
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        val activeOutput = routedMediaDevice
            ?: outputs.firstOrNull { it.first == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.second
            ?: outputs.firstOrNull { it.second.isWired }?.second
            ?: outputs.firstOrNull { it.second.isBluetooth }?.second
            ?: outputs.firstOrNull { it.first == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.second
            ?: outputs.firstOrNull()?.second
            ?: AudioOutputInfo("Phone Speaker", "Built-in Speaker", false, false, "System Default")

        val hasSessionSetting = PermissionHelper.hasNotificationListenerAccess(appContext)
        if (!hasSessionSetting) {
            detachMediaSessionListener()
        } else if (monitoringActive && !sessionListenerRegistered) {
            attachMediaSessionListenerIfPermitted()
        }

        val sessionUsable = hasSessionSetting && sessionListenerRegistered
        _snapshot.value = AudioSnapshot(
            currentVolume = current,
            maxVolume = max,
            isMuted = muted,
            isMusicActive = audioManager.isMusicActive,
            activeOutput = activeOutput,
            allOutputs = outputs.map { it.second },
            mediaInfo = readMediaTrackInfo(sessionUsable),
            hasMediaSessionAccess = sessionUsable
        )
    }

    fun setVolume(index: Int) {
        if (audioManager.isVolumeFixed) return
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = index.coerceIn(0, max)
        runCatching {
            if (target > 0 && audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            if (target > 0) {
                synchronized(stateLock) { previousVolumeBeforeMute = 0 }
            }
        }
        refresh()
    }

    fun setVolumeFraction(fraction: Float) {
        if (fraction.isNaN()) return
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        setVolume((fraction.coerceIn(0f, 1f) * max).roundToInt())
    }

    fun toggleMute() {
        if (audioManager.isVolumeFixed) return
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val muted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC) || current == 0
        runCatching {
            if (muted) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                    val saved = synchronized(stateLock) {
                        val v = previousVolumeBeforeMute
                        previousVolumeBeforeMute = 0
                        v
                    }
                    val restore = if (saved > 0) saved else (audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3).coerceAtLeast(1)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0)
                } else {
                    synchronized(stateLock) { previousVolumeBeforeMute = 0 }
                }
            } else {
                synchronized(stateLock) { previousVolumeBeforeMute = current }
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                // Only fall back to setStreamVolume(0) if stream still isn't muted
                if (!audioManager.isStreamMute(AudioManager.STREAM_MUSIC) &&
                    audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
                ) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                }
            }
        }
        refresh()
    }

    fun togglePlayPause() {
        val controller = activeMediaController
        val handled = if (controller != null) {
            runCatching {
                val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
                if (playing) controller.transportControls.pause() else controller.transportControls.play()
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!handled) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        scheduleDelayedRefresh(180L)
    }

    fun nextTrack() {
        val controller = activeMediaController
        val handled = if (controller != null) {
            runCatching {
                controller.transportControls.skipToNext()
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!handled) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
        scheduleDelayedRefresh(220L)
    }

    fun previousTrack() {
        val controller = activeMediaController
        val handled = if (controller != null) {
            runCatching {
                controller.transportControls.skipToPrevious()
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!handled) {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        scheduleDelayedRefresh(220L)
    }

    private fun scheduleDelayedRefresh(delayMs: Long) {
        synchronized(stateLock) {
            pendingRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
            val runnable = Runnable { refresh() }
            pendingRefreshRunnable = runnable
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
        val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
        runCatching {
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
        }
    }

    private fun attachMediaSessionListenerIfPermitted() {
        if (!PermissionHelper.hasNotificationListenerAccess(appContext)) return
        val manager = mediaSessionManager ?: return
        synchronized(stateLock) {
            if (!monitoringActive || sessionListenerRegistered) return
        }
        val component = ComponentName(appContext, NirvanaNotificationListenerService::class.java)
        val attached = runCatching {
            manager.addOnActiveSessionsChangedListener(sessionListener, component, mainHandler)
            val controllers = manager.getActiveSessions(component).orEmpty()
            bindActiveController(controllers)
            true
        }.getOrDefault(false)
        synchronized(stateLock) {
            sessionListenerRegistered = attached
        }
    }

    private fun detachMediaSessionListener() {
        val manager = mediaSessionManager
        val shouldRemove = synchronized(stateLock) {
            val reg = sessionListenerRegistered
            sessionListenerRegistered = false
            reg
        }
        if (shouldRemove && manager != null) {
            runCatching { manager.removeOnActiveSessionsChangedListener(sessionListener) }
        }
        val old = synchronized(stateLock) {
            val c = activeMediaController
            activeMediaController = null
            c
        }
        old?.let { runCatching { it.unregisterCallback(mediaCallback) } }
    }

    private fun bindActiveController(controllers: List<MediaController>?) {
        val previous = synchronized(stateLock) { activeMediaController }
        previous?.let { runCatching { it.unregisterCallback(mediaCallback) } }
        val next = controllers
            ?.firstOrNull { runCatching { it.playbackState?.state == PlaybackState.STATE_PLAYING }.getOrDefault(false) }
            ?: controllers?.firstOrNull()
        synchronized(stateLock) {
            activeMediaController = next
        }
        next?.let { runCatching { it.registerCallback(mediaCallback, mainHandler) } }
    }

    private fun refreshMediaSession() {
        val hasAccess = PermissionHelper.hasNotificationListenerAccess(appContext) && sessionListenerRegistered
        _snapshot.value = _snapshot.value.copy(
            isMusicActive = audioManager.isMusicActive,
            mediaInfo = readMediaTrackInfo(hasAccess),
            hasMediaSessionAccess = hasAccess
        )
    }

    private fun readMediaTrackInfo(hasSessionAccess: Boolean): MediaTrackInfo {
        val controller = activeMediaController
        if (!hasSessionAccess || controller == null) {
            return MediaTrackInfo(isPlaying = audioManager.isMusicActive, hasActiveSession = false)
        }
        val metadata = runCatching { controller.metadata }.getOrNull()
        val playing = runCatching { controller.playbackState?.state == PlaybackState.STATE_PLAYING }.getOrDefault(false)
        return MediaTrackInfo(
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM),
            packageName = runCatching { controller.packageName }.getOrNull(),
            isPlaying = playing,
            hasActiveSession = true
        )
    }

    private fun mapAudioOutput(info: AudioDeviceInfo): AudioOutputInfo {
        val type = info.type
        val isBluetooth = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                )) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
        val isWired = type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_USB_DEVICE

        val typeLabel = when {
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth HFP"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Audio"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE Speaker"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && type == AudioDeviceInfo.TYPE_BLE_BROADCAST -> "Bluetooth LE Broadcast"
            type == AudioDeviceInfo.TYPE_WIRED_HEADSET || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired 3.5mm"
            type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
            type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker"
            type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            else -> "Audio Output"
        }

        val rates = info.sampleRates
        val rateLabel = if (rates.isNotEmpty()) {
            val khz = rates.max() / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "${"%.1f".format(khz)} kHz"
        } else {
            "System Managed"
        }

        val name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
        return AudioOutputInfo(
            name = name,
            typeLabel = typeLabel,
            isBluetooth = isBluetooth,
            isWired = isWired,
            sampleRateLabel = rateLabel
        )
    }

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }
}
