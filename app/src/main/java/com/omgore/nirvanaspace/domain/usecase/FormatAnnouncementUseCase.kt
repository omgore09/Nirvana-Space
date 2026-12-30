package com.omgore.nirvanaspace.domain.usecase

import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode

object FormatAnnouncementUseCase {

    fun formatIncomingCall(
        mode: CallerAnnouncementMode,
        contactName: String?,
        phoneNumber: String?,
        isPrivate: Boolean = false
    ): String? {
        return when (mode) {
            CallerAnnouncementMode.OFF -> null
            CallerAnnouncementMode.GENERIC_ALERT -> "Incoming call."
            CallerAnnouncementMode.PHONE_NUMBER -> {
                val clean = phoneNumber?.trim().orEmpty()
                when {
                    isPrivate -> "Incoming call from a private number."
                    clean.isNotEmpty() -> "Incoming call from ${spellPhoneNumber(clean)}."
                    else -> "Incoming call."
                }
            }
            CallerAnnouncementMode.CALLER_NAME -> {
                val name = contactName?.trim().orEmpty()
                val number = phoneNumber?.trim().orEmpty()
                when {
                    name.isNotEmpty() -> "Incoming call from $name."
                    isPrivate -> "Incoming call from a private number."
                    number.isNotEmpty() -> "Incoming call from ${spellPhoneNumber(number)}."
                    else -> "Incoming call."
                }
            }
        }
    }

    fun formatNotification(
        appLabel: String,
        title: String?,
        text: String?
    ): String {
        val safeApp = appLabel.trim().ifEmpty { "An app" }
        val safeTitle = title?.trim().orEmpty().take(160)
        val safeText = text?.trim().orEmpty().take(160)
        return buildString {
            append("Notification from ")
            append(safeApp)
            if (safeTitle.isNotEmpty()) {
                append(": ")
                append(safeTitle)
            }
            if (safeText.isNotEmpty() && safeText != safeTitle) {
                append(". ")
                append(safeText)
            }
        }
    }

    fun formatConnectionEvent(deviceName: String?, connected: Boolean): String {
        val name = deviceName?.trim()?.takeIf { it.isNotEmpty() } ?: "Audio device"
        return if (connected) "$name connected." else "$name disconnected."
    }

    /**
     * Formats phone numbers so Google/Samsung TTS engines pronounce every digit clearly
     * with natural pauses (e.g. "+919876543210" -> "plus 9 1, 9 8 7 6 5, 4 3 2 1 0").
     */
    internal fun spellPhoneNumber(raw: String): String {
        if (raw.any { it.isLetter() }) return raw
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length < 3) return trimmed

        val prefix = if (hasPlus) "plus " else ""
        val grouped = when {
            digits.length == 10 -> {
                val first = digits.substring(0, 5).toCharArray().joinToString(" ")
                val second = digits.substring(5).toCharArray().joinToString(" ")
                "$first, $second"
            }
            digits.length == 12 && hasPlus -> {
                val cc = digits.substring(0, 2).toCharArray().joinToString(" ")
                val first = digits.substring(2, 7).toCharArray().joinToString(" ")
                val second = digits.substring(7).toCharArray().joinToString(" ")
                "$cc, $first, $second"
            }
            else -> digits.toCharArray().joinToString(" ")
        }
        return prefix + grouped
    }
}
