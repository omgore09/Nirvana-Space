package com.omgore.nirvanaspace.feature.audio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import kotlin.math.roundToInt

@Composable
fun AudioScreen(viewModel: AudioViewModel) {
    val state by viewModel.snapshot.collectAsStateWithLifecycle()
    val eq by viewModel.eqSnapshot.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    // Clean 2-section switcher to keep both Playback and Equalizer uncluttered
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Playback, 1 = Equalizer

    val isMediaPlaying = if (state.hasMediaSessionAccess && state.mediaInfo.hasActiveSession) {
        state.mediaInfo.isPlaying
    } else {
        state.isMusicActive
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        text = "SOUND ENGINE",
                        style = MaterialTheme.typography.labelMedium,
                        color = extras.accent
                    )
                    Text(
                        text = "Audio",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Playback", "Equalizer").forEachIndexed { index, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            selected = selectedSection == index,
                            onClick = { selectedSection = index }
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (selectedSection == 0) {
            item(key = "volume") {
                var isDragging by remember { mutableStateOf(false) }
                var sliderPosition by remember { mutableFloatStateOf(state.volumeFraction) }

                LaunchedEffect(state.volumeFraction, isDragging) {
                    if (!isDragging) sliderPosition = state.volumeFraction
                }

                val displayPercent = if (isDragging) (sliderPosition * 100f).roundToInt() else state.volumePercent

                NirvanaCard(highlighted = !state.isMuted && isMediaPlaying, cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Media Volume", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Step ${state.currentVolume} / ${state.maxVolume}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.textSecondary
                            )
                        }
                        Text(
                            text = if (state.isMuted && !isDragging) "MUTED" else "$displayPercent%",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Light),
                            color = if (state.isMuted && !isDragging) extras.textTertiary else extras.accent
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalIconButton(onClick = {
                            if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleMute()
                        }) {
                            Icon(
                                if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (state.isMuted) "Unmute" else "Mute"
                            )
                        }
                        Slider(
                            value = sliderPosition,
                            onValueChange = { value ->
                                isDragging = true
                                sliderPosition = value
                            },
                            onValueChangeFinished = {
                                viewModel.setVolumeFraction(sliderPosition)
                                isDragging = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .semantics {
                                    contentDescription = "Media volume"
                                    stateDescription = if (state.isMuted && !isDragging) "Muted" else "$displayPercent percent"
                                },
                            colors = SliderDefaults.colors(
                                thumbColor = extras.accent,
                                activeTrackColor = extras.accent,
                                inactiveTrackColor = extras.border
                            )
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    // Quick volume presets for effortless one-tap control
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0.25f to "25%", 0.50f to "50%", 0.75f to "75%", 1.0f to "100%").forEach { (frac, label) ->
                            val isActive = !state.isMuted && kotlin.math.abs(state.volumeFraction - frac) < 0.05f
                            Surface(
                                onClick = {
                                    if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setVolumeFraction(frac)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(100.dp),
                                color = if (isActive) extras.accentSoft else extras.surfaceElevated,
                                border = BorderStroke(1.dp, if (isActive) extras.accent else extras.border)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) extras.accent else extras.textSecondary,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            item(key = "playback") {
                NirvanaCard(cornerRadius = 26.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Now Playing", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = if (isMediaPlaying) "Playing" else "Idle",
                            dotColor = if (isMediaPlaying) extras.statusConnected else extras.statusInactive,
                            pulse = isMediaPlaying
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = extras.accent,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.mediaInfo.title ?: if (isMediaPlaying) "Active Audio Stream" else "No active media metadata",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.mediaInfo.artist
                                    ?: state.mediaInfo.packageName
                                    ?: if (state.hasMediaSessionAccess) "Start any media app to view track details" else "Media key controls ready",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = { viewModel.previousTrack() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track")
                        }
                        FilledIconButton(
                            onClick = {
                                if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.togglePlayPause()
                            },
                            modifier = Modifier.size(66.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = extras.accent,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                if (isMediaPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isMediaPlaying) "Pause" else "Play",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { viewModel.nextTrack() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next track")
                        }
                    }
                }
            }

            item(key = "eq_shortcut") {
                NirvanaCard(
                    onClick = { selectedSection = 1 },
                    highlighted = eq.isEnabled,
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = extras.accent, modifier = Modifier.size(22.dp))
                            Column {
                                Text("Equalizer & Sound", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (eq.isEnabled) {
                                        "${eq.preset.displayName} · Bass ${(eq.bassBoostStrength / 10)}%"
                                    } else {
                                        "Tap to tune bands, bass & spatial width"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.textSecondary
                                )
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = extras.textTertiary)
                    }
                }
            }

            if (!state.hasMediaSessionAccess) {
                item(key = "metadata_banner") {
                    PermissionBanner(
                        title = "Enable live track metadata",
                        description = "Grant Notification Access in Android Settings to read real-time track titles and control active media sessions directly.",
                        icon = Icons.Rounded.MusicNote,
                        actionLabel = "Grant Access",
                        onAction = { PermissionHelper.openNotificationListenerSettings(context) }
                    )
                }
            }

            item(key = "outputs") {
                val uniqueRoutes = state.allOutputs.distinctBy { "${it.typeLabel}:${it.name}" }
                NirvanaCard(cornerRadius = 24.dp) {
                    Text("Output Route", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                state.activeOutput.isBluetooth -> Icons.Rounded.BluetoothAudio
                                state.activeOutput.isWired -> Icons.Rounded.Headset
                                else -> Icons.Rounded.Speaker
                            },
                            contentDescription = null,
                            tint = extras.accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.activeOutput.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${state.activeOutput.typeLabel} · ${state.activeOutput.sampleRateLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extras.textSecondary
                            )
                        }
                    }
                    if (uniqueRoutes.size > 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = extras.border.copy(alpha = 0.6f)
                        )
                        uniqueRoutes.take(4).forEach { output ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 26.dp)
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${output.name} (${output.typeLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = output.sampleRateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.textTertiary
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "eq_master") {
                EqualizerMasterCard(
                    eq = eq,
                    onToggleEnabled = { viewModel.setEqualizerEnabled(it) }
                )
            }
            item(key = "eq_presets") {
                EqualizerPresetsRow(
                    selectedPreset = eq.preset,
                    enabled = eq.isEnabled,
                    onSelectPreset = { viewModel.selectPreset(it) }
                )
            }
            item(key = "eq_bands") {
                EqualizerBandsCard(
                    eq = eq,
                    onPreviewBand = { idx, mb -> viewModel.previewBandLevel(idx, mb) },
                    onCommitBand = { viewModel.commitBandLevel() }
                )
            }
            item(key = "eq_dsp") {
                SoundShapingCard(
                    eq = eq,
                    onPreviewBass = { viewModel.previewBassBoost(it) },
                    onCommitBass = { viewModel.commitBassBoost(it) },
                    onPreviewVirtualizer = { viewModel.previewVirtualizer(it) },
                    onCommitVirtualizer = { viewModel.commitVirtualizer(it) },
                    onPreviewLoudness = { viewModel.previewLoudness(it) },
                    onCommitLoudness = { viewModel.commitLoudness(it) },
                    onReset = { viewModel.resetEqualizer() }
                )
            }
        }
    }
}
