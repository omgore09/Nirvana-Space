package com.omgore.nirvanaspace.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.omgore.nirvanaspace.MainActivity
import com.omgore.nirvanaspace.R
import com.omgore.nirvanaspace.core.permissions.PermissionHelper

object NotificationHelper {

    const val CHANNEL_CONNECTIONS = "nirvana_device_connections"
    const val CHANNEL_CONNECTIONS_PROMPTS = "nirvana_device_prompts"
    private const val NOTIFICATION_ID_CONNECTION = 1001

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val defaultChannel = NotificationChannel(
            CHANNEL_CONNECTIONS,
            context.getString(R.string.connection_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.connection_channel_description)
        }
        val promptChannel = NotificationChannel(
            CHANNEL_CONNECTIONS_PROMPTS,
            "Quick-Open Prompts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Heads-up prompt to open Nirvana Space when audio devices connect"
        }
        manager.createNotificationChannel(defaultChannel)
        manager.createNotificationChannel(promptChannel)
    }

    fun postConnectionNotification(
        context: Context,
        deviceName: String,
        connected: Boolean,
        emphasizeOpenAction: Boolean
    ) {
        if (!PermissionHelper.hasPostNotifications(context)) return
        ensureChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (connected) "$deviceName connected" else "$deviceName disconnected"
        val body = if (connected) {
            if (emphasizeOpenAction) "Tap to open Nirvana Space dashboard." else "Audio connection detected."
        } else {
            "Audio device link closed."
        }

        val useHigh = emphasizeOpenAction && connected
        val notification = NotificationCompat.Builder(
            context,
            if (useHigh) CHANNEL_CONNECTIONS_PROMPTS else CHANNEL_CONNECTIONS
        )
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(if (useHigh) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CONNECTION, notification)
        }
    }

    fun loadSelectableApps(context: Context, selectedPackages: Set<String>): List<InstalledAppSummary> {
        val pm = context.packageManager
        val packages = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())

        return packages
            .filter { app ->
                val isLaunchable = pm.getLaunchIntentForPackage(app.packageName) != null
                val isUserApp = (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                isLaunchable && (
                    isUserApp ||
                        app.packageName in DEFAULT_SYSTEM_MESSAGING_HINTS ||
                        app.packageName in selectedPackages
                    )
            }
            .filter { it.packageName != context.packageName }
            .map { app ->
                InstalledAppSummary(
                    packageName = app.packageName,
                    label = pm.getApplicationLabel(app).toString(),
                    isSelected = app.packageName in selectedPackages
                )
            }
            .sortedWith(
                compareByDescending<InstalledAppSummary> { it.isSelected }
                    .thenBy { it.label.lowercase() }
            )
            .take(60)
    }

    private val DEFAULT_SYSTEM_MESSAGING_HINTS = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.google.android.gm",
        "com.android.mms"
    )
}
