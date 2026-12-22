package com.rahilanwar.gif2sticker.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Subtle checkerboard backdrop for transparent GIFs and WebP stickers.
 */
@Composable
fun CheckerboardBox(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    cellSize: Dp = 8.dp,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val colorA = if (light) StudioColors.CheckerLightA else StudioColors.CheckerDarkA
    val colorB = if (light) StudioColors.CheckerLightB else StudioColors.CheckerDarkB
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
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) { MediaInspector.loadThumbnail(path) }
    }

    CheckerboardBox(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(10.dp))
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
            .clip(RoundedCornerShape(5.dp))
            .background(if (highlight) StudioColors.EmeraldMuted else StudioColors.SurfaceHover)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            ),
            color = if (highlight) StudioColors.Emerald else StudioColors.InkSecondary
        )
    }
}

enum class BannerKind { INFO, SUCCESS, ERROR }

data class StatusBannerState(
    val message: String,
    val kind: BannerKind = BannerKind.INFO,
    val progress: Float? = null,
    val busy: Boolean = false
)

@Composable
fun StatusBanner(
    state: StatusBannerState?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (state == null) return@AnimatedVisibility
        val bg = when (state.kind) {
            BannerKind.INFO -> StudioColors.SurfaceRaised
            BannerKind.SUCCESS -> StudioColors.EmeraldMuted
            BannerKind.ERROR -> StudioColors.DangerSurface
        }
        val border = when (state.kind) {
            BannerKind.INFO -> StudioColors.Border
            BannerKind.SUCCESS -> StudioColors.Emerald.copy(alpha = 0.35f)
            BannerKind.ERROR -> StudioColors.Danger.copy(alpha = 0.35f)
        }
        val fg = when (state.kind) {
            BannerKind.INFO -> StudioColors.Ink
            BannerKind.SUCCESS -> StudioColors.Emerald
            BannerKind.ERROR -> StudioColors.Danger
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bg,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = fg
                        )
                        Spacer(Modifier.width(10.dp))
                    } else if (state.kind == BannerKind.SUCCESS) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = fg,
                        maxLines = 4,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!state.busy) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = fg.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                if (state.progress != null && state.busy) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = StudioColors.Primary,
                        trackColor = StudioColors.Border
                    )
                }
            }
        }
    }
}

@Composable
fun PackStatusCard(
    title: String,
    subtitle: String,
    count: Int,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ready = count >= 3
    val capped = count.coerceAtMost(30)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (ready) StudioColors.EmeraldMuted.copy(alpha = 0.55f) else StudioColors.Surface,
        border = BorderStroke(
            1.dp,
            if (ready) StudioColors.Emerald.copy(alpha = 0.45f) else StudioColors.Border
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = ready, onClick = onAddClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioColors.Ink
                )
                Text(
                    text = if (ready) "$capped/30" else "$count/3",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (ready) StudioColors.Emerald else StudioColors.InkMuted
                )
            }
            // Three-segment readiness bar before pack unlocks, continuous 3..30 after.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) { index ->
                    val filled = count > index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    ready -> StudioColors.Emerald
                                    filled -> StudioColors.InkSecondary
                                    else -> StudioColors.Border
                                }
                            )
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (ready) "Add to WhatsApp" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ready) StudioColors.Emerald else StudioColors.InkMuted
                )
                if (ready) {
                    Icon(
                        imageVector = StudioIcons.ArrowUpRight,
                        contentDescription = null,
                        tint = StudioColors.Emerald,
                        modifier = Modifier.size(14.dp)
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
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(StudioColors.SurfaceRaised)
                .border(1.dp, StudioColors.Border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StudioColors.InkSecondary,
                modifier = Modifier.size(22.dp)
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
