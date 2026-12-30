package com.omgore.nirvanaspace.core.audio

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.database.UserSettings
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import com.omgore.nirvanaspace.domain.usecase.FormatAnnouncementUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

/**
 * Monitors incoming call state using modern TelephonyCallback on API 31+
 * and PhoneStateListener as fallback on API 29-30.
 *
 * When RoleManager.ROLE_CALL_SCREENING is granted, NirvanaCallScreeningService provides the real
 * incoming phone number and announces first; CallStateMonitor waits briefly and only falls back
 * if screening did not announce.
 */
class CallStateMonitor(
    context: Context,
    private val ttsEngine: TtsAnnouncementEngine,
    private val settingsProvider: () -> UserSettings,
    private val scope: CoroutineScope,
    private val wasRecentlyAnnouncedByScreening: () -> Boolean = { false }
) {
    private val appContext = context.applicationContext
    private val telephonyManager =
        appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private var isRegistered = false
    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    private var lastAnnouncedState = TelephonyManager.CALL_STATE_IDLE

    fun syncWithSettings(settings: UserSettings) {
        val shouldMonitor = settings.callerAnnouncementMode != CallerAnnouncementMode.OFF &&
            PermissionHelper.hasReadPhoneState(appContext)
        if (shouldMonitor) start() else stop()
    }

    fun start() {
        val manager = telephonyManager ?: return
        if (isRegistered || !PermissionHelper.hasReadPhoneState(appContext)) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                registerModernCallback(manager)
            } else {
                registerLegacyListener(manager)
            }
            isRegistered = true
        }
    }

    fun stop() {
        val manager = telephonyManager ?: return
        if (!isRegistered) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let {
                    manager.unregisterTelephonyCallback(it)
                }
                telephonyCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyListener?.let { manager.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyListener = null
            }
        }
        isRegistered = false
        lastAnnouncedState = TelephonyManager.CALL_STATE_IDLE
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerModernCallback(manager: TelephonyManager) {
        val executor = Executor { command -> appContext.mainExecutor.execute(command) }
        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                handleCallState(state, incomingNumber = null)
            }
        }
        telephonyCallback = callback
        manager.registerTelephonyCallback(executor, callback)
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener(manager: TelephonyManager) {
        val listener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handleCallState(state, phoneNumber)
            }
        }
        legacyListener = listener
        manager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    private fun handleCallState(state: Int, incomingNumber: String?) {
        if (state == TelephonyManager.CALL_STATE_RINGING &&
            lastAnnouncedState != TelephonyManager.CALL_STATE_RINGING
        ) {
            val settings = settingsProvider()
            scope.launch(Dispatchers.IO) {
                // Give NirvanaCallScreeningService a short head start when Caller ID role is held
                if (PermissionHelper.hasCallScreeningRole(appContext)) {
                    delay(650L)
                    if (wasRecentlyAnnouncedByScreening()) return@launch
                }

                // If Android gave us no number (API 31+ without CallScreening role), announce cleanly
                // instead of saying "unknown caller".
                if (incomingNumber.isNullOrBlank()) {
                    if (settings.callerAnnouncementMode == CallerAnnouncementMode.OFF) return@launch
                    ttsEngine.speak(
                        text = "Incoming call.",
                        languageTag = settings.voiceLanguageTag,
                        speechRate = settings.voiceSpeechRate,
                        volume = settings.announcementVolume,
                        duckMedia = settings.duckMediaDuringAnnouncement,
                        respectDnd = settings.respectDnd
                    )
                    return@launch
                }

                val resolvedName = if (
                    settings.callerAnnouncementMode == CallerAnnouncementMode.CALLER_NAME &&
                    PermissionHelper.hasReadContacts(appContext)
                ) {
                    lookupContactName(incomingNumber)
                } else {
                    null
                }
                val announcement = FormatAnnouncementUseCase.formatIncomingCall(
                    mode = settings.callerAnnouncementMode,
                    contactName = resolvedName,
                    phoneNumber = incomingNumber
                )
                if (announcement != null) {
                    ttsEngine.speak(
                        text = announcement,
                        languageTag = settings.voiceLanguageTag,
                        speechRate = settings.voiceSpeechRate,
                        volume = settings.announcementVolume,
                        duckMedia = settings.duckMediaDuringAnnouncement,
                        respectDnd = settings.respectDnd
                    )
                }
            }
        }
        lastAnnouncedState = state
    }

    private fun lookupContactName(phoneNumber: String): String? {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        var cursor: Cursor? = null
        return try {
            cursor = appContext.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else null
        } catch (_: Throwable) {
            null
        } finally {
            cursor?.close()
        }
    }
}
