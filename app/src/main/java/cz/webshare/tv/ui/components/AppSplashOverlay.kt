package cz.webshare.tv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Netflix-inspired cinematic launch animation for Webshare TV.
 * Plays smoothly while the initial catalog loads in the background, then
 * zooms and fades seamlessly into the ready Home screen.
 */
@Composable
fun AppSplashOverlay(
    isDataReady: Boolean,
    onFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.68f) }
    val logoAlpha = remember { Animatable(0f) }
    val glowAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetX = remember { Animatable(22f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    var finished by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "splash_pulse")
    val barOffset by pulseTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "splash_bar"
    )

    val cinematicEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    suspend fun runExitAnimation() {
        if (finished) return
        finished = true
        exitScale.snapTo(1f)
        kotlinx.coroutines.coroutineScope {
            launch {
                exitScale.animateTo(1.09f, animationSpec = tween(420, easing = cinematicEasing))
            }
            launch {
                exitAlpha.animateTo(0f, animationSpec = tween(380, easing = FastOutSlowInEasing))
            }
        }
        onFinished()
    }

    LaunchedEffect(Unit) {
        // Phase 1: Emblem + ambient crimson glow reveal
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1.06f, animationSpec = tween(520, easing = cinematicEasing))
            logoScale.animateTo(1.0f, animationSpec = tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            glowAlpha.animateTo(0.85f, animationSpec = tween(700, easing = FastOutSlowInEasing))
        }

        delay(280L)

        // Phase 2: Brand wordmark slides in cleanly
        launch {
            titleAlpha.animateTo(1f, animationSpec = tween(460, easing = FastOutSlowInEasing))
        }
        launch {
            titleOffsetX.animateTo(0f, animationSpec = tween(480, easing = cinematicEasing))
        }
    }

    // Hold at least 1450ms for the full animation beat before exiting once data is ready
    LaunchedEffect(isDataReady) {
        if (!isDataReady) return@LaunchedEffect
        delay(1450L)
        runExitAnimation()
    }

    // Safety cap: never trap the user on splash for more than 2.6s even on a slow network
    LaunchedEffect(Unit) {
        delay(2600L)
        runExitAnimation()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .background(Color(0xFF060608)),
        contentAlignment = Alignment.Center
    ) {
        // Subtle expanding crimson cinema glow behind the logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.48f)
            val radius = maxOf(size.width, size.height) * 0.52f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        TvColors.NetflixRed.copy(alpha = 0.28f * glowAlpha.value),
                        Color(0xFF2B070A).copy(alpha = 0.16f * glowAlpha.value),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                )
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                // Iconic Webshare TV "W" Emblem
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer {
                            alpha = logoAlpha.value
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A0A0A))
                        .border(3.dp, TvColors.NetflixRed, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "W",
                        color = TvColors.NetflixRed,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Spacer(modifier = Modifier.width(20.dp))

                Column(
                    modifier = Modifier.graphicsLayer {
                        alpha = titleAlpha.value
                        translationX = titleOffsetX.value
                    }
                ) {
                    Text(
                        text = "WEBSHARE TV",
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.2.sp
                    )
                    Text(
                        text = "FILMY A SERIÁLY V KINO KVALITĚ",
                        color = TvColors.TextSecondary.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.0.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            // Sleek Netflix-style crimson shimmer loading bar
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(3.dp)
                    .graphicsLayer { alpha = titleAlpha.value * 0.9f }
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x26FFFFFF))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val segW = size.width * 0.42f
                    val startX = (size.width * barOffset) - segW * 0.5f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                TvColors.NetflixRed,
                                Color(0xFFFF4D57),
                                Color.Transparent
                            ),
                            startX = startX,
                            endX = startX + segW
                        )
                    )
                }
            }
        }
    }
}
