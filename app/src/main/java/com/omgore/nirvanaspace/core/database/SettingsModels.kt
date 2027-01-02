package com.omgore.nirvanaspace.core.database

import com.omgore.nirvanaspace.core.audio.EqualizerSettings

enum class ThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class AccentPalette(val displayName: String) {
    MINT("Precision Mint"),
    CORAL("Signal Coral"),
    ICE_BLUE("Ice Blue"),
    MONOCHROME("Monochrome")
}

enum class AnimationIntensity(val displayName: String) {
    STANDARD("Standard"),
    REDUCED("Reduced"),
    OFF("Off")
}

enum class CallerAnnouncementMode(val displayName: String, val description: String) {
    CALLER_NAME("Caller Name", "Announce contact name when available, fallback to number"),
    PHONE_NUMBER("Phone Number", "Announce incoming phone number without reading contacts"),
    GENERIC_ALERT("Incoming Call Only", "Say 'Incoming call' without reading caller details"),
    OFF("Off", "Caller announcements disabled")
}

enum class GestureSide(val displayName: String) {
    LEFT("Left Earbud"),
    RIGHT("Right Earbud")
}

enum class GestureTrigger(val displayName: String) {
    SINGLE_TAP("Single Tap"),
    DOUBLE_TAP("Double Tap"),
    TRIPLE_TAP("Triple Tap"),
    LONG_PRESS("Long Press")
}

enum class GestureAction(val displayName: String) {
    PLAY_PAUSE("Play / Pause"),
    NEXT_TRACK("Next Track"),
    PREVIOUS_TRACK("Previous Track"),
    VOLUME_UP("Volume Up"),
    VOLUME_DOWN("Volume Down"),
    ACTIVATE_ASSISTANT("Activate Assistant"),
    TOGGLE_ANC("Toggle ANC Mode"),
    NONE("No Action")
}

data class GestureProfile(
    val leftSingleTap: GestureAction = GestureAction.PLAY_PAUSE,
    val leftDoubleTap: GestureAction = GestureAction.PREVIOUS_TRACK,
    val leftTripleTap: GestureAction = GestureAction.VOLUME_DOWN,
    val leftLongPress: GestureAction = GestureAction.TOGGLE_ANC,
    val rightSingleTap: GestureAction = GestureAction.PLAY_PAUSE,
    val rightDoubleTap: GestureAction = GestureAction.NEXT_TRACK,
    val rightTripleTap: GestureAction = GestureAction.VOLUME_UP,
    val rightLongPress: GestureAction = GestureAction.ACTIVATE_ASSISTANT
) {
    fun actionFor(side: GestureSide, trigger: GestureTrigger): GestureAction = when (side) {
        GestureSide.LEFT -> when (trigger) {
            GestureTrigger.SINGLE_TAP -> leftSingleTap
            GestureTrigger.DOUBLE_TAP -> leftDoubleTap
            GestureTrigger.TRIPLE_TAP -> leftTripleTap
            GestureTrigger.LONG_PRESS -> leftLongPress
        }
        GestureSide.RIGHT -> when (trigger) {
            GestureTrigger.SINGLE_TAP -> rightSingleTap
            GestureTrigger.DOUBLE_TAP -> rightDoubleTap
            GestureTrigger.TRIPLE_TAP -> rightTripleTap
            GestureTrigger.LONG_PRESS -> rightLongPress
        }
    }

    fun updated(side: GestureSide, trigger: GestureTrigger, action: GestureAction): GestureProfile =
        when (side) {
            GestureSide.LEFT -> when (trigger) {
                GestureTrigger.SINGLE_TAP -> copy(leftSingleTap = action)
                GestureTrigger.DOUBLE_TAP -> copy(leftDoubleTap = action)
                GestureTrigger.TRIPLE_TAP -> copy(leftTripleTap = action)
                GestureTrigger.LONG_PRESS -> copy(leftLongPress = action)
            }
            GestureSide.RIGHT -> when (trigger) {
                GestureTrigger.SINGLE_TAP -> copy(rightSingleTap = action)
                GestureTrigger.DOUBLE_TAP -> copy(rightDoubleTap = action)
                GestureTrigger.TRIPLE_TAP -> copy(rightTripleTap = action)
                GestureTrigger.LONG_PRESS -> copy(rightLongPress = action)
            }
        }
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.MINT,
    val animationIntensity: AnimationIntensity = AnimationIntensity.STANDARD,
    val hapticsEnabled: Boolean = true,
    val voiceLanguageTag: String = "en-US",
    val voiceSpeechRate: Float = 1.0f,
    val announcementVolume: Float = 0.85f,
    val respectDnd: Boolean = true,
    val duckMediaDuringAnnouncement: Boolean = true,
    val callerAnnouncementMode: CallerAnnouncementMode = CallerAnnouncementMode.OFF,
    val notificationAnnouncementsEnabled: Boolean = false,
    val selectedNotificationPackages: Set<String> = emptySet(),
    val announceOnConnect: Boolean = false,
    val announceOnDisconnect: Boolean = false,
    val connectionNotificationsEnabled: Boolean = false,
    val autoOpenPromptOnConnect: Boolean = false,
    val gestureProfile: GestureProfile = GestureProfile(),
    val rememberedDeviceAddresses: Set<String> = emptySet(),
    val lastConnectedDeviceName: String? = null,
    val lastConnectedDeviceAddress: String? = null,
    val equalizer: EqualizerSettings = EqualizerSettings()
)
