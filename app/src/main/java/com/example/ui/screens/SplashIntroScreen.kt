package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.BiText
import com.example.ui.components.SantoorLoveEmblem
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.BrandLightOrange
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandPeach
import com.example.ui.theme.StockBookTheme
import com.example.ui.theme.TeluguFontFamily
import kotlinx.coroutines.delay

/**
 * Full-screen magical initial loading introduction with animated Santoor-style love emblem,
 * soft glowing peach/orange light effects, stacked Telugu + English title reveal, and smooth
 * transition into the Welcome screen.
 */
@Composable
fun SplashIntroScreen(
    ambienceMode: AmbienceMode,
    onFinished: () -> Unit
) {
    val extras = StockBookTheme.extras
    var emblemVisible by remember { mutableStateOf(false) }
    var textVisible by remember { mutableStateOf(false) }

    val emblemScale by animateFloatAsState(
        targetValue = if (emblemVisible) 1f else 0.35f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "splash_emblem_scale"
    )

    val pulseTransition = rememberInfiniteTransition(label = "splash_aura")
    val auraPulse by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "splash_aura_pulse"
    )

    LaunchedEffect(Unit) {
        emblemVisible = true
        delay(320)
        textVisible = true
        delay(2250)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)
            val maxR = minOf(size.width, size.height) * 0.62f * auraPulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (extras.isDark) BrandOrange else BrandPeach).copy(alpha = if (extras.isDark) 0.28f else 0.58f),
                        BrandLightOrange.copy(alpha = if (extras.isDark) 0.10f else 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(modifier = Modifier.scale(emblemScale), contentAlignment = Alignment.Center) {
                SantoorLoveEmblem(size = 186.dp, ambienceMode = ambienceMode)
            }

            Spacer(Modifier.height(18.dp))

            AnimatedVisibility(
                visible = textVisible,
                enter = fadeIn(tween(700)) + slideInVertically(tween(700)) { it / 3 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BiText(
                        resId = R.string.welcome_heading,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp
                        ),
                        color = if (extras.isDark) BrandPeach else extras.darkOrange,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    BiText(
                        resId = R.string.brand_title_display,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "With lots of love, అమ్మ",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = TeluguFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (extras.isDark) BrandLightOrange else extras.darkOrange,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "With lots of love, Amma",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        LoadingDotsIndicator(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
        )
    }
}

@Composable
private fun LoadingDotsIndicator(modifier: Modifier = Modifier) {
    val extras = StockBookTheme.extras
    val transition = rememberInfiniteTransition(label = "loading_dots")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Restart),
        label = "dots_wave"
    )
    Canvas(modifier = modifier.size(width = 68.dp, height = 16.dp)) {
        val spacing = size.width / 3f
        for (i in 0 until 3) {
            val dist = kotlin.math.abs(wave - i).coerceAtMost(1f)
            val scale = 0.6f + 0.65f * (1f - dist)
            val cx = spacing * i + spacing / 2f
            drawCircle(
                color = (if (extras.isDark) BrandPeach else extras.orange).copy(alpha = 0.45f + 0.55f * (1f - dist)),
                radius = 5.dp.toPx() * scale * 0.7f,
                center = Offset(cx, size.height / 2f)
            )
        }
    }
}
