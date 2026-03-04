package com.claudecompanion.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.claudecompanion.app.ui.theme.Primary
import com.claudecompanion.app.ui.theme.Secondary
import kotlin.math.sin

@Composable
fun VoiceOrb(
    isUserSpeaking: Boolean,
    isAiSpeaking: Boolean,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val transition = rememberInfiniteTransition(label = "orb")

    // Slow idle pulse
    val idlePulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle"
    )

    // Faster active pulse
    val activePulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "active"
    )

    // Secondary ring animation
    val ringPulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring"
    )

    val coreColor: Color
    val glowColor: Color
    val pulseScale: Float

    when {
        isUserSpeaking -> {
            coreColor = Primary            // indigo
            glowColor = Primary.copy(alpha = 0.4f)
            pulseScale = 1.0f + activePulse * 0.15f
        }
        isAiSpeaking -> {
            coreColor = Secondary          // purple
            glowColor = Secondary.copy(alpha = 0.4f)
            pulseScale = 1.0f + activePulse * 0.12f
        }
        isConnected -> {
            coreColor = Primary.copy(alpha = 0.7f)
            glowColor = Primary.copy(alpha = 0.15f)
            pulseScale = 1.0f + idlePulse * 0.05f
        }
        else -> {
            coreColor = Color.Gray.copy(alpha = 0.3f)
            glowColor = Color.Transparent
            pulseScale = 1.0f
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension / 2f * 0.45f

        // Outer glow ring
        if (isConnected) {
            val ringRadius = baseRadius * (1.4f + ringPulse * 0.15f)
            drawCircle(
                color = glowColor.copy(alpha = glowColor.alpha * 0.3f),
                radius = ringRadius,
                center = center
            )
        }

        // Mid glow
        val glowRadius = baseRadius * pulseScale * 1.3f
        drawCircle(
            color = glowColor,
            radius = glowRadius,
            center = center
        )

        // Core orb with gradient
        val coreRadius = baseRadius * pulseScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreColor.copy(alpha = 0.9f),
                    coreColor.copy(alpha = 0.6f),
                    coreColor.copy(alpha = 0.2f)
                ),
                center = center,
                radius = coreRadius
            ),
            radius = coreRadius,
            center = center
        )

        // Inner bright core
        drawCircle(
            color = coreColor,
            radius = coreRadius * 0.5f,
            center = center
        )
    }
}
