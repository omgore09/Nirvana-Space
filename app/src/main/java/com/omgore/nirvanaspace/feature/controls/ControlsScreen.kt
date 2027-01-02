package com.omgore.nirvanaspace.feature.controls

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.bluetooth.AncMode
import com.omgore.nirvanaspace.core.database.GestureAction
import com.omgore.nirvanaspace.core.database.GestureSide
import com.omgore.nirvanaspace.core.database.GestureTrigger
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.domain.model.CapabilityStatus

@Composable
fun ControlsScreen(viewModel: ControlsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val ancSupported = state.capabilities.hasHardwareAnc
    val gesturesSupported = state.capabilities.hasHardwareGestures
    val hasAirohaDevice = state.connectedDevice?.supportsAirohaRace == true

    LaunchedEffect(state.connectedDevice?.address) {
        viewModel.syncAirohaFeaturesIfNeeded(force = false)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "HARDWARE & GESTURES",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.accent
                )
                Text(
                    text = "Controls",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (state.statusNotice != null) {
            item(key = "notice") {
                PermissionBanner(
                    title = if (state.isErrorNotice) "Not Supported" else "Saved",
                    description = state.statusNotice.orEmpty(),
                    icon = if (state.isErrorNotice) Icons.Rounded.Info else Icons.Rounded.CheckCircle,
                    tint = if (state.isErrorNotice) extras.statusWarning else extras.statusConnected,
                    actionLabel = "Dismiss",
                    onAction = { viewModel.clearNotice() }
                )
            }
        }

        if (hasAirohaDevice) {
            item(key = "airoha_smart_features") {
                val features = state.airohaFeatures
                NirvanaCard(highlighted = features?.hasAnyFeature == true, cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smart Features", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = buildString {
                                    append("Live Airoha RACE control")
                                    features?.firmwareVersion?.let { append(" · FW $it") }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.textSecondary
                            )
                        }
                        IconButton(
                            enabled = !state.isAirohaBusy,
                            onClick = { viewModel.syncAirohaFeaturesIfNeeded(force = true) }
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh earbud states")
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    AirohaFeatureSwitchRow(
                        title = "360° Spatial Audio",
                        subtitle = "Command 0x0322 · Verified on boAt/Airoha",
                        icon = Icons.Rounded.SurroundSound,
                        checked = features?.spatialAudioEnabled,
                        hasSynced = features != null,
                        enabled = !state.isAirohaBusy,
                        onToggle = { viewModel.toggleSpatialAudio(it) }
                    )
                    HorizontalDivider(color = extras.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 8.dp))
                    AirohaFeatureSwitchRow(
                        title = "Adaptive EQ",
                        subtitle = "Command 0x0100 · Synced to both earbuds",
                        icon = Icons.Rounded.GraphicEq,
                        checked = features?.adaptiveEqEnabled,
                        hasSynced = features != null,
                        enabled = !state.isAirohaBusy,
                        onToggle = { viewModel.toggleAdaptiveEq(it) }
                    )
                    HorizontalDivider(color = extras.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 8.dp))
                    AirohaFeatureSwitchRow(
                        title = "Speak-Through Mode",
                        subtitle = "Command 0x0320 · Ambient voice pass-through",
                        icon = Icons.Rounded.RecordVoiceOver,
                        checked = features?.speakThroughEnabled,
                        hasSynced = features != null,
                        enabled = !state.isAirohaBusy,
                        onToggle = { viewModel.toggleSpeakThrough(it) }
                    )
                }
            }
        }

        item(key = "anc") {
            NirvanaCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active Noise Control", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (ancSupported) "Supported" else "Not Supported",
                        dotColor = if (ancSupported) extras.statusConnected else extras.statusWarning
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (ancSupported) {
                        "Select your listening mode for ${state.connectedDevice?.displayName ?: "your headset"}."
                    } else {
                        "Standard Android Bluetooth APIs do not expose ANC mode switching. Tap any mode to view compatibility details."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AncModeTile(
                            mode = AncMode.ANC,
                            supported = ancSupported,
                            selected = state.activeAncMode == AncMode.ANC,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.attemptAncMode(AncMode.ANC) }
                        )
                        AncModeTile(
                            mode = AncMode.AMBIENT,
                            supported = ancSupported,
                            selected = state.activeAncMode == AncMode.AMBIENT,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.attemptAncMode(AncMode.AMBIENT) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AncModeTile(
                            mode = AncMode.ADAPTIVE,
                            supported = ancSupported,
                            selected = state.activeAncMode == AncMode.ADAPTIVE,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.attemptAncMode(AncMode.ADAPTIVE) }
                        )
                        AncModeTile(
                            mode = AncMode.OFF,
                            supported = ancSupported,
                            selected = state.activeAncMode == AncMode.OFF,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.attemptAncMode(AncMode.OFF) }
                        )
                    }
                }
            }
        }

        item(key = "gestures") {
            NirvanaCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = extras.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Custom Gestures", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (gesturesSupported) "Synced" else "Profile Only",
                        dotColor = if (gesturesSupported) extras.statusConnected else extras.statusInactive
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (gesturesSupported) {
                        "Changes sync directly to your connected earbuds."
                    } else {
                        "Hardware gesture remapping is unavailable via standard APIs. Preferences are saved locally for future vendor integrations."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(14.dp))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GestureSide.entries.forEachIndexed { index, side ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = GestureSide.entries.size
                            ),
                            selected = state.selectedSide == side,
                            onClick = { viewModel.selectSide(side) }
                        ) {
                            Text(side.displayName, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                GestureTrigger.entries.forEachIndexed { index, trigger ->
                    val currentAction = state.gestureProfile.actionFor(state.selectedSide, trigger)
                    GestureMappingRow(
                        sideLabel = state.selectedSide.displayName,
                        triggerLabel = trigger.displayName,
                        selectedAction = currentAction,
                        onSelect = { action ->
                            viewModel.savePreferredGesture(state.selectedSide, trigger, action)
                        }
                    )
                    if (index != GestureTrigger.entries.lastIndex) {
                        HorizontalDivider(color = extras.border.copy(alpha = 0.5f))
                    }
                }
            }
        }

        item(key = "diagnostics") {
            NirvanaCard(cornerRadius = 24.dp) {
                Text("Capability Diagnostics", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = state.connectedDevice?.displayName
                        ?: "No headset connected — showing standard baseline",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                state.capabilities.details.forEachIndexed { index, entry ->
                    val (icon, tint) = when (entry.status) {
                        CapabilityStatus.SUPPORTED -> Icons.Rounded.CheckCircle to extras.statusConnected
                        CapabilityStatus.PARTIAL -> Icons.Rounded.Info to extras.statusWarning
                        CapabilityStatus.UNSUPPORTED -> Icons.Rounded.RemoveCircleOutline to extras.statusInactive
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.label, style = MaterialTheme.typography.titleSmall)
                            Text(entry.reason, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
                        }
                    }
                    if (index != state.capabilities.details.lastIndex) {
                        HorizontalDivider(color = extras.border.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AncModeTile(
    mode: AncMode,
    supported: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val extras = NirvanaTheme.extras
    val icon = when (mode) {
        AncMode.ANC -> Icons.Rounded.Hearing
        AncMode.AMBIENT -> Icons.Rounded.Hearing
        AncMode.ADAPTIVE -> Icons.Rounded.Info
        AncMode.OFF -> Icons.Rounded.NoiseControlOff
    }

    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            stateDescription = when {
                !supported -> "Unsupported, requires vendor integration"
                selected -> "Selected"
                else -> "Not selected"
            }
        },
        shape = RoundedCornerShape(18.dp),
        color = if (selected) extras.accentSoft else if (supported) extras.surfaceElevated else extras.surfaceLow,
        border = BorderStroke(if (selected) 1.4.dp else 1.dp, if (selected) extras.accent else extras.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (supported) extras.accent else extras.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
                if (!supported) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = extras.textTertiary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = mode.shortLabel,
                style = MaterialTheme.typography.titleSmall,
                color = if (supported) MaterialTheme.colorScheme.onSurface else extras.textSecondary
            )
            Text(
                text = if (supported) mode.description else "Requires vendor API",
                style = MaterialTheme.typography.bodySmall,
                color = extras.textTertiary
            )
        }
    }
}

@Composable
private fun AirohaFeatureSwitchRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean?,
    hasSynced: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val extras = NirvanaTheme.extras
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked == true) extras.accent else extras.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (checked == null && hasSynced) extras.textSecondary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when {
                    checked != null -> subtitle
                    hasSynced -> "Not supported by this model"
                    else -> "Tap refresh to read state"
                },
                style = MaterialTheme.typography.bodySmall,
                color = extras.textTertiary
            )
        }
        Switch(
            checked = checked == true,
            enabled = enabled && checked != null,
            onCheckedChange = onToggle
        )
    }
}

@Composable
private fun GestureMappingRow(
    sideLabel: String,
    triggerLabel: String,
    selectedAction: GestureAction,
    onSelect: (GestureAction) -> Unit
) {
    val extras = NirvanaTheme.extras
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = triggerLabel,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Box {
            TextButton(
                onClick = { expanded = true },
                modifier = Modifier.semantics {
                    stateDescription = "$sideLabel $triggerLabel set to ${selectedAction.displayName}"
                }
            ) {
                Text(selectedAction.displayName, color = extras.accent, maxLines = 1)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                GestureAction.entries.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.displayName) },
                        onClick = {
                            expanded = false
                            onSelect(action)
                        }
                    )
                }
            }
        }
    }
}
