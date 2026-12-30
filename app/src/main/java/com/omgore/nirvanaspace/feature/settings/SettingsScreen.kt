package com.omgore.nirvanaspace.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.BuildConfig
import com.omgore.nirvanaspace.core.database.AccentPalette
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.database.ThemeMode
import com.omgore.nirvanaspace.core.design.AccentCoral
import com.omgore.nirvanaspace.core.design.AccentCoralLight
import com.omgore.nirvanaspace.core.design.AccentIceBlue
import com.omgore.nirvanaspace.core.design.AccentIceBlueLight
import com.omgore.nirvanaspace.core.design.AccentMint
import com.omgore.nirvanaspace.core.design.AccentMintLight
import com.omgore.nirvanaspace.core.design.AccentMonochrome
import com.omgore.nirvanaspace.core.design.AccentMonochromeLight
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.permissions.PermissionHelper

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.isNotEmpty() && grants.values.all { it }) {
            viewModel.setConnectionNotifications(true)
        } else if (grants.isNotEmpty()) {
            viewModel.setFeedback("Notification permission denied. Enable notifications in App Settings for connection alerts.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "PREFERENCES",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.accent
                )
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (state.feedbackMessage != null) {
            item(key = "feedback") {
                PermissionBanner(
                    title = "Updated",
                    description = state.feedbackMessage.orEmpty(),
                    icon = Icons.Rounded.Info,
                    actionLabel = "Dismiss",
                    onAction = { viewModel.clearFeedback() }
                )
            }
        }

        item(key = "appearance") {
            NirvanaCard(cornerRadius = 26.dp) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text("Theme", style = MaterialTheme.typography.labelSmall, color = extras.textSecondary)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                            selected = state.settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) }
                        ) {
                            Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Accent Color", style = MaterialTheme.typography.labelSmall, color = extras.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentPalette.entries.forEach { palette ->
                        val color = if (extras.isDark) {
                            when (palette) {
                                AccentPalette.MINT -> AccentMint
                                AccentPalette.CORAL -> AccentCoral
                                AccentPalette.ICE_BLUE -> AccentIceBlue
                                AccentPalette.MONOCHROME -> AccentMonochrome
                            }
                        } else {
                            when (palette) {
                                AccentPalette.MINT -> AccentMintLight
                                AccentPalette.CORAL -> AccentCoralLight
                                AccentPalette.ICE_BLUE -> AccentIceBlueLight
                                AccentPalette.MONOCHROME -> AccentMonochromeLight
                            }
                        }
                        val shortLabel = when (palette) {
                            AccentPalette.MINT -> "Mint"
                            AccentPalette.CORAL -> "Coral"
                            AccentPalette.ICE_BLUE -> "Ice"
                            AccentPalette.MONOCHROME -> "Mono"
                        }
                        val selected = state.settings.accentPalette == palette
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = "${palette.displayName} accent" }
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { viewModel.setAccentPalette(palette) }
                                ),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) extras.surfaceElevated else extras.surfaceLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) color else extras.border
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) color else extras.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Animation Intensity", style = MaterialTheme.typography.labelSmall, color = extras.textSecondary)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AnimationIntensity.entries.forEachIndexed { idx, intensity ->
                        val label = if (intensity == AnimationIntensity.STANDARD) "Normal" else intensity.displayName
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(idx, AnimationIntensity.entries.size),
                            selected = state.settings.animationIntensity == intensity,
                            onClick = { viewModel.setAnimationIntensity(intensity) }
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Subtle tactile confirmation on quick controls",
                    checked = state.settings.hapticsEnabled,
                    onCheckedChange = { viewModel.setHapticsEnabled(it) }
                )
            }
        }

        item(key = "automation") {
            NirvanaCard(cornerRadius = 26.dp) {
                Text("Connection Automation", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SettingsToggleRow(
                    title = "Connection Notifications",
                    subtitle = "Show status alert when Bluetooth audio connects",
                    checked = state.settings.connectionNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !PermissionHelper.hasPostNotifications(context)) {
                            val perms = PermissionHelper.notificationPostPermissions()
                            if (perms.isNotEmpty()) {
                                notificationPermLauncher.launch(perms)
                            } else {
                                viewModel.setConnectionNotifications(true)
                            }
                        } else {
                            viewModel.setConnectionNotifications(enabled)
                        }
                    }
                )
                HorizontalDivider(color = extras.border.copy(alpha = 0.5f))
                SettingsToggleRow(
                    title = "Welcome Announcement",
                    subtitle = "Speak device name on connect via TTS",
                    checked = state.settings.announceOnConnect,
                    onCheckedChange = { viewModel.setAnnounceOnConnect(it) }
                )
                HorizontalDivider(color = extras.border.copy(alpha = 0.5f))
                SettingsToggleRow(
                    title = "Disconnect Announcement",
                    subtitle = "Speak device name when disconnected",
                    checked = state.settings.announceOnDisconnect,
                    onCheckedChange = { viewModel.setAnnounceOnDisconnect(it) }
                )
                HorizontalDivider(color = extras.border.copy(alpha = 0.5f))
                SettingsToggleRow(
                    title = "Quick-Open Prompt",
                    subtitle = "Heads-up notification opens dashboard on tap",
                    checked = state.settings.autoOpenPromptOnConnect,
                    onCheckedChange = { viewModel.setAutoOpenPrompt(it) }
                )
            }
        }

        item(key = "privacy") {
            NirvanaCard(cornerRadius = 26.dp) {
                Text("System & Privacy", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "All preferences, remembered devices, and gesture profiles remain strictly on your device in Jetpack DataStore. Cloud backup is disabled and no personal data is transmitted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { PermissionHelper.openBluetoothSettings(context) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Bluetooth", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { PermissionHelper.openNotificationListenerSettings(context) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Listeners", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { PermissionHelper.openAppDetailsSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("App Permissions & Privacy")
                }
            }
        }

        item(key = "about") {
            NirvanaCard(cornerRadius = 26.dp) {
                Text("About Nirvana Space", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.accent
                )
                Text(
                    text = "Package: ${BuildConfig.APPLICATION_ID}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textTertiary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Minimal headphone companion built with Kotlin, Jetpack Compose, Material 3, and honest Android Bluetooth integrations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.statusError),
                    border = BorderStroke(1.dp, extras.statusError.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Reset All Preferences")
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Nirvana Space?") },
            text = { Text("This clears all saved appearance, voice, gesture, automation preferences, and remembered devices.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    viewModel.resetAll()
                }) {
                    Text("Reset", color = extras.statusError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val extras = NirvanaTheme.extras
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
