package com.rahilanwar.gif2sticker.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tactile press feedback (`scale = 0.97f`, `150ms ease-out`) for buttons, cards, and chips.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Clickable modifier with built-in subtle tactile press scale feedback.
 */
fun Modifier.tactileClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .pressScale(interactionSource, pressedScale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * Subtle theme-aware checkerboard backdrop for transparent GIFs and WebP stickers.
 */
@Composable
fun CheckerboardBox(
    modifier: Modifier = Modifier,
    light: Boolean? = null,
    cellSize: Dp = 8.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val colorA = when (light) {
        true -> StudioColors.CheckerLightA
        false -> StudioColors.CheckerDarkA
        null -> StudioColors.CheckerA
    }
    val colorB = when (light) {
        true -> StudioColors.CheckerLightB
        false -> StudioColors.CheckerDarkB
        null -> StudioColors.CheckerB
    }
    Box(modifier = modifier, contentAlignment = contentAlignment) {
        Canvas(Modifier.fillMaxSize()) {
            val step = cellSize.toPx()
            val cols = (size.width / step).toInt() + 1
            val rows = (size.height / step).toInt() + 1
            drawRect(colorA)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if ((r + c) % 2 == 1) {
                        drawRect(
                            color = colorB,
                            topLeft = Offset(c * step, r * step),
                            size = Size(step, step)
                        )
                    }
                }
            }
        }
        content()
    }
}

/**
 * Asynchronously loads and caches thumbnails on Dispatchers.IO for videos,
 * X GIFs (.mp4), animated GIFs, WebP stickers, and still images.
 */
@Composable
fun MediaThumbnail(
    path: String,
    isVideo: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    showBorder: Boolean = true,
    contentScale: ContentScale = ContentScale.Crop
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) { MediaInspector.loadThumbnail(path) }
    }

    CheckerboardBox(
        modifier = modifier
            .clip(shape)
            .then(if (showBorder) Modifier.border(1.dp, StudioColors.BorderSubtle, shape) else Modifier)
    ) {
        val loaded = bitmap
        if (loaded != null && !loaded.isRecycled) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else {
            Icon(
                imageVector = if (isVideo) StudioIcons.Film else StudioIcons.Image,
                contentDescription = null,
                tint = StudioColors.InkMuted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun FormatBadge(
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (highlight) StudioColors.EmeraldMuted else StudioColors.SurfaceRaised)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            ),
            color = if (highlight) StudioColors.Emerald else StudioColors.InkSecondary
        )
    }
}

/**
 * Frosted dark glass corner badge (`rgba(17, 17, 17, 0.65)`, `#FFFFFF` text)
 * so ANIM / STATIC labels remain crisp and legible on any sticker background.
 */
@Composable
fun FrostedGlassBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(StudioColors.FrostedBadge)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            ),
            color = StudioColors.OnFrostedBadge,
            maxLines = 1
        )
    }
}

/**
 * Minimal iOS-style pill toggle switch using semantic theme tokens.
 */
@Composable
fun StudioToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = if (checked) StudioColors.Emerald else StudioColors.SurfaceRaised
    val borderColor = if (checked) Color.Transparent else StudioColors.Border
    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "toggleThumb"
    )
    Box(
        modifier = modifier
            .width(50.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { translationX = thumbOffset * density }
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Subtle shimmer skeleton card shown while fetching URLs or converting GIFs.
 */
@Composable
fun QueueSkeletonCard(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            StudioColors.ShimmerBase,
            StudioColors.ShimmerHighlight,
            StudioColors.ShimmerBase
        ),
        start = Offset(translate, 0f),
        end = Offset(translate + 260f, 120f)
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBlock(
                brush = brush,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBlock(
                    brush = brush,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(14.dp)
                )
                ShimmerBlock(
                    brush = brush,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .height(11.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            ShimmerBlock(
                brush = brush,
                shape = CircleShape,
                modifier = Modifier
                    .width(64.dp)
                    .height(36.dp)
            )
        }
    }
}

@Composable
private fun ShimmerBlock(
    brush: Brush,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

enum class BannerKind { INFO, SUCCESS, ERROR }

data class StatusBannerState(
    val message: String,
    val kind: BannerKind = BannerKind.INFO,
    val progress: Float? = null,
    val busy: Boolean = false
)

/**
 * Floating auto-dismissing pill toast anchored above the bottom dock.
 * Always uses `#18181B` background with `#FFFFFF` text in both modes for
 * crisp confirmation messages. Shows a compact Cancel action & progress bar when busy.
 */
@Composable
fun FloatingStatusToast(
    state: StatusBannerState?,
    onDismiss: () -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state != null,
        enter = slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(180, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        if (state == null) return@AnimatedVisibility
        val accentTint = when (state.kind) {
            BannerKind.INFO -> Color.White
            BannerKind.SUCCESS -> Color(0xFF22C55E)
            BannerKind.ERROR -> Color(0xFFFF453A)
        }
        val shape = if (state.busy && state.progress != null) RoundedCornerShape(22.dp) else CircleShape

        Surface(
            shape = shape,
            color = StudioColors.ToastSurface,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = if (state.busy) 12.dp else 11.dp
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else if (state.kind == BannerKind.SUCCESS) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = accentTint,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else if (state.kind == BannerKind.ERROR) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentTint)
                        )
                    }

                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = StudioColors.OnToast,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (state.busy && onCancel != null) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onCancel)
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else if (!state.busy) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (state.progress != null && state.busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = Color(0xFF22C55E),
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(StudioColors.SurfaceRaised)
                .border(1.dp, StudioColors.Border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StudioColors.InkSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = StudioColors.Ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.InkMuted,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            action()
        }
    }
}
