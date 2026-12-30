package com.omgore.nirvanaspace.core.audio

import android.database.Cursor
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import com.omgore.nirvanaspace.NirvanaSpaceApp
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import com.omgore.nirvanaspace.domain.usecase.FormatAnnouncementUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Official Android 10–17 (API 29–37) CallScreeningService used strictly to read the real
 * incoming phone number for caller announcements (never blocks, silences, or rejects calls).
 *
 * Requires the user to grant RoleManager.ROLE_CALL_SCREENING from the Voice screen.
 */
class NirvanaCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Immediately allow the call through untouched — never block or delay ringing.
        respondToCall(callDetails, CallResponse.Builder().build())

        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return

        val app = application as? NirvanaSpaceApp ?: return
        val settings = app.container.currentSettings.value
        if (settings.callerAnnouncementMode == CallerAnnouncementMode.OFF) return

        val presentation = callDetails.handlePresentation
        val rawNumber = when (presentation) {
            TelecomManager.PRESENTATION_RESTRICTED -> null
            TelecomManager.PRESENTATION_UNKNOWN -> null
            TelecomManager.PRESENTATION_PAYPHONE -> null
            else -> callDetails.handle?.schemeSpecificPart?.trim()?.takeIf { it.isNotEmpty() }
        }
        val carrierDisplayName = callDetails.callerDisplayName?.trim()?.takeIf { it.isNotEmpty() }

        // Tell CallStateMonitor this ringing call was handled by CallScreeningService (prevents double TTS).
        app.container.markCallAnnouncedByScreening()

        app.container.appScope.launch(Dispatchers.IO) {
            val contactName = if (
                settings.callerAnnouncementMode == CallerAnnouncementMode.CALLER_NAME &&
                rawNumber != null &&
                PermissionHelper.hasReadContacts(this@NirvanaCallScreeningService)
            ) {
                lookupContactName(rawNumber) ?: carrierDisplayName
            } else if (settings.callerAnnouncementMode == CallerAnnouncementMode.CALLER_NAME) {
                carrierDisplayName
            } else {
                null
            }

            val announcement = FormatAnnouncementUseCase.formatIncomingCall(
                mode = settings.callerAnnouncementMode,
                contactName = contactName,
                phoneNumber = rawNumber,
                isPrivate = presentation == TelecomManager.PRESENTATION_RESTRICTED
            ) ?: return@launch

            app.container.ttsEngine.speak(
                text = announcement,
                languageTag = settings.voiceLanguageTag,
                speechRate = settings.voiceSpeechRate,
                volume = settings.announcementVolume,
                duckMedia = settings.duckMediaDuringAnnouncement,
                respectDnd = settings.respectDnd
            )
        }
    }

    private fun lookupContactName(phoneNumber: String): String? {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(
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
