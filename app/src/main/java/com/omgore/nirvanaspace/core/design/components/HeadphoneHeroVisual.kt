package com.omgore.nirvanaspace.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.omgore.nirvanaspace.core.database.AnimationIntensity
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision spatial-audio earbud silhouette rendered in Compose Canvas.
 * Reads animated Float states strictly inside the draw lambda to avoid full-screen recomposition.
 */
@Composable
fun HeadphoneHeroVisual(
    isConnected: Boolean,
    isAudioPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val extras = NirvanaTheme.extras
    val animate = extras.animationIntensity != AnimationIntensity.OFF

    val connectionScaleState = animateFloatAsState(
        targetValue = if (isConnected) 1f else 0.94f,
        animationSpec = tween(extras.animDuration(500), easing = FastOutSlowInEasing),
        label = "hero_scale"
    )

    val pulseState = if (animate && isConnected) {
        val inf = rememberInfiniteTransition(label = "hero_wave")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isAudioPlaying) 1800 else 3400,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave_phase"
        )
    } else {
        rememberUpdatedState(0.35f)
    }

    val primarySurface = if (extras.isDark) Color(0xFF1A1E26) else Color(0xFFECEFF4)
    val shellHighlight = if (extras.isDark) Color(0xFF282E3A) else Color(0xFFF6F8FB)
    val shellStroke = if (extras.isDark) Color(0xFF39414F) else Color(0xFFC2CAD8)
    val earTipColor = if (extras.isDark) Color(0xFF0C0E12) else Color(0xFF2B313C)
    val accent = extras.accent
    val a11yText = when {
        isConnected && isAudioPlaying -> "Headphones connected and playing audio"
        isConnected -> "Headphones connected"
        else -> "No headphones connected"
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .semantics { contentDescription = a11yText }
    ) {
        val scale = connectionScaleState.value
        val pulse = pulseState.value
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = size.minDimension * 0.43f * scale

        // Ambient radial glow behind connected hardware
        if (isConnected) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.14f + 0.08f * pulse),
                        accent.copy(alpha = 0.03f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * (1.35f + 0.16f * pulse)
                ),
                radius = baseRadius * (1.35f + 0.16f * pulse),
                center = Offset(cx, cy)
            )
        }

        // Precision radar/dial concentric reference rings
        drawCircle(
            color = if (isConnected) accent.copy(alpha = 0.36f) else shellStroke.copy(alpha = 0.45f),
            radius = baseRadius * 0.94f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = shellStroke.copy(alpha = 0.32f),
            radius = baseRadius * (1.14f + if (isConnected) 0.04f * pulse else 0f),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )

        // Subtle radial degree ticks (audio dial feel)
        val tickInner = baseRadius * 1.00f
        val tickOuter = baseRadius * 1.05f
        for (i in 0 until 24) {
            val angleRad = Math.toRadians((i * 15).toDouble())
            val isMajor = i % 6 == 0
            val len = if (isMajor) 2.5.dp.toPx() else 0f
            drawLine(
                color = if (isConnected && isMajor) accent.copy(alpha = 0.7f) else shellStroke.copy(alpha = 0.45f),
                start = Offset(
                    cx + (cos(angleRad) * tickInner).toFloat(),
                    cy + (sin(angleRad) * tickInner).toFloat()
                ),
                end = Offset(
                    cx + (cos(angleRad) * (tickOuter + len)).toFloat(),
                    cy + (sin(angleRad) * (tickOuter + len)).toFloat()
                ),
                strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Acoustic wave arcs when connected
        if (isConnected) {
            val arcRadius = baseRadius * (1.20f + 0.07f * pulse)
            val arcStroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = accent.copy(alpha = if (isAudioPlaying) 0.78f else 0.42f),
                startAngle = 152f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, cy - arcRadius),
                size = Size(arcRadius * 2, arcRadius * 2),
                style = arcStroke
            )
            drawArc(
                color = accent.copy(alpha = if (isAudioPlaying) 0.78f else 0.42f),
                startAngle = -28f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(cx - arcRadius, cy - arcRadius),
                size = Size(arcRadius * 2, arcRadius * 2),
                style = arcStroke
            )
        }

        // Asymmetric precision charging capsule positioned gracefully at lower-right behind stems
        val budOffsetX = 38.dp.toPx() * scale
        val budCenterY = cy - 6.dp.toPx()

        // Left earbud tilted slightly inward (-16°)
        rotate(degrees = -16f, pivot = Offset(cx - budOffsetX, budCenterY)) {
            drawSculptedBud(
                center = Offset(cx - budOffsetX, budCenterY),
                isLeft = true,
                scale = scale,
                shellColor = primarySurface,
                highlightColor = shellHighlight,
                strokeColor = if (isConnected) accent.copy(alpha = 0.72f) else shellStroke,
                tipColor = earTipColor,
                accentColor = accent,
                isConnected = isConnected
            )
        }

        // Right earbud tilted slightly inward (+16°) and subtly staggered for depth
        rotate(degrees = 16f, pivot = Offset(cx + budOffsetX, budCenterY - 6.dp.toPx())) {
            drawSculptedBud(
                center = Offset(cx + budOffsetX, budCenterY - 6.dp.toPx()),
                isLeft = false,
                scale = scale,
                shellColor = primarySurface,
                highlightColor = shellHighlight,
                strokeColor = if (isConnected) accent.copy(alpha = 0.72f) else shellStroke,
                tipColor = earTipColor,
                accentColor = accent,
                isConnected = isConnected
            )
        }

        // Horizontal audio waveform baseline connecting bottom of dial
        val waveWidth = 44.dp.toPx() * scale
        val waveY = cy + 62.dp.toPx()
        val barCount = 9
        val spacing = waveWidth / (barCount - 1)
        for (i in 0 until barCount) {
            val centerFactor = 1f - kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
            val barH = if (isConnected) {
                (4f + 12f * centerFactor * (if (isAudioPlaying) pulse else 0.35f)).dp.toPx()
            } else {
                3.dp.toPx()
            }
            val x = cx - waveWidth / 2f + i * spacing
            drawLine(
                color = if (isConnected) accent.copy(alpha = 0.4f + 0.5f * centerFactor) else shellStroke.copy(alpha = 0.45f),
                start = Offset(x, waveY - barH / 2f),
                end = Offset(x, waveY + barH / 2f),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSculptedBud(
    center: Offset,
    isLeft: Boolean,
    scale: Float,
    shellColor: Color,
    highlightColor: Color,
    strokeColor: Color,
    tipColor: Color,
    accentColor: Color,
    isConnected: Boolean
) {
    val dir = if (isLeft) -1f else 1f
    val stemW = 13.dp.toPx() * scale
    val stemH = 48.dp.toPx() * scale
    val stemTopLeft = Offset(
        x = center.x + dir * 5.dp.toPx() * scale - stemW / 2f,
        y = center.y + 4.dp.toPx() * scale
    )

    // Tapered stem body
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(highlightColor, shellColor),
            startY = stemTopLeft.y,
            endY = stemTopLeft.y + stemH
        ),
        topLeft = stemTopLeft,
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW / 2f, stemW / 2f)
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = stemTopLeft,
        size = Size(stemW, stemH),
        cornerRadius = CornerRadius(stemW / 2f, stemW / 2f),
        style = Stroke(width = 1.2.dp.toPx())
    )

    // Outer acoustic touch strip
    val stripX = center.x + dir * 5.dp.toPx() * scale
    drawLine(
        color = if (isConnected) accentColor.copy(alpha = 0.85f) else strokeColor.copy(alpha = 0.6f),
        start = Offset(stripX, stemTopLeft.y + 13.dp.toPx() * scale),
        end = Offset(stripX, stemTopLeft.y + 27.dp.toPx() * scale),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Sculpted acoustic head chamber (oval pill)
    val headW = 36.dp.toPx() * scale
    val headH = 29.dp.toPx() * scale
    val headTopLeft = Offset(center.x - headW / 2f, center.y - headH / 2f)
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(highlightColor, shellColor),
            center = Offset(center.x + dir * 4.dp.toPx(), center.y - 5.dp.toPx()),
            radius = headW * 0.85f
        ),
        topLeft = headTopLeft,
        size = Size(headW, headH),
        cornerRadius = CornerRadius(headH / 2f, headH / 2f)
    )
    drawRoundRect(
        color = strokeColor,
        topLeft = headTopLeft,
        size = Size(headW, headH),
        cornerRadius = CornerRadius(headH / 2f, headH / 2f),
        style = Stroke(width = 1.3.dp.toPx())
    )

    // Silicone eartip angled softly inward
    val tipW = 14.dp.toPx() * scale
    val tipH = 18.dp.toPx() * scale
    val tipTopLeft = Offset(
        x = center.x - dir * (headW * 0.52f) - tipW / 2f + dir * 2.dp.toPx(),
        y = center.y - tipH / 2f + 1.dp.toPx()
    )
    drawRoundRect(
        color = tipColor,
        topLeft = tipTopLeft,
        size = Size(tipW, tipH),
        cornerRadius = CornerRadius(tipW / 2f, tipW / 2f)
    )
}
