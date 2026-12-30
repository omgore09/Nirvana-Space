package com.omgore.nirvanaspace

import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.domain.usecase.FormatAnnouncementUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatAnnouncementUseCaseTest {

    @Test
    fun formatIncomingCall_respectsAllModes() {
        assertNull(
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.OFF,
                contactName = "Aarav",
                phoneNumber = "9876543210"
            )
        )
        assertEquals(
            "Incoming call.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.GENERIC_ALERT,
                contactName = "Aarav",
                phoneNumber = "9876543210"
            )
        )
        assertEquals(
            "Incoming call from Aarav.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.CALLER_NAME,
                contactName = "Aarav",
                phoneNumber = "9876543210"
            )
        )
        assertEquals(
            "Incoming call from 9 8 7 6 5, 4 3 2 1 0.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.CALLER_NAME,
                contactName = null,
                phoneNumber = "9876543210"
            )
        )
        assertEquals(
            "Incoming call from plus 9 1, 9 8 7 6 5, 4 3 2 1 0.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.PHONE_NUMBER,
                contactName = null,
                phoneNumber = "+91 9876543210"
            )
        )
        assertEquals(
            "Incoming call from 1-800-FLOWERS.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.PHONE_NUMBER,
                contactName = null,
                phoneNumber = "1-800-FLOWERS"
            )
        )
        assertEquals(
            "Incoming call from a private number.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.CALLER_NAME,
                contactName = null,
                phoneNumber = null,
                isPrivate = true
            )
        )
        assertEquals(
            "Incoming call.",
            FormatAnnouncementUseCase.formatIncomingCall(
                mode = CallerAnnouncementMode.PHONE_NUMBER,
                contactName = null,
                phoneNumber = ""
            )
        )
    }

    @Test
    fun formatNotification_avoidsDuplicatingLongIdenticalTitleAndText() {
        val longText = "A".repeat(200)
        assertEquals(
            "Notification from Messages: Hello",
            FormatAnnouncementUseCase.formatNotification("Messages", "Hello", "Hello")
        )
        assertEquals(
            "Notification from Mail: ${"A".repeat(160)}",
            FormatAnnouncementUseCase.formatNotification("Mail", longText, longText)
        )
        assertEquals(
            "Notification from Mail: Meeting. Starts at 3 PM",
            FormatAnnouncementUseCase.formatNotification("Mail", "Meeting", "Starts at 3 PM")
        )
    }

    @Test
    fun formatConnectionEvent_handlesFallbackName() {
        assertEquals("Galaxy Buds3 connected.", FormatAnnouncementUseCase.formatConnectionEvent("Galaxy Buds3", true))
        assertEquals("Audio device disconnected.", FormatAnnouncementUseCase.formatConnectionEvent(null, false))
    }
}
