package com.omgore.nirvanaspace.feature.audio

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    val extras = NirvanaTheme.extras
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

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
        }

        item(key = "volume") {
            var isDragging by remember { mutableStateOf(false) }
            var sliderPosition by remember { mutableFloatStateOf(state.volumeFraction) }

            LaunchedEffect(state.volumeFraction, isDragging) {
                if (!isDragging) {
                    sliderPosition = state.volumeFraction
                }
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
                            text = "Stream index ${state.currentVolume} / ${state.maxVolume}",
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
                Spacer(Modifier.height(14.dp))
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
            }
        }

        item(key = "playback") {
            NirvanaCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playback", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (isMediaPlaying) "Playing" else "Idle",
                        dotColor = if (isMediaPlaying) extras.statusConnected else extras.statusInactive,
                        pulse = isMediaPlaying
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = extras.accent,
                        modifier = Modifier.size(30.dp)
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
                Spacer(Modifier.height(20.dp))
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
                        modifier = Modifier.size(68.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = extras.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            if (isMediaPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isMediaPlaying) "Pause" else "Play",
                            modifier = Modifier.size(32.dp)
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
            NirvanaCard(cornerRadius = 24.dp) {
                Text("Active Output Route", style = MaterialTheme.typography.titleMedium)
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
                        modifier = Modifier.size(26.dp)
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
                if (state.allOutputs.size > 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = extras.border.copy(alpha = 0.6f)
                    )
                    Text(
                        "DETECTED OUTPUTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.textTertiary
                    )
                    Spacer(Modifier.height(8.dp))
                    state.allOutputs.forEach { output ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 28.dp)
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = output.name,
                                style = MaterialTheme.typography.bodySmall,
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
    }
}
