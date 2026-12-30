package com.omgore.nirvanaspace.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class NirvanaDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home),
    DEVICES("devices", "Devices", Icons.Rounded.Bluetooth),
    AUDIO("audio", "Audio", Icons.Rounded.GraphicEq),
    CONTROLS("controls", "Controls", Icons.Rounded.Tune),
    VOICE("voice", "Voice", Icons.Rounded.Mic),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings);

    companion object {
        const val DEVICE_DETAILS_ROUTE = "device_details/{address}"
        fun deviceDetailsRoute(encodedAddress: String) = "device_details/$encodedAddress"
    }
}
