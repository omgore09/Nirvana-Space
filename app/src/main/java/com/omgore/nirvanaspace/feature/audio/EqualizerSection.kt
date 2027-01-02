package com.omgore.nirvanaspace.feature.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omgore.nirvanaspace.core.audio.EqualizerBand
import com.omgore.nirvanaspace.core.audio.EqualizerController
import com.omgore.nirvanaspace.core.audio.EqualizerMath
import com.omgore.nirvanaspace.core.audio.EqualizerPreset
import com.omgore.nirvanaspace.core.audio.EqualizerSnapshot
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.core.permissions.PermissionHelper
import kotlin.math.roundToInt

@Composable
fun EqualizerMasterCard(
    eq: EqualizerSnapshot,
    onToggleEnabled: (Boolean) -> Unit
) {
    val extras = NirvanaTheme.extras
    val haptics = LocalHapticFeedback.current
    val anySupported = eq.isSupported || eq.bassBoostSupported || eq.loudnessSupported

    NirvanaCard(highlighted = eq.isEnabled, cornerRadius = 24.dp, contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = eq.isEnabled,
                    enabled = anySupported,
                    role = Role.Switch,
                    onValueChange = { enabled ->
                        if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleEnabled(enabled)
                    }
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = extras.accent, modifier = Modifier.size(20.dp))
                    Text("Studio Equalizer", style = MaterialTheme.typography.titleMedium)
                }
                Text(eq.statusMessage, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(
                    label = when {
                        !anySupported -> "Limited"
                        eq.isEnabled -> "Active"
                        else -> "Off"
                    },
                    dotColor = when {
                        !anySupported -> extras.statusWarning
                        eq.isEnabled -> extras.statusConnected
                        else -> extras.statusInactive
                    }
                )
                Switch(checked = eq.isEnabled, enabled = anySupported, onCheckedChange = null)
            }
        }
    }
}

