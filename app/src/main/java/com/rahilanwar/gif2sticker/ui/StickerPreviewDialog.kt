package com.rahilanwar.gif2sticker.ui

import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.AnimatedStickerEngine
import com.rahilanwar.gif2sticker.WebpInfo
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.data.StickerItem
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class PreviewBackdrop(val label: String) {
    CHECKER("Checker"),
    DARK("Dark"),
    LIGHT("Light")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPreviewDialog(
    sticker: StickerItem,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val file = remember(sticker.path) { File(sticker.path) }
    var backdrop by remember { mutableStateOf(PreviewBackdrop.CHECKER) }
    val info by produceState(initialValue = WebpInfo(), key1 = sticker.path) {
        value = withContext(Dispatchers.IO) { AnimatedStickerEngine.readWebpInfo(file) }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val withinBudget = sticker.size <= AnimatedStickerEngine.MAX_BYTES

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = StudioColors.Surface,
        contentColor = StudioColors.Ink,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(StudioColors.Border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = sticker.name.substringBeforeLast('.').ifBlank { sticker.name },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StudioColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (sticker.animated) "Animated WebP sticker" else "Static WebP sticker",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.InkSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = StudioColors.SurfaceRaised,
                    modifier = Modifier
                        .size(36.dp)
                        .tactileClickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = StudioColors.InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Live sticker stage with selectable transparency backdrop
            val stageModifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(22.dp))

            when (backdrop) {
                PreviewBackdrop.CHECKER -> CheckerboardBox(modifier = stageModifier) {
                    LiveAnimatedPreview(
                        file = file,
                        contentScale = ImageView.ScaleType.FIT_CENTER,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    )
                }
                PreviewBackdrop.DARK -> Box(
                    modifier = stageModifier.background(Color(0xFF000000)),
                    contentAlignment = Alignment.Center
                ) {
                    LiveAnimatedPreview(
                        file = file,
                        contentScale = ImageView.ScaleType.FIT_CENTER,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    )
                }
                PreviewBackdrop.LIGHT -> Box(
                    modifier = stageModifier.background(Color(0xFFF5F5F7)),
                    contentAlignment = Alignment.Center
                ) {
                    LiveAnimatedPreview(
                        file = file,
                        contentScale = ImageView.ScaleType.FIT_CENTER,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp)
                    )
                }
            }

            // Full-pill backdrop switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PreviewBackdrop.entries.forEach { option ->
                    val selected = option == backdrop
                    Surface(
                        shape = CircleShape,
                        color = if (selected) StudioColors.Primary else StudioColors.SurfaceRaised,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .tactileClickable { backdrop = option }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) StudioColors.OnPrimary else StudioColors.InkSecondary
                            )
                        }
                    }
                }
            }

            // Spec readout strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioColors.SurfaceRaised,
                border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SpecCell(
                        label = "Canvas",
                        value = if (info.width > 0) "${info.width}×${info.height}" else "512×512"
                    )
                    SpecCell(
                        label = "Size",
                        value = MediaInspector.formatBytes(sticker.size),
                        valueColor = if (withinBudget) StudioColors.Emerald else StudioColors.Danger
                    )
                    SpecCell(
                        label = "Frames",
                        value = if (sticker.animated) "${info.frameCount.coerceAtLeast(2)}" else "1"
                    )
                }
            }

            // Balanced full-pill action buttons (soft destructive red tint for delete)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = StudioColors.DangerSurface,
                    modifier = Modifier
                        .size(48.dp)
                        .tactileClickable(onClick = onDelete)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete sticker",
                            tint = StudioColors.Danger,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = StudioColors.SurfaceRaised,
                    border = BorderStroke(1.dp, StudioColors.Border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactileClickable(onClick = onSave)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            StudioIcons.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = StudioColors.Ink
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioColors.Ink
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = StudioColors.Emerald,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactileClickable(onClick = onShare)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = StudioColors.OnEmerald
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioColors.OnEmerald
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecCell(
    label: String,
    value: String,
    valueColor: Color = StudioColors.Ink
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = StudioColors.InkMuted
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor
        )
    }
}

@Composable
fun LiveAnimatedPreview(
    file: File,
    contentScale: ImageView.ScaleType,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val imageView = remember(file.absolutePath) {
        ImageView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            adjustViewBounds = false
            scaleType = contentScale
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    androidx.compose.runtime.DisposableEffect(file.absolutePath) {
        val loaded = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                val drawable = android.graphics.ImageDecoder.decodeDrawable(
                    android.graphics.ImageDecoder.createSource(file)
                )
                imageView.setImageDrawable(drawable)
                (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.apply {
                    repeatCount = android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE
                    start()
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!loaded) {
            val fallback = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            if (fallback != null) imageView.setImageBitmap(fallback)
        }
        onDispose {
            (imageView.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
            imageView.setImageDrawable(null)
        }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { imageView },
        update = { it.scaleType = contentScale },
        modifier = modifier
    )
}
