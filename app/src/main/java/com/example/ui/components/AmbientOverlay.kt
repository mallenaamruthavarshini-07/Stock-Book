package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.CocoaCanvas
import com.example.ui.theme.CocoaSurface
import com.example.ui.theme.StockBookTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ButterflySeed(
    val xStart: Float,
    val yBase: Float,
    val speed: Float,
    val amplitude: Float,
    val phase: Float,
    val size: Float,
    val direction: Float // 1f left->right, -1f right->left
)

private data class FloatParticleSeed(
    val x: Float,
    val yOffset: Float,
    val speed: Float,
    val sway: Float,
    val size: Float,
    val phase: Float
)

/**
 * Full-screen continuous magical Jetpack Compose Canvas background featuring:
 * - Curved sine-wave flying butterflies with flapping double wings
 * - Upward floating translucent hearts with gentle fade
 * - Floating Santoor-style love symbols with glowing aura
 * - Gently rotating and blooming flowers
 * - Visibly twinkling golden sparkles (extra luminous in Cocoa Dark mode)
 * - Soft radial peach/orange glowing particles
 *
 * Honors [AmbienceMode] (FULL / SUBTLE / OFF) everywhere in the app.
 */
@Composable
fun AmbientMagicBackground(
    mode: AmbienceMode,
    modifier: Modifier = Modifier,
    boostIntensity: Boolean = false
) {
    val extras = StockBookTheme.extras
    val bgTop = if (extras.isDark) Color(0xFF211610) else Color(0xFFFFF8F0)
    val bgMid = if (extras.isDark) CocoaCanvas else Color(0xFFFFF5EA)
    val bgBottom = if (extras.isDark) Color(0xFF150E0A) else Color(0xFFFFE5CA)

    if (mode == AmbienceMode.OFF) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
        }
        return
    }

    val intensityBase = if (mode == AmbienceMode.FULL) 1.0f else 0.52f
    val alphaScale = (if (boostIntensity) intensityBase * 1.25f else intensityBase).coerceAtMost(1.35f)

    val transition = rememberInfiniteTransition(label = "ambient_magic")
    val clock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_clock"
    )
    val flap by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "butterfly_flap"
    )
    val twinkleClock by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkle_twinkle"
    )

    val butterflies = remember {
        listOf(
            ButterflySeed(0.05f, 0.14f, 1.0f, 0.052f, 0.2f, 22f, 1f),
            ButterflySeed(0.60f, 0.32f, 0.82f, 0.058f, 1.6f, 18f, -1f),
            ButterflySeed(0.28f, 0.58f, 1.12f, 0.044f, 3.0f, 20f, 1f),
            ButterflySeed(0.82f, 0.74f, 0.90f, 0.048f, 4.3f, 23f, -1f),
            ButterflySeed(0.16f, 0.86f, 0.74f, 0.036f, 5.2f, 16f, 1f)
        )
    }
    val hearts = remember {
        listOf(
            FloatParticleSeed(0.10f, 0.16f, 1.0f, 0.025f, 13f, 0.2f),
            FloatParticleSeed(0.88f, 0.28f, 1.15f, 0.028f, 15f, 1.4f),
            FloatParticleSeed(0.26f, 0.52f, 0.88f, 0.020f, 11f, 2.5f),
            FloatParticleSeed(0.72f, 0.68f, 1.05f, 0.022f, 12f, 3.7f),
            FloatParticleSeed(0.48f, 0.84f, 0.95f, 0.024f, 14f, 4.9f),
            FloatParticleSeed(0.14f, 0.94f, 1.25f, 0.018f, 10f, 5.6f)
        )
    }
    val santoorSymbols = remember {
        listOf(
            FloatParticleSeed(0.16f, 0.30f, 0.65f, 0.02f, 15f, 0.8f),
            FloatParticleSeed(0.84f, 0.50f, 0.75f, 0.022f, 16f, 2.6f),
            FloatParticleSeed(0.32f, 0.78f, 0.55f, 0.018f, 13f, 4.2f)
        )
    }
    val flowers = remember {
        listOf(
            FloatParticleSeed(0.90f, 0.10f, 1.0f, 0f, 30f, 0f),
            FloatParticleSeed(0.08f, 0.44f, 0.72f, 0f, 24f, 1.6f),
            FloatParticleSeed(0.92f, 0.86f, 0.84f, 0f, 28f, 2.9f),
            FloatParticleSeed(0.12f, 0.88f, 0.68f, 0f, 22f, 4.1f)
        )
    }
    val sparkles = remember {
        listOf(
            FloatParticleSeed(0.14f, 0.12f, 1.0f, 0f, 10f, 0.1f),
            FloatParticleSeed(0.76f, 0.08f, 1.4f, 0f, 12f, 1.0f),
            FloatParticleSeed(0.42f, 0.20f, 0.9f, 0f, 9f, 2.1f),
            FloatParticleSeed(0.91f, 0.36f, 1.2f, 0f, 11f, 3.0f),
            FloatParticleSeed(0.22f, 0.48f, 1.3f, 0f, 9f, 3.8f),
            FloatParticleSeed(0.68f, 0.56f, 0.85f, 0f, 10f, 4.5f),
            FloatParticleSeed(0.82f, 0.80f, 1.1f, 0f, 11f, 5.2f),
            FloatParticleSeed(0.36f, 0.88f, 1.35f, 0f, 9f, 0.6f),
            FloatParticleSeed(0.55f, 0.38f, 1.15f, 0f, 8f, 2.8f),
            FloatParticleSeed(0.07f, 0.66f, 1.05f, 0f, 10f, 1.7f)
        )
    }
    val glowParticles = remember {
        listOf(
            FloatParticleSeed(0.20f, 0.22f, 0.5f, 0.04f, 26f, 0.4f),
            FloatParticleSeed(0.78f, 0.18f, 0.6f, 0.05f, 30f, 1.9f),
            FloatParticleSeed(0.50f, 0.62f, 0.45f, 0.03f, 34f, 3.3f),
            FloatParticleSeed(0.25f, 0.80f, 0.55f, 0.04f, 24f, 4.8f)
        )
    }

    val orbPeach = extras.peach.copy(alpha = ((if (extras.isDark) 0.14f else 0.48f) * alphaScale).coerceAtMost(0.75f))
    val orbOrange = extras.lightOrange.copy(alpha = ((if (extras.isDark) 0.16f else 0.28f) * alphaScale).coerceAtMost(0.55f))
    val wingPrimary = extras.orange.copy(alpha = ((if (extras.isDark) 0.62f else 0.46f) * alphaScale).coerceAtMost(0.85f))
    val wingAccent = extras.peach.copy(alpha = ((if (extras.isDark) 0.55f else 0.72f) * alphaScale).coerceAtMost(0.9f))
    val heartColor = extras.heart.copy(alpha = ((if (extras.isDark) 0.44f else 0.34f) * alphaScale).coerceAtMost(0.72f))
    val flowerPetal = extras.lightOrange.copy(alpha = ((if (extras.isDark) 0.28f else 0.30f) * alphaScale).coerceAtMost(0.55f))
    val flowerCenter = extras.sparkle.copy(alpha = ((if (extras.isDark) 0.52f else 0.46f) * alphaScale).coerceAtMost(0.85f))
    val sparkleColor = (if (extras.isDark) Color(0xFFFFE6A3) else Color(0xFFDF852A)).copy(
        alpha = ((if (extras.isDark) 0.85f else 0.60f) * alphaScale).coerceAtMost(1f)
    )
    val glowDotColor = extras.peach.copy(alpha = ((if (extras.isDark) 0.22f else 0.38f) * alphaScale).coerceAtMost(0.55f))

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))

        // Warm cocoa depth radial glow for dark theme / sunny peach halo for light theme
        val orb1Center = Offset(w * (0.20f + 0.08f * sin(clock * 2f * PI.toFloat())), h * 0.14f)
        drawCircle(
            brush = Brush.radialGradient(listOf(orbPeach, Color.Transparent), orb1Center, w * 0.60f),
            radius = w * 0.60f,
            center = orb1Center
        )
        val orb2Center = Offset(w * (0.84f - 0.06f * cos(clock * 2f * PI.toFloat())), h * 0.58f)
        drawCircle(
            brush = Brush.radialGradient(listOf(orbOrange, Color.Transparent), orb2Center, w * 0.64f),
            radius = w * 0.64f,
            center = orb2Center
        )
        if (extras.isDark) {
            drawCircle(
                brush = Brush.radialGradient(listOf(CocoaSurface.copy(alpha = 0.6f), Color.Transparent), Offset(w * 0.5f, h * 0.45f), w * 0.72f),
                radius = w * 0.72f,
                center = Offset(w * 0.5f, h * 0.45f)
            )
        }

        // Soft drifting radial peach/orange glowing particles
        glowParticles.forEach { g ->
            val gx = w * (g.x + g.sway * sin(clock * 2f * PI.toFloat() * g.speed + g.phase))
            val gy = h * (g.yOffset + 0.03f * cos(clock * 2f * PI.toFloat() * g.speed + g.phase))
            val gr = g.size * density * 0.75f
            drawCircle(
                brush = Brush.radialGradient(listOf(glowDotColor, Color.Transparent), Offset(gx, gy), gr),
                radius = gr,
                center = Offset(gx, gy)
            )
        }

        // Gently rotating and blooming flowers
        flowers.forEach { f ->
            val cx = w * f.x
            val cy = h * f.yOffset
            val angle = (clock * 360f * f.speed) + (f.phase * 40f)
            val bloom = 0.84f + 0.16f * sin(clock * 2f * PI.toFloat() * 2f + f.phase)
            drawFlower(Offset(cx, cy), f.size * density * 0.5f * bloom, angle, flowerPetal, flowerCenter)
        }

        // Floating Santoor-style miniature love symbols
        santoorSymbols.forEach { s ->
            val progress = (s.yOffset - clock * s.speed).mod(1f)
            val cx = w * (s.x + s.sway * sin(clock * 4f * PI.toFloat() + s.phase))
            val cy = h * progress
            val fade = (sin(progress * PI.toFloat()) * 0.55f * alphaScale).coerceIn(0f, 0.75f)
            if (fade > 0.03f) {
                drawSantoorHeartGlyph(
                    center = Offset(cx, cy),
                    unit = s.size * density * 0.52f,
                    isDark = extras.isDark,
                    alpha = fade
                )
            }
        }

        // Rising floating hearts with soft fade
        hearts.forEach { p ->
            val progress = (p.yOffset - clock * p.speed).mod(1f)
            val cx = w * (p.x + p.sway * sin(clock * 4f * PI.toFloat() + p.phase))
            val cy = h * progress
            val fade = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
            drawHeart(Offset(cx, cy), p.size * density * 0.52f, heartColor.copy(alpha = heartColor.alpha * fade))
        }

        // Moving butterflies along curved sine-wave paths with flapping wings
        butterflies.forEach { b ->
            val t = ((b.xStart + clock * b.speed) % 1.24f) - 0.12f
            val px = if (b.direction > 0f) t else (1f - t)
            val py = b.yBase + b.amplitude * sin(t * 9f + b.phase)
            val wingSpread = 0.28f + 0.72f * ((sin(flap + b.phase) + 1f) * 0.5f)
            drawButterfly(
                center = Offset(px * w, py * h),
                unit = b.size * density * 0.45f,
                wingSpread = wingSpread,
                facingRight = b.direction > 0f,
                primary = wingPrimary,
                accent = wingAccent
            )
        }

        // Twinkling 4-point sparkles (especially vivid in Dark mode)
        sparkles.forEachIndexed { idx, s ->
            val raw = (sin(twinkleClock * s.speed + idx * 1.15f) + 1f) * 0.5f
            val twinkle = 0.22f + 0.78f * raw * raw
            val cx = s.x * w
            val cy = s.yOffset * h
            val r = s.size * density * 0.50f * twinkle
            if (extras.isDark && twinkle > 0.55f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(sparkleColor.copy(alpha = 0.35f * twinkle), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r * 2.2f
                    ),
                    radius = r * 2.2f,
                    center = Offset(cx, cy)
                )
            }
            drawSparkle(
                center = Offset(cx, cy),
                radius = r,
                color = sparkleColor.copy(alpha = sparkleColor.alpha * twinkle)
            )
        }
    }
}

