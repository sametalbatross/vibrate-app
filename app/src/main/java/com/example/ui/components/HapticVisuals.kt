package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PatternCategory
import com.example.data.PatternStep
import kotlin.math.roundToInt

@Composable
fun PulseOrbDial(
    isActive: Boolean,
    speedHz: Float,
    intensityPercent: Int,
    continuousMode: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val onSurface = MaterialTheme.colorScheme.onSurface

    val periodMs = if (continuousMode) {
        420
    } else {
        (1000f / speedHz.coerceIn(0.5f, 16f)).roundToInt().coerceIn(140, 1800)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulseOrb")
    val ripplePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripplePhase"
    )
    val corePulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (periodMs / 2).coerceAtLeast(110), easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "corePulse"
    )

    val intensityFactor = (intensityPercent / 100f).coerceIn(0.15f, 1f)
    val actionLabel = stringResource(
        if (isActive) R.string.motor_tap_stop else R.string.motor_tap_start
    )

    Box(
        modifier = modifier
            .size(236.dp)
            .clip(CircleShape)
            .semantics { contentDescription = actionLabel }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = primaryColor),
                role = Role.Button,
                onClick = onToggle
            )
            .testTag("motor_power_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Outer precision gauge ring
            drawCircle(
                color = outlineColor.copy(alpha = 0.65f),
                radius = maxRadius * 0.94f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Animated ripple rings when motor is active
            if (isActive) {
                for (i in 0..2) {
                    val phase = (ripplePhase + i / 3f) % 1f
                    val radius = maxRadius * (0.48f + phase * 0.46f)
                    val alpha = (1f - phase) * (0.55f * intensityFactor + 0.15f)
                    val ringColor = if (i % 2 == 0) primaryColor else secondaryColor
                    drawCircle(
                        color = ringColor.copy(alpha = alpha),
                        radius = radius,
                        center = center,
                        style = Stroke(width = (3.5f - phase * 2f).dp.toPx())
                    )
                }
            }

            // Core tactile button disk
            val baseCoreRadius = maxRadius * 0.54f
            val animatedRadius = if (isActive) {
                baseCoreRadius * (1f + corePulse * 0.06f * intensityFactor)
            } else {
                baseCoreRadius
            }

            if (isActive) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.42f * intensityFactor),
                            Color.Transparent
                        ),
                        center = center,
                        radius = animatedRadius * 1.45f
                    ),
                    radius = animatedRadius * 1.45f,
                    center = center
                )
            }

            drawCircle(
                brush = if (isActive) {
                    Brush.linearGradient(
                        colors = listOf(primaryColor, primaryColor.copy(alpha = 0.82f)),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(surfaceHigh, surfaceHigh.copy(alpha = 0.85f)),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                },
                radius = animatedRadius,
                center = center
            )

            // Inner metallic ring accent
            drawCircle(
                color = if (isActive) onPrimary.copy(alpha = 0.25f) else outlineColor,
                radius = animatedRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (isActive) Icons.Rounded.Stop else Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = if (isActive) onPrimary else primaryColor,
                modifier = Modifier.size(38.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) onPrimary else onSurface
            )
        }
    }
}

@Composable
fun WaveformTimelineCanvas(
    steps: List<PatternStep>,
    activeStepIndex: Int = -1,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val playingColor = MaterialTheme.colorScheme.secondary
    val pauseTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val baselineColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = baselineColor.copy(alpha = 0.4f),
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )

        if (steps.isEmpty()) return@Canvas

        val totalMs = steps.sumOf { it.durationMs }.coerceAtLeast(1L).toFloat()
        val gapPx = 2.dp.toPx()
        val usableWidth = (size.width - gapPx * (steps.size - 1)).coerceAtLeast(1f)
        var currentX = 0f

        steps.forEachIndexed { index, step ->
            val segWidth = ((step.durationMs / totalMs) * usableWidth).coerceAtLeast(4.dp.toPx())
            val isHighlighted = index == activeStepIndex

            if (step.isPause) {
                val barHeight = if (isHighlighted) 8.dp.toPx() else 4.dp.toPx()
                drawRoundRect(
                    color = if (isHighlighted) playingColor.copy(alpha = 0.65f) else pauseTrackColor,
                    topLeft = Offset(currentX, midY - barHeight / 2f),
                    size = Size(segWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            } else {
                val ampRatio = (step.amplitude / 255f).coerceIn(0.18f, 1f)
                val barHeight = (size.height * 0.86f * ampRatio).coerceAtLeast(10.dp.toPx())
                val barColor = when {
                    isHighlighted -> playingColor
                    else -> activeColor.copy(alpha = 0.55f + 0.45f * ampRatio)
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(currentX, midY - barHeight / 2f),
                    size = Size(segWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }

            currentX += segWidth + gapPx
        }
    }
}

@Composable
fun categoryLabel(category: PatternCategory): String = when (category) {
    PatternCategory.RELAX -> stringResource(R.string.category_relax)
    PatternCategory.MASSAGE -> stringResource(R.string.category_massage)
    PatternCategory.RHYTHM -> stringResource(R.string.category_rhythm)
    PatternCategory.ALERT -> stringResource(R.string.category_alert)
    PatternCategory.CUSTOM -> stringResource(R.string.category_custom)
}

fun formatDurationMs(ms: Long): String {
    return if (ms >= 1000L) {
        val seconds = ms / 1000.0
        String.format(java.util.Locale.US, "%.1f sn", seconds)
    } else {
        "$ms ms"
    }
}
