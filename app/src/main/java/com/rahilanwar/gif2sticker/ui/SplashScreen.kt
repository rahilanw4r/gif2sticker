package com.rahilanwar.gif2sticker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.R
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.delay

/**
 * Minimal animated splash overlay matching the AMOLED Dark / Light design system.
 * Seamlessly hands off from the Android 12+ system splash screen into the Studio tab.
 */
@Composable
fun SplashScreenOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var started by remember { mutableStateOf(false) }

    val logoScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.80f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "splashLogoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "splashLogoAlpha"
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 420, delayMillis = 120, easing = FastOutSlowInEasing),
        label = "splashTextAlpha"
    )
    val textOffsetY by animateFloatAsState(
        targetValue = if (started) 0f else 18f,
        animationSpec = tween(durationMillis = 420, delayMillis = 120, easing = FastOutSlowInEasing),
        label = "splashTextOffset"
    )

    LaunchedEffect(Unit) {
        started = true
        delay(950L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        val emerald = StudioColors.Emerald
        val glowAlpha = if (StudioColors.IsDark) 0.16f else 0.10f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioColors.Canvas),
            contentAlignment = Alignment.Center
        ) {
            // Subtle ambient emerald radial glow behind the icon
            Canvas(
                modifier = Modifier
                    .size(260.dp)
                    .graphicsLayer { alpha = logoAlpha }
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            emerald.copy(alpha = glowAlpha),
                            Color.Transparent
                        )
                    )
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF141414),
                    border = BorderStroke(
                        1.dp,
                        if (StudioColors.IsDark) Color(0xFF262626) else Color(0xFFE5E5EA)
                    ),
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                            alpha = logoAlpha
                        }
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = "Gif2Sticker",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(26.dp))
                    )
                }

                Spacer(Modifier.height(22.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.graphicsLayer {
                        alpha = textAlpha
                        translationY = textOffsetY * density
                    }
                ) {
                    Text(
                        text = "Gif2Sticker",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.52).sp
                        ),
                        color = StudioColors.Ink
                    )
                    Text(
                        text = "GIFs to WhatsApp stickers",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                        color = StudioColors.InkSecondary
                    )
                }
            }

            // Minimal bottom trust pill
            Surface(
                shape = CircleShape,
                color = StudioColors.Surface,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp)
                    .graphicsLayer { alpha = textAlpha }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(StudioColors.Emerald)
                    )
                    Text(
                        text = "Local · Private · Ad-free",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = StudioColors.InkSecondary
                    )
                }
            }
        }
    }
}
