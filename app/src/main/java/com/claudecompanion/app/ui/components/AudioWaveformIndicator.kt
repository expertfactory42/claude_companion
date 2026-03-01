package com.claudecompanion.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
fun AudioWaveformIndicator(
    isActive: Boolean,
    audioLevel: Float,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 5
) {
    val infiniteTransition = rememberInfiniteTransition(label = "waveform")

    val animationProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave"
    )

    Canvas(
        modifier = modifier
            .width((barCount * 12).dp)
            .height(48.dp)
    ) {
        val barWidth = size.width / (barCount * 2f)
        val maxBarHeight = size.height * 0.8f
        val minBarHeight = size.height * 0.15f

        for (i in 0 until barCount) {
            val phase = sin((animationProgress + i * 0.3f) * Math.PI).toFloat()
            val heightFraction = if (isActive) {
                0.3f + audioLevel * 0.5f + phase * 0.2f
            } else {
                0.15f
            }
            val barHeight = (minBarHeight + (maxBarHeight - minBarHeight) * heightFraction)
                .coerceIn(minBarHeight, maxBarHeight)

            val x = i * (barWidth * 2) + barWidth / 2
            val y = (size.height - barHeight) / 2

            drawRoundRect(
                color = color.copy(alpha = if (isActive) 1f else 0.4f),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}
