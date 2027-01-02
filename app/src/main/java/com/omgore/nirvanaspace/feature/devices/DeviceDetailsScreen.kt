package com.omgore.nirvanaspace.feature.devices

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.bluetooth.DeviceBondState
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.BatteryTelemetryRow
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.domain.model.CapabilityStatus

@Composable
fun DeviceDetailsScreen(
    address: String,
    viewModel: DevicesViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val context = LocalContext.current
    val device = viewModel.findDevice(address)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DEVICE DETAILS",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.accent
                    )
                    Text(
                        text = device?.displayName ?: "Unavailable Device",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (state.actionFeedback != null) {
            item(key = "feedback") {
                PermissionBanner(
                    title = "Update",
                    description = state.actionFeedback.orEmpty(),
                    icon = Icons.Rounded.Info,
                    actionLabel = "Dismiss",
                    onAction = { viewModel.clearFeedback() }
                )
            }
        }

        if (device == null) {
            item(key = "missing") {
                NirvanaCard {
                    Text(
                        text = "Device no longer visible in the current Bluetooth list.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.textSecondary
                    )
                }
            }
            return@LazyColumn
        }

        val isRemembered = device.address in state.rememberedAddresses
        val caps = viewModel.capabilitiesFor(device)

        item(key = "overview") {
            NirvanaCard(highlighted = device.isConnected, cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = device.connectionState.name.lowercase().replaceFirstChar { it.uppercase() },
                        dotColor = if (device.isConnected) extras.statusConnected else extras.statusInactive,
                        pulse = device.isConnected
                    )
                    Text(
                        text = device.deviceTypeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.textSecondary
                    )
                }
                Spacer(Modifier.height(14.dp))
                DetailKeyValue("MAC Address", device.address)
                DetailKeyValue(
                    "Bond State",
                    device.bondState.name.lowercase().replaceFirstChar { it.uppercase() }
                )
                DetailKeyValue("Category", device.formFactorLabel)
                DetailKeyValue("Signal Strength", device.rssiDbm?.let { "$it dBm" } ?: "Unavailable")
                device.activeCodecLabel?.let { codec ->
                    DetailKeyValue("Active Codec", codec)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = device.bondState != DeviceBondState.BONDING,
                        onClick = {
                            if (device.bondState == DeviceBondState.NONE) {
                                viewModel.pairDevice(device)
                            } else {
                                viewModel.openBluetoothSettings()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = when (device.bondState) {
                                DeviceBondState.NONE -> "Pair"
                                DeviceBondState.BONDING -> "Pairing…"
                                DeviceBondState.BONDED -> "Connect"
                            },
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggleRemember(device, isRemembered) },
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Icon(
                            if (isRemembered) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (isRemembered) "Saved" else "Save", maxLines = 1)
                    }
                }
            }
        }

        item(key = "battery") {
            NirvanaCard(cornerRadius = 24.dp, contentPadding = PaddingValues(16.dp)) {
                Text("Battery Telemetry", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(14.dp))
                BatteryTelemetryRow(
                    isConnected = device.isConnected,
                    isTws = device.isTws,
                    leftPercent = device.battery.leftPercent,
                    rightPercent = device.battery.rightPercent,
                    casePercent = device.battery.casePercent,
                    overallPercent = device.battery.overallPercent,
                    isLeftCharging = device.battery.isLeftCharging,
                    isRightCharging = device.battery.isRightCharging,
                    isCaseCharging = device.battery.isCaseCharging
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Source: ${device.battery.source}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textTertiary
                )
            }
        }

        if (device.supportsAirohaRace && device.isConnected) {
            item(key = "airoha_probe") {
                NirvanaCard(cornerRadius = 24.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("Airoha RACE Diagnostics", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Read-only version probe or 10s passive listen (toggle ANC on your buds to capture live event bytes).",
                            style = MaterialTheme.typography.bodySmall,
                            color = extras.textSecondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !state.isProbingAiroha,
                                onClick = { viewModel.runAirohaProbe(device) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(100.dp)
                            ) {
                                Text(if (state.isProbingAiroha) "Working…" else "Probe Version", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = !state.isProbingAiroha,
                                onClick = { viewModel.listenAirohaEvents(device) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(100.dp)
                            ) {
                                Text("Listen 10s", maxLines = 1)
                            }
                        }
                    }
                    state.airohaProbeReport?.let { report ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (report.buildStrings.isNotEmpty() || report.framesSummary.isNotEmpty()) {
                                extras.statusConnected
                            } else {
                                extras.textSecondary
                            }
                        )
                        if (report.framesSummary.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            report.framesSummary.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.textSecondary
                                )
                            }
                        }
                        if (report.rawRxHex.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "RX: ${report.rawRxHex.take(160)}${if (report.rawRxHex.length > 160) "…" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = extras.textTertiary
                            )
                        }
                        if (report.framesSummary.isNotEmpty() || report.rawRxHex.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    val payload = buildString {
                                        appendLine(report.summary)
                                        report.framesSummary.forEach { appendLine(it) }
                                        if (report.rawRxHex.isNotEmpty()) {
                                            appendLine("RX: ${report.rawRxHex}")
                                        }
                                    }.trim()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Airoha RACE Capture", payload))
                                },
                                shape = RoundedCornerShape(100.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Copy Capture", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item(key = "capabilities") {
            NirvanaCard(cornerRadius = 24.dp) {
                Text("Detected Capabilities", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Provider: ${caps.providerName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                caps.details.forEachIndexed { idx, entry ->
                    val (icon, tint) = when (entry.status) {
                        CapabilityStatus.SUPPORTED -> Icons.Rounded.CheckCircle to extras.statusConnected
                        CapabilityStatus.PARTIAL -> Icons.Rounded.Info to extras.statusWarning
                        CapabilityStatus.UNSUPPORTED -> Icons.Rounded.RemoveCircleOutline to extras.statusInactive
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, style = MaterialTheme.typography.titleSmall)
                            Text(entry.reason, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
                        }
                    }
                    if (idx != caps.details.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = extras.border.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailKeyValue(label: String, value: String) {
    val extras = NirvanaTheme.extras
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
        Spacer(Modifier.size(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
