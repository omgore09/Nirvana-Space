package com.omgore.nirvanaspace.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.domain.usecase.BatteryHealthEvaluator

enum class BatteryDisplayMode {
    TWS_SPLIT,
    TWS_COMBINED,
    HEADSET_SINGLE,
    DISCONNECTED
}

fun resolveBatteryDisplayMode(
    isConnected: Boolean,
    isTws: Boolean,
    leftPercent: Int?,
    rightPercent: Int?,
    casePercent: Int?
): BatteryDisplayMode {
    if (!isConnected) return BatteryDisplayMode.DISCONNECTED
    val hasSplit = BatteryHealthEvaluator.sanitizePercent(leftPercent) != null ||
        BatteryHealthEvaluator.sanitizePercent(rightPercent) != null ||
        BatteryHealthEvaluator.sanitizePercent(casePercent) != null
    return when {
        hasSplit -> BatteryDisplayMode.TWS_SPLIT
        isTws -> BatteryDisplayMode.TWS_COMBINED
        else -> BatteryDisplayMode.HEADSET_SINGLE
    }
}

/**
 * Renders only the battery rings that match the connected device form factor:
 * - TWS with split telemetry: Left, Right, Case (no separate "Headset" ring).
 * - TWS with combined-only telemetry: single "TWS" ring.
 * - Standard headset/headphones: single "Headset" ring.
 * - Disconnected: minimal honest placeholder.
 */
@Composable
fun BatteryTelemetryRow(
    isConnected: Boolean,
    isTws: Boolean,
    leftPercent: Int?,
    rightPercent: Int?,
    casePercent: Int?,
    overallPercent: Int?,
    isLeftCharging: Boolean = false,
    isRightCharging: Boolean = false,
    isCaseCharging: Boolean = false,
    modifier: Modifier = Modifier
) {
    val extras = NirvanaTheme.extras
    val mode = resolveBatteryDisplayMode(
        isConnected = isConnected,
        isTws = isTws,
        leftPercent = leftPercent,
        rightPercent = rightPercent,
        casePercent = casePercent
    )

    when (mode) {
        BatteryDisplayMode.TWS_SPLIT -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BatteryRing(
                    label = "Left",
                    percent = leftPercent,
                    isCharging = isLeftCharging,
                    ringSize = 76.dp
                )
                BatteryRing(
                    label = "Right",
                    percent = rightPercent,
                    isCharging = isRightCharging,
                    ringSize = 76.dp
                )
                BatteryRing(
                    label = "Case",
                    percent = casePercent,
                    isCharging = isCaseCharging,
                    ringSize = 76.dp
                )
            }
        }
        BatteryDisplayMode.TWS_COMBINED -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                BatteryRing(
                    label = "TWS",
                    percent = overallPercent,
                    ringSize = 84.dp
                )
            }
        }
        BatteryDisplayMode.HEADSET_SINGLE -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                BatteryRing(
                    label = "Headset",
                    percent = overallPercent,
                    ringSize = 84.dp
                )
            }
        }
        BatteryDisplayMode.DISCONNECTED -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Connect TWS earbuds or a headset to view battery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extras.textSecondary
                )
            }
        }
    }
}

@Composable
fun BatteryRing(
    label: String,
    percent: Int?,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
    ringSize: Dp = 76.dp,
    unavailableText: String = "N/A"
) {
    val extras = NirvanaTheme.extras
    val clamped = BatteryHealthEvaluator.sanitizePercent(percent)
    val animatedProgressState = animateFloatAsState(
        targetValue = (clamped ?: 0) / 100f,
        animationSpec = tween(
            durationMillis = extras.animDuration(650),
            easing = FastOutSlowInEasing
        ),
        label = "battery_progress"
    )

    val ringColor = when {
        clamped == null -> extras.textTertiary.copy(alpha = 0.42f)
        isCharging -> extras.statusConnected
        clamped <= 15 -> extras.statusError
        clamped <= 30 -> extras.statusWarning
        else -> extras.accent
    }
    val trackColor = extras.border
    val a11yDescription = buildString {
        append(label)
        append(" battery: ")
        append(if (clamped != null) "$clamped percent" else "unavailable")
        if (isCharging) append(", charging")
    }

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = a11yDescription
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
            Canvas(modifier = Modifier.size(ringSize)) {
                val strokeWidth = 6.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                val progress = animatedProgressState.value
                if (clamped != null && progress > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (clamped != null) "$clamped%" else unavailableText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (clamped != null) MaterialTheme.colorScheme.onSurface else extras.textTertiary,
                    maxLines = 1
                )
                if (isCharging) {
                    Text(
                        text = "CHG",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.statusConnected,
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = extras.textSecondary,
            maxLines = 1
        )
    }
}
