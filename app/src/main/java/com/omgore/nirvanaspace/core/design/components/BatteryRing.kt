package com.omgore.nirvanaspace.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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

@Composable
fun BatteryRing(
    label: String,
    percent: Int?,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
    ringSize: Dp = 64.dp,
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
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
            Canvas(modifier = Modifier.size(ringSize)) {
                val strokeWidth = 5.5.dp.toPx()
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
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
