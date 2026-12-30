package com.omgore.nirvanaspace.core.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.omgore.nirvanaspace.NirvanaSpaceApp
import com.omgore.nirvanaspace.domain.usecase.FormatAnnouncementUseCase
import java.util.concurrent.ConcurrentHashMap

/**
 * Announces notifications ONLY when the user explicitly grants Notification Listener access
 * AND enables announcement toggles for specific apps inside Nirvana Space.
 * Reads cached eager StateFlow (zero main-thread runBlocking ANR risk).
 */
class NirvanaNotificationListenerService : NotificationListenerService() {

    private val appLabelCache = ConcurrentHashMap<String, String>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        if (statusBarNotification.packageName == packageName) return
        if (statusBarNotification.isOngoing) return

        val notification = statusBarNotification.notification ?: return
        // Skip grouped summary duplicates
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val app = application as? NirvanaSpaceApp ?: return
        val settings = app.container.currentSettings.value
        if (!settings.notificationAnnouncementsEnabled) return
        if (statusBarNotification.packageName !in settings.selectedNotificationPackages) return

        // Avoid reading private notifications aloud over phone speaker
        val audioSnapshot = app.container.audioController.snapshot.value
        if (!audioSnapshot.activeOutput.isBluetooth && !audioSnapshot.activeOutput.isWired) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        if (title.isNullOrBlank() && text.isNullOrBlank()) return

        val appLabel = appLabelCache.getOrPut(statusBarNotification.packageName) {
            runCatching {
                val info = packageManager.getApplicationInfo(statusBarNotification.packageName, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(statusBarNotification.packageName)
        }

        val message = FormatAnnouncementUseCase.formatNotification(appLabel, title, text)
        app.container.ttsEngine.speak(
            text = message,
            languageTag = settings.voiceLanguageTag,
            speechRate = settings.voiceSpeechRate,
            volume = settings.announcementVolume,
            duckMedia = settings.duckMediaDuringAnnouncement,
            respectDnd = settings.respectDnd
        )
    }
}
