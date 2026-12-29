package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.BrandLightOrange
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandPeach
import com.example.ui.theme.StatusGoldGlow
import com.example.ui.theme.StatusSparkle
import com.example.ui.theme.StockBookTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated Santoor-inspired glowing love emblem drawn purely with Jetpack Compose Canvas.
 * Combines swirling ribbon teardrop-heart curves, blooming lotus glow rings, floating bobbing
 * motion, and orbiting twinkle sparkles.
 */
@Composable
fun SantoorLoveEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    ambienceMode: AmbienceMode = AmbienceMode.FULL
) {
    val extras = StockBookTheme.extras
    val animated = ambienceMode != AmbienceMode.OFF

    val transition = rememberInfiniteTransition(label = "santoor_emblem")
    val glowPulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "santoor_glow"
    )
    val floatPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "santoor_float"
    )
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "santoor_orbit"
    )

    val effectivePulse = if (animated) glowPulse else 1f
    val bobY = if (animated) sin(floatPhase) * 0.032f else 0f
    val orbit = if (animated) orbitAngle else 0f
    val ringAlpha = if (extras.isDark) 0.55f else 0.42f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f + h * bobY
        val u = minOf(w, h) * 0.46f

        // Outer breathing radial peach/orange aura glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (extras.isDark) StatusGoldGlow else BrandLightOrange).copy(alpha = (if (extras.isDark) 0.46f else 0.36f)),
                    BrandPeach.copy(alpha = if (extras.isDark) 0.16f else 0.25f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = u * 1.18f * effectivePulse
            ),
            radius = u * 1.18f * effectivePulse,
            center = Offset(cx, cy)
        )

        // Delicate luminous halo ring
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    BrandPeach.copy(alpha = ringAlpha),
                    BrandOrange.copy(alpha = ringAlpha * 1.1f),
                    StatusSparkle.copy(alpha = ringAlpha * 0.9f),
                    BrandPeach.copy(alpha = ringAlpha)
                ),
                center = Offset(cx, cy)
            ),
            radius = u * 0.88f * (0.97f + 0.03f * effectivePulse),
            center = Offset(cx, cy),
            style = Stroke(width = (u * 0.035f).coerceAtLeast(1.8f))
        )

        // Soft glowing petal backdrop behind heart
        rotate(degrees = orbit * 0.25f, pivot = Offset(cx, cy)) {
            for (i in 0 until 8) {
                val ang = i * 45.0 * PI / 180.0
                val pc = Offset(
                    cx + (cos(ang) * u * 0.44f).toFloat(),
                    cy + (sin(ang) * u * 0.44f).toFloat()
                )
                drawCircle(
                    color = (if (i % 2 == 0) BrandPeach else BrandLightOrange).copy(alpha = if (extras.isDark) 0.20f else 0.28f),
                    radius = u * 0.26f,
                    center = pc
                )
            }
        }

        // Core Santoor-style swirling heart ribbon emblem
        drawSantoorHeartGlyph(
            center = Offset(cx, cy + u * 0.04f),
            unit = u * 0.72f,
            isDark = extras.isDark
        )

        // Orbiting twinkle sparkles
        if (animated) {
            val sparkleCount = if (ambienceMode == AmbienceMode.FULL) 5 else 3
            for (i in 0 until sparkleCount) {
                val angRad = ((orbit + i * (360f / sparkleCount)) * PI / 180.0)
                val dist = u * (0.92f + 0.08f * sin(floatPhase * 2f + i))
                val sx = cx + (cos(angRad) * dist).toFloat()
                val sy = cy + (sin(angRad) * dist).toFloat()
                val twinkle = 0.55f + 0.45f * sin(floatPhase * 2.5f + i * 1.4f)
                drawEmblemSparkle(
                    center = Offset(sx, sy),
                    radius = u * 0.12f * twinkle,
                    color = (if (extras.isDark) StatusSparkle else BrandDarkOrange).copy(alpha = twinkle * (if (extras.isDark) 0.95f else 0.78f))
                )
            }
        }
    }
}

/**
 * Reusable Santoor-style swirling love ribbon glyph (can also float subtly in the background).
 */
fun DrawScope.drawSantoorHeartGlyph(
    center: Offset,
    unit: Float,
    isDark: Boolean,
    alpha: Float = 1f
) {
    val heartFill = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFD8B5).copy(alpha = alpha),
            BrandLightOrange.copy(alpha = alpha),
            BrandOrange.copy(alpha = alpha),
            BrandDarkOrange.copy(alpha = alpha)
        ),
        start = Offset(center.x - unit * 0.6f, center.y - unit * 0.7f),
        end = Offset(center.x + unit * 0.6f, center.y + unit * 0.8f)
    )

    // Main plush heart body
    val body = Path().apply {
        moveTo(center.x, center.y + unit * 0.72f)
        cubicTo(
            center.x - unit * 0.98f, center.y + unit * 0.18f,
            center.x - unit * 1.02f, center.y - unit * 0.78f,
            center.x - unit * 0.34f, center.y - unit * 0.76f
        )
        cubicTo(
            center.x - unit * 0.10f, center.y - unit * 0.74f,
            center.x - unit * 0.02f, center.y - unit * 0.50f,
            center.x, center.y - unit * 0.36f
        )
        cubicTo(
            center.x + unit * 0.02f, center.y - unit * 0.50f,
            center.x + unit * 0.10f, center.y - unit * 0.74f,
            center.x + unit * 0.34f, center.y - unit * 0.76f
        )
        cubicTo(
            center.x + unit * 1.02f, center.y - unit * 0.78f,
            center.x + unit * 0.98f, center.y + unit * 0.18f,
            center.x, center.y + unit * 0.72f
        )
        close()
    }
    drawPath(body, brush = heartFill)

    // Graceful luminous outline shimmer
    drawPath(
        path = body,
        color = (if (isDark) BrandPeach else Color.White).copy(alpha = 0.65f * alpha),
        style = Stroke(width = (unit * 0.055f).coerceAtLeast(1.4f), join = StrokeJoin.Round)
    )

    // Santoor-style flowing inner golden/cream ribbon flourish
    val ribbonLeft = Path().apply {
        moveTo(center.x - unit * 0.06f, center.y + unit * 0.44f)
        cubicTo(
            center.x - unit * 0.56f, center.y + unit * 0.08f,
            center.x - unit * 0.58f, center.y - unit * 0.46f,
            center.x - unit * 0.20f, center.y - unit * 0.44f
        )
    }
    drawPath(
        path = ribbonLeft,
        color = Color(0xFFFFF5EA).copy(alpha = 0.92f * alpha),
        style = Stroke(width = (unit * 0.095f).coerceAtLeast(2f), cap = StrokeCap.Round)
    )

    // Inner delicate twin swirl crest
    val swirlRight = Path().apply {
        moveTo(center.x + unit * 0.18f, center.y - unit * 0.46f)
        cubicTo(
            center.x + unit * 0.52f, center.y - unit * 0.40f,
            center.x + unit * 0.48f, center.y + unit * 0.04f,
            center.x + unit * 0.08f, center.y + unit * 0.28f
        )
    }
    drawPath(
        path = swirlRight,
        color = StatusSparkle.copy(alpha = 0.88f * alpha),
        style = Stroke(width = (unit * 0.065f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
    )

    // Radiant center pearl droplet
    drawCircle(
        color = Color(0xFFFFF5EA).copy(alpha = 0.95f * alpha),
        radius = unit * 0.11f,
        center = Offset(center.x, center.y - unit * 0.06f)
    )
}

private fun DrawScope.drawEmblemSparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}