@Composable
fun EqualizerPresetsRow(
    selectedPreset: EqualizerPreset,
    enabled: Boolean,
    onSelectPreset: (EqualizerPreset) -> Unit
) {
    val extras = NirvanaTheme.extras
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EqualizerPreset.entries.forEach { preset ->
            val selected = selectedPreset == preset
            val chipColor = if (selected) extras.accentSoft else extras.surfaceLow
            val borderColor = if (selected) extras.accent else extras.border
            val textColor = when {
                selected -> extras.accent
                enabled -> MaterialTheme.colorScheme.onSurface
                else -> extras.textTertiary
            }
            Surface(
                onClick = {
                    if (preset != EqualizerPreset.CUSTOM) {
                        if (extras.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectPreset(preset)
                    }
                },
                enabled = enabled && preset != EqualizerPreset.CUSTOM,
                shape = RoundedCornerShape(100.dp),
                color = chipColor,
                border = BorderStroke(if (selected) 1.3.dp else 1.dp, borderColor)
            ) {
                Text(
                    text = preset.shortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = textColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun EqualizerBandsCard(
    eq: EqualizerSnapshot,
    onPreviewBand: (Int, Int) -> Unit,
    onCommitBand: () -> Unit
) {
    val extras = NirvanaTheme.extras

    if (!eq.isSupported) {
        PermissionBanner(
            title = "Equalizer bands unavailable",
            description = "This Android build does not expose global output equalizer bands to third-party apps.",
            icon = Icons.Rounded.Info,
            tint = extras.statusWarning
        )
        return
    }

    NirvanaCard(cornerRadius = 26.dp, contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Frequency Curve", style = MaterialTheme.typography.titleMedium)
            Text(
                text = eq.preset.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = if (eq.isEnabled) extras.accent else extras.textTertiary
            )
        }
        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            // Live spline response curve aligned pixel-perfectly to the 148.dp fader track center
            val minMb = eq.minLevelMb.toFloat()
            val maxMb = eq.maxLevelMb.toFloat().coerceAtLeast(minMb + 1f)
            val accent = if (eq.isEnabled) extras.accent else extras.textTertiary
            val gridColor = extras.border.copy(alpha = 0.65f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .align(Alignment.Center)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 32.dp, end = 32.dp, top = 12.dp, bottom = 12.dp)
                ) {
                    val midY = size.height / 2f
                    // Horizontal reference lines (+max, 0 dB, -max)
                    drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(gridColor.copy(alpha = 1f), Offset(0f, midY), Offset(size.width, midY), 1.2.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())

                    if (eq.bands.size >= 2) {
                        val points = eq.bands.mapIndexed { idx, band ->
                            val fracX = idx.toFloat() / (eq.bands.size - 1).toFloat()
                            val normY = ((band.levelMb - minMb) / (maxMb - minMb)).coerceIn(0f, 1f)
                            Offset(fracX * size.width, (1f - normY) * size.height)
                        }
                        val curvePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 0 until points.lastIndex) {
                                val p0 = points[i]
                                val p1 = points[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(curvePath)
                            lineTo(points.last().x, size.height)
                            lineTo(points.first().x, size.height)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = curvePath,
                            color = accent.copy(alpha = 0.92f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Interactive vertical band faders
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                eq.bands.forEach { band ->
                    VerticalBandFader(
                        band = band,
                        minMb = eq.minLevelMb,
                        maxMb = eq.maxLevelMb,
                        enabled = eq.isEnabled,
                        modifier = Modifier.weight(1f),
                        onPreview = { newMb -> onPreviewBand(band.index, newMb) },
                        onCommit = onCommitBand
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalBandFader(
    band: EqualizerBand,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit
) {
    val extras = NirvanaTheme.extras
    val accent = if (enabled) extras.accent else extras.textTertiary
    val trackColor = extras.border
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    val span = (maxMb - minMb).coerceAtLeast(1)
    val norm = ((band.levelMb - minMb).toFloat() / span.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                contentDescription = "${band.label} equalizer band"
                stateDescription = "${EqualizerMath.formatDb(band.levelMb)} dB"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = EqualizerMath.formatDb(band.levelMb),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else extras.textTertiary,
            maxLines = 1
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled, minMb, maxMb, band.index) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val yNorm = (1f - (change.position.y / trackHeightPx)).coerceIn(0f, 1f)
                            val newMb = (minMb + yNorm * span).roundToInt().coerceIn(minMb, maxMb)
                            onPreview(newMb)
                        },
                        onDragEnd = { onCommit() },
                        onDragCancel = { onCommit() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val pad = 12.dp.toPx()
                val usable = (size.height - pad * 2).coerceAtLeast(1f)
                val thumbY = pad + (1f - norm) * usable
                val zeroY = pad + usable / 2f

                // Track rail
                drawLine(
                    color = trackColor,
                    start = Offset(cx, pad),
                    end = Offset(cx, size.height - pad),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Active fill from 0 dB center to thumb
                drawLine(
                    color = accent,
                    start = Offset(cx, zeroY),
                    end = Offset(cx, thumbY),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Crisp thumb node
                drawCircle(
                    color = if (enabled) accent else trackColor,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
                drawCircle(
                    color = extras.surfaceLow,
                    radius = 3.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }

        Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall,
            color = extras.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun SoundShapingCard(
    eq: EqualizerSnapshot,
    onPreviewBass: (Int) -> Unit,
    onCommitBass: (Int) -> Unit,
    onPreviewVirtualizer: (Int) -> Unit,
    onCommitVirtualizer: (Int) -> Unit,
    onPreviewLoudness: (Int) -> Unit,
    onCommitLoudness: (Int) -> Unit,
    onReset: () -> Unit
) {
    val extras = NirvanaTheme.extras
    val context = LocalContext.current

    NirvanaCard(cornerRadius = 26.dp, contentPadding = PaddingValues(16.dp)) {
        Text("Sound Shaping", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))

        if (eq.bassBoostSupported) {
            DspSliderRow(
                title = "Bass Boost",
                valueLabel = "${(eq.bassBoostStrength / 10f).roundToInt()}%",
                value = eq.bassBoostStrength.toFloat(),
                range = 0f..1000f,
                enabled = eq.isEnabled,
                onPreview = { onPreviewBass(it.roundToInt()) },
                onCommit = { onCommitBass(it.roundToInt()) }
            )
        }

        if (eq.virtualizerSupported) {
            DspSliderRow(
                title = "Spatial Width",
                valueLabel = "${(eq.virtualizerStrength / 10f).roundToInt()}%",
                value = eq.virtualizerStrength.toFloat(),
                range = 0f..1000f,
                enabled = eq.isEnabled,
                onPreview = { onPreviewVirtualizer(it.roundToInt()) },
                onCommit = { onCommitVirtualizer(it.roundToInt()) }
            )
        }

        if (eq.loudnessSupported) {
            val dbVal = eq.loudnessGainMb / 100f
            DspSliderRow(
                title = "Loudness Boost",
                valueLabel = if (eq.loudnessGainMb == 0) "Off" else "+${"%.1f".format(dbVal)} dB",
                value = eq.loudnessGainMb.toFloat(),
                range = 0f..EqualizerController.MAX_LOUDNESS_MB.toFloat(),
                enabled = eq.isEnabled,
                onPreview = { onPreviewLoudness(it.roundToInt()) },
                onCommit = { onCommitLoudness(it.roundToInt()) }
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(100.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Reset EQ", maxLines = 1)
            }
            OutlinedButton(
                onClick = { PermissionHelper.openAccessibilitySettings(context) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(100.dp)
            ) {
                Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("L/R Balance", maxLines = 1)
            }
        }
    }
}

@Composable
private fun DspSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val extras = NirvanaTheme.extras
    var isDragging by remember { mutableStateOf(false) }
    var localValue by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value, isDragging) {
        if (!isDragging) localValue = value
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else extras.textTertiary
            )
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) extras.accent else extras.textTertiary
            )
        }
        Slider(
            value = localValue,
            onValueChange = {
                isDragging = true
                localValue = it
                onPreview(it)
            },
            onValueChangeFinished = {
                isDragging = false
                onCommit(localValue)
            },
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = extras.accent,
                activeTrackColor = extras.accent,
                inactiveTrackColor = extras.border
            )
        )
    }
}
