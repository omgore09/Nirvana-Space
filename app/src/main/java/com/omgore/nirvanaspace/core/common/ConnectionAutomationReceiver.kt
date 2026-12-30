package com.omgore.nirvanaspace.core.common

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.omgore.nirvanaspace.NirvanaSpaceApp
import com.omgore.nirvanaspace.core.notifications.NotificationHelper
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import com.omgore.nirvanaspace.domain.usecase.FormatAnnouncementUseCase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles Bluetooth ACL connect/disconnect automation events for audio devices cleanly
 * within Android's BroadcastReceiver budget using timeout + exception safety.
 */
class ConnectionAutomationReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED
        ) {
            return
        }
        val connected = action == BluetoothDevice.ACTION_ACL_CONNECTED
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return

        if (!PermissionHelper.hasBluetoothConnect(context)) return

        // Only automate for audio/wearable Bluetooth devices
        val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        val isAudioOrWearable = majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            majorClass == BluetoothClass.Device.Major.WEARABLE
        if (!isAudioOrWearable) return

        val deviceName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Audio Device"
        val deviceAddress = runCatching { device.address }.getOrNull().orEmpty()

        val app = context.applicationContext as? NirvanaSpaceApp ?: return
        val pendingResult = goAsync()
        val handler = CoroutineExceptionHandler { _, _ -> }
        CoroutineScope(Dispatchers.IO + handler).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val settings = app.container.settingsRepository.settingsFlow.first()
                    val anyAutomationEnabled = settings.connectionNotificationsEnabled ||
                        settings.announceOnConnect ||
                        settings.announceOnDisconnect ||
                        settings.autoOpenPromptOnConnect

                    if (!anyAutomationEnabled) return@withTimeoutOrNull

                    if (connected && deviceAddress.isNotBlank()) {
                        app.container.settingsRepository.rememberDevice(deviceName, deviceAddress)
                    }

                    if (settings.connectionNotificationsEnabled) {
                        NotificationHelper.postConnectionNotification(
                            context = context.applicationContext,
                            deviceName = deviceName,
                            connected = connected,
                            emphasizeOpenAction = settings.autoOpenPromptOnConnect
                        )
                    }

                    val shouldSpeak = (connected && settings.announceOnConnect) ||
                        (!connected && settings.announceOnDisconnect)
                    if (shouldSpeak) {
                        val text = FormatAnnouncementUseCase.formatConnectionEvent(deviceName, connected)
                        app.container.ttsEngine.speak(
                            text = text,
                            languageTag = settings.voiceLanguageTag,
                            speechRate = settings.voiceSpeechRate,
                            volume = settings.announcementVolume,
                            duckMedia = settings.duckMediaDuringAnnouncement,
                            respectDnd = settings.respectDnd
                        )
                    }

                    withContext(Dispatchers.Main) {
                        app.container.bluetoothController.refresh()
                        app.container.audioController.refresh()
                    }
                }
            } catch (_: Throwable) {
                // Swallow unexpected IPC/IO failures cleanly inside receiver
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}
