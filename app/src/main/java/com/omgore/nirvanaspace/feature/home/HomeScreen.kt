package com.omgore.nirvanaspace.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAdapterStatus
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.BatteryTelemetryRow
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.core.permissions.PermissionHelper

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToDevices: () -> Unit,
    onNavigateToAudio: () -> Unit,
    onNavigateToControls: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        viewModel.refresh()
        if (grants.isNotEmpty() && grants.values.any { !it }) {
            PermissionHelper.openAppDetailsSettings(context)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimal brand header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "NIRVANA SPACE",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.accent
                    )
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = {
                        if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.refresh()
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }
        }

        // Contextual Bluetooth Permission / Disabled Prompt
        if (state.bluetoothStatus is BluetoothAdapterStatus.MissingPermission) {
            item(key = "bt_permission") {
                PermissionBanner(
                    title = "Nearby Devices access needed",
                    description = "Grant Bluetooth permission to display connected devices and battery levels.",
                    icon = Icons.Rounded.Bluetooth,
                    actionLabel = "Grant",
                    onAction = {
                        val perms = PermissionHelper.bluetoothConnectPermissions()
                        if (perms.isNotEmpty()) btPermissionLauncher.launch(perms) else viewModel.refresh()
                    }
                )
            }
        } else if (state.bluetoothStatus is BluetoothAdapterStatus.Disabled) {
            item(key = "bt_disabled") {
                PermissionBanner(
                    title = "Bluetooth is turned off",
                    description = "Enable Bluetooth in system settings to monitor connected audio devices.",
                    icon = Icons.Rounded.BluetoothDisabled,
                    tint = extras.statusWarning,
                    actionLabel = "Bluetooth Settings",
                    onAction = { viewModel.openBluetoothSettings() }
                )
            }
        } else if (state.bluetoothStatus is BluetoothAdapterStatus.UnsupportedHardware) {
            item(key = "bt_unsupported") {
                PermissionBanner(
                    title = "Bluetooth unavailable",
                    description = "This device does not report Bluetooth hardware. Audio controls remain active.",
                    icon = Icons.Rounded.BluetoothDisabled,
                    tint = extras.statusInactive
                )
            }
        }

        // Clean top Battery + Connected Device card (no big animated hero graphic)
        item(key = "battery") {
            val hasAnyBattery = state.summary.overallBattery != null ||
                state.summary.leftBattery != null ||
                state.summary.rightBattery != null ||
                state.summary.caseBattery != null
            val hasSplit = state.summary.leftBattery != null ||
                state.summary.rightBattery != null ||
                state.summary.caseBattery != null

            NirvanaCard(
                highlighted = state.summary.isConnected,
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(18.dp)
            ) {
                // Compact connection + device name line right above battery rings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.summary.isConnected) extras.statusConnected else extras.statusInactive
                                )
                        )
                        Text(
                            text = if (state.summary.isConnected) {
                                "Connected · ${state.summary.deviceName ?: "Audio Device"}"
                            } else {
                                state.summary.connectionLabel
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.summary.isConnected) {
                        StatusPill(
                            label = state.summary.formFactorLabel,
                            dotColor = extras.accent
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                BatteryTelemetryRow(
                    isConnected = state.summary.isConnected,
                    isTws = state.summary.isTws,
                    leftPercent = state.summary.leftBattery,
                    rightPercent = state.summary.rightBattery,
                    casePercent = state.summary.caseBattery,
                    overallPercent = state.summary.overallBattery,
                    isLeftCharging = state.isLeftCharging,
                    isRightCharging = state.isRightCharging,
                    isCaseCharging = state.isCaseCharging
                )

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            !state.summary.isConnected -> state.lastDeviceName?.let { "Last seen: $it" } ?: "No device connected"
                            hasSplit -> "Left, Right & Case"
                            !hasAnyBattery -> "Battery unavailable"
                            state.summary.isTws -> "Combined TWS level"
                            else -> "Headset battery"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.textTertiary
                    )
                    if (hasAnyBattery) {
                        Text(
                            text = state.batterySource,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!state.summary.isConnected && state.bluetoothStatus is BluetoothAdapterStatus.Ready) {
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onNavigateToDevices,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Manage Devices")
                    }
                }
            }
        }

        // Clean 2-column summary row
        item(key = "summary_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NirvanaCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToAudio,
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = extras.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Audio Output",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.textSecondary
                    )
                    Text(
                        text = state.summary.audioOutputLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.isMuted) "Muted" else "Volume ${state.volumePercent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.textTertiary
                    )
                }

                NirvanaCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToControls,
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = if (state.summary.ancSupported) extras.accent else extras.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Noise Control",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.textSecondary
                    )
                    Text(
                        text = state.summary.ancModeLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.summary.ancSupported) "Tap to switch" else "Vendor API required",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.textTertiary
                    )
                }
            }
        }

        // Compact Quick Controls card
        item(key = "quick_controls") {
            NirvanaCard(cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quick Controls",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.isMediaPlaying) "Media playing" else "Media idle",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(onClick = {
                            if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleMute()
                        }) {
                            Icon(
                                if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (state.isMuted) "Unmute" else "Mute"
                            )
                        }
                        Surface(
                            onClick = {
                                if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.togglePlayPause()
                            },
                            shape = RoundedCornerShape(100.dp),
                            color = extras.accent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isMediaPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (state.isMediaPlaying) "Pause" else "Play",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
