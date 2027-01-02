package com.omgore.nirvanaspace.feature.devices

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.bluetooth.AudioDeviceCategory
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAdapterStatus
import com.omgore.nirvanaspace.core.bluetooth.BluetoothAudioDevice
import com.omgore.nirvanaspace.core.bluetooth.DeviceBondState
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.core.permissions.PermissionHelper

@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onOpenDeviceDetails: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val context = LocalContext.current

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        viewModel.refresh()
        if (grants.isNotEmpty() && grants.values.all { it }) {
            viewModel.startScan()
        } else if (grants.isNotEmpty()) {
            viewModel.setFeedback("Bluetooth scan permission denied. Enable Nearby Devices in App Settings to scan.")
        }
    }

    val connectPermissionLauncher = rememberLauncherForActivityResult(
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
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BLUETOOTH",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.accent
                    )
                    Text(
                        text = "Devices",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.openBluetoothSettings() },
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("System")
                }
            }
        }

        when (state.snapshot.status) {
            BluetoothAdapterStatus.MissingPermission -> item(key = "status_banner") {
                PermissionBanner(
                    title = "Bluetooth permissions required",
                    description = "Nearby Devices access lets Nirvana Space list paired headphones and discover new audio gear.",
                    icon = Icons.Rounded.Bluetooth,
                    actionLabel = "Allow",
                    onAction = {
                        val perms = PermissionHelper.bluetoothConnectPermissions()
                        if (perms.isNotEmpty()) connectPermissionLauncher.launch(perms) else viewModel.refresh()
                    }
                )
            }
            BluetoothAdapterStatus.Disabled -> item(key = "status_banner") {
                PermissionBanner(
                    title = "Bluetooth is off",
                    description = "Turn on Bluetooth to manage paired devices or scan nearby.",
                    icon = Icons.Rounded.BluetoothDisabled,
                    tint = extras.statusWarning,
                    actionLabel = "Open Settings",
                    onAction = { viewModel.openBluetoothSettings() }
                )
            }
            BluetoothAdapterStatus.UnsupportedHardware -> item(key = "status_banner") {
                PermissionBanner(
                    title = "Bluetooth not supported",
                    description = "No Bluetooth adapter is exposed by this device.",
                    icon = Icons.Rounded.BluetoothDisabled,
                    tint = extras.statusInactive
                )
            }
            BluetoothAdapterStatus.Ready -> Unit
        }

        item(key = "scan_card") {
            val scanAllowed = state.snapshot.status !is BluetoothAdapterStatus.UnsupportedHardware &&
                state.snapshot.status !is BluetoothAdapterStatus.Disabled

            NirvanaCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.snapshot.isScanning) "Scanning nearby…" else "Discover audio devices",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = state.actionFeedback
                                ?: state.snapshot.statusMessage
                                ?: "Put your headphones in pairing mode to find them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.textSecondary
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Button(
                        enabled = scanAllowed || state.snapshot.isScanning,
                        onClick = {
                            if (state.snapshot.isScanning) {
                                viewModel.stopScan()
                            } else if (PermissionHelper.hasBluetoothScan(context)) {
                                viewModel.startScan()
                            } else {
                                val perms = PermissionHelper.bluetoothScanPermissions()
                                if (perms.isNotEmpty()) scanPermissionLauncher.launch(perms) else viewModel.startScan()
                            }
                        },
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (state.snapshot.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.size(6.dp))
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Stop")
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Scan")
                        }
                    }
                }
                AnimatedVisibility(visible = state.actionFeedback != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { viewModel.clearFeedback() }) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }

        item(key = "paired_header") {
            Text(
                text = "PAIRED AUDIO DEVICES (${state.snapshot.pairedDevices.size})",
                style = MaterialTheme.typography.labelSmall,
                color = extras.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.snapshot.pairedDevices.isEmpty()) {
            item(key = "paired_empty") {
                NirvanaCard(cornerRadius = 20.dp) {
                    Text(
                        text = "No paired audio devices found",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pair your headphones via Android Bluetooth Settings or use Scan above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.textSecondary
                    )
                }
            }
        } else {
            items(state.snapshot.pairedDevices, key = { "paired_${it.address}" }) { device ->
                DeviceRowCard(
                    device = device,
                    isRemembered = device.address in state.rememberedAddresses,
                    onClick = { onOpenDeviceDetails(device.address) },
                    trailingActionLabel = null,
                    onTrailingAction = null
                )
            }
        }

        item(key = "discovered_header") {
            Text(
                text = "AVAILABLE NEARBY (${state.snapshot.discoveredDevices.size})",
                style = MaterialTheme.typography.labelSmall,
                color = extras.textSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (state.snapshot.discoveredDevices.isEmpty()) {
            item(key = "discovered_empty") {
                Text(
                    text = if (state.snapshot.isScanning) {
                        "Listening for nearby Bluetooth audio broadcasts…"
                    } else {
                        "Tap Scan to search for nearby unpaired headphones or speakers."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
            items(state.snapshot.discoveredDevices, key = { "disc_${it.address}" }) { device ->
                DeviceRowCard(
                    device = device,
                    isRemembered = device.address in state.rememberedAddresses,
                    onClick = { onOpenDeviceDetails(device.address) },
                    trailingActionLabel = if (device.bondState == DeviceBondState.BONDING) "Pairing…" else "Pair",
                    onTrailingAction = if (device.bondState == DeviceBondState.BONDING) null else ({ viewModel.pairDevice(device) })
                )
            }
        }

        item(key = "footnote") {
            Text(
                text = "Note: Android restricts third-party apps from silently connecting or disconnecting A2DP audio devices. " +
                    "Use the System button or Device Details to switch active connections safely.",
                style = MaterialTheme.typography.bodySmall,
                color = extras.textTertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun DeviceRowCard(
    device: BluetoothAudioDevice,
    isRemembered: Boolean,
    onClick: () -> Unit,
    trailingActionLabel: String?,
    onTrailingAction: (() -> Unit)?
) {
    val extras = NirvanaTheme.extras
    val icon = when (device.category) {
        AudioDeviceCategory.HEADPHONES, AudioDeviceCategory.EARBUDS -> Icons.Rounded.Headphones
        AudioDeviceCategory.SPEAKER -> Icons.Rounded.Speaker
        else -> Icons.Rounded.BluetoothAudio
    }

    NirvanaCard(
        highlighted = device.isConnected,
        onClick = onClick,
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (device.isConnected) extras.accent else extras.textSecondary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = device.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(device.formFactorLabel)
                        append(" · ")
                        append(device.deviceTypeLabel)
                        if (device.battery.leftPercent != null && device.battery.rightPercent != null) {
                            append(" · L ${device.battery.leftPercent}% R ${device.battery.rightPercent}%")
                        } else if (device.battery.overallPercent != null) {
                            append(" · ${device.battery.overallPercent}%")
                        }
                        if (device.rssiDbm != null) append(" · ${device.rssiDbm} dBm")
                        if (isRemembered) append(" · Saved")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingActionLabel != null) {
                OutlinedButton(
                    enabled = onTrailingAction != null,
                    onClick = { onTrailingAction?.invoke() },
                    shape = RoundedCornerShape(100.dp)
                ) {
                    Text(trailingActionLabel, maxLines = 1)
                }
            } else {
                StatusPill(
                    label = if (device.isConnected) "Active" else "Paired",
                    dotColor = if (device.isConnected) extras.statusConnected else extras.statusInactive,
                    pulse = device.isConnected
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = extras.textTertiary)
            }
        }
    }
}