private fun DrawScope.drawButterfly(
    center: Offset,
    unit: Float,
    wingSpread: Float,
    facingRight: Boolean,
    primary: Color,
    accent: Color
) {
    val tilt = if (facingRight) -15f else 15f
    rotate(degrees = tilt, pivot = center) {
        val leftWing = Path().apply {
            moveTo(center.x, center.y)
            cubicTo(
                center.x - unit * 1.65f * wingSpread, center.y - unit * 1.55f,
                center.x - unit * 2.15f * wingSpread, center.y - unit * 0.08f,
                center.x - unit * 0.25f, center.y + unit * 0.20f
            )
            cubicTo(
                center.x - unit * 1.40f * wingSpread, center.y + unit * 0.58f,
                center.x - unit * 1.05f * wingSpread, center.y + unit * 1.42f,
                center.x, center.y + unit * 0.55f
            )
            close()
        }
        val rightWing = Path().apply {
            moveTo(center.x, center.y)
            cubicTo(
                center.x + unit * 1.65f * wingSpread, center.y - unit * 1.55f,
                center.x + unit * 2.15f * wingSpread, center.y - unit * 0.08f,
                center.x + unit * 0.25f, center.y + unit * 0.20f
            )
            cubicTo(
                center.x + unit * 1.40f * wingSpread, center.y + unit * 0.58f,
                center.x + unit * 1.05f * wingSpread, center.y + unit * 1.42f,
                center.x, center.y + unit * 0.55f
            )
            close()
        }
        drawPath(leftWing, color = primary)
        drawPath(rightWing, color = primary)
        drawCircle(accent, radius = unit * 0.30f * wingSpread, center = Offset(center.x - unit * 0.72f * wingSpread, center.y - unit * 0.42f))
        drawCircle(accent, radius = unit * 0.30f * wingSpread, center = Offset(center.x + unit * 0.72f * wingSpread, center.y - unit * 0.42f))
        drawLine(primary, Offset(center.x, center.y - unit * 0.58f), Offset(center.x, center.y + unit * 0.65f), strokeWidth = unit * 0.16f)
        // Delicate antennae
        drawLine(primary, Offset(center.x, center.y - unit * 0.55f), Offset(center.x - unit * 0.32f, center.y - unit * 0.98f), strokeWidth = unit * 0.08f)
        drawLine(primary, Offset(center.x, center.y - unit * 0.55f), Offset(center.x + unit * 0.32f, center.y - unit * 0.98f), strokeWidth = unit * 0.08f)
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.68f)
        cubicTo(
            center.x - size * 1.15f, center.y - size * 0.04f,
            center.x - size * 0.95f, center.y - size * 0.98f,
            center.x, center.y - size * 0.35f
        )
        cubicTo(
            center.x + size * 0.95f, center.y - size * 0.98f,
            center.x + size * 1.15f, center.y - size * 0.04f,
            center.x, center.y + size * 0.68f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawFlower(center: Offset, radius: Float, rotationDeg: Float, petal: Color, core: Color) {
    rotate(degrees = rotationDeg, pivot = center) {
        for (i in 0 until 6) {
            val angle = i * 60.0 * PI / 180.0
            val pc = Offset(
                center.x + (cos(angle) * radius * 0.52f).toFloat(),
                center.y + (sin(angle) * radius * 0.52f).toFloat()
            )
            drawCircle(color = petal, radius = radius * 0.44f, center = pc)
        }
        drawCircle(color = core, radius = radius * 0.32f, center = center)
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.24f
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
