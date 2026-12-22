package com.rahilanwar.gif2sticker.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rahilanwar.gif2sticker.AnimatedStickerEngine
import com.rahilanwar.gif2sticker.ConversionOptions
import com.rahilanwar.gif2sticker.FramingMode
import com.rahilanwar.gif2sticker.QualityPreset
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.data.MediaItem
import com.rahilanwar.gif2sticker.data.MediaMetadata
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Advanced studio sheet for customizing framing (Fit vs Crop), trimming clips
 * to <= 10s, choosing compression quality, and saving the original media.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerEditorSheet(
    item: MediaItem,
    busy: Boolean,
    onConvert: (ConversionOptions) -> Unit,
    onSaveOriginal: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val metadata by produceState(initialValue = MediaMetadata(), key1 = item.path) {
        value = withContext(Dispatchers.IO) {
            MediaInspector.readMediaMetadata(File(item.path), item.mimeType)
        }
    }

    var framing by remember(item.path) {
        mutableStateOf(if (item.isVideo && !item.isGif) FramingMode.CROP else FramingMode.FIT)
    }
    var quality by remember(item.path) { mutableStateOf(QualityPreset.BALANCED) }

    val totalDurationMs = metadata.durationMs.coerceAtLeast(0L)
    val canTrim = item.isAnimatedSource && totalDurationMs > 600L
    var trimRange by remember(item.path, totalDurationMs) {
        val defaultEnd = minOf(totalDurationMs, AnimatedStickerEngine.MAX_DURATION_MS.toLong()).toFloat()
        mutableStateOf(0f..defaultEnd.coerceAtLeast(1f))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioColors.Surface,
        contentColor = StudioColors.Ink,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(StudioColors.Border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                    val specParts = buildList {
                        add(item.formatLabel)
                        add(MediaInspector.formatBytes(item.size))
                        if (metadata.width > 0 && metadata.height > 0) add("${metadata.width}×${metadata.height}")
                        if (totalDurationMs > 0L) add(MediaInspector.formatDuration(totalDurationMs))
                    }
                    Text(
                        text = specParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = StudioColors.InkSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = StudioColors.InkSecondary)
                }
            }

            // Live 1:1 canvas preview
            CheckerboardBox(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(208.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(16.dp))
            ) {
                val file = remember(item.path) { File(item.path) }
                if (item.isGif && !item.mimeType.startsWith("video/", true) && Build.VERSION.SDK_INT >= 28) {
                    LiveAnimatedPreview(
                        file = file,
                        contentScale = if (framing == FramingMode.CROP) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val previewBitmap by produceState<android.graphics.Bitmap?>(null, item.path) {
                        value = withContext(Dispatchers.IO) { MediaInspector.loadThumbnail(item.path) }
                    }
                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = if (framing == FramingMode.CROP) ContentScale.Crop else ContentScale.Fit
                        )
                    } else {
                        Icon(
                            if (item.isAnimatedSource) StudioIcons.Film else StudioIcons.Image,
                            contentDescription = null,
                            tint = StudioColors.InkMuted,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                FormatBadge(
                    label = "512×512",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }

            // Framing segmented control
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Framing", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FramingOption(
                        label = "Fit",
                        description = "Keep full frame",
                        icon = StudioIcons.Fit,
                        selected = framing == FramingMode.FIT,
                        onClick = { framing = FramingMode.FIT },
                        modifier = Modifier.weight(1f)
                    )
                    FramingOption(
                        label = "Crop",
                        description = "Fill square",
                        icon = StudioIcons.Crop,
                        selected = framing == FramingMode.CROP,
                        onClick = { framing = FramingMode.CROP },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Trim range slider (only for animated clips > 0.6s)
            if (canTrim) {
                val startMs = trimRange.start.toLong()
                val endMs = trimRange.endInclusive.toLong()
                val selectedSpan = (endMs - startMs).coerceAtLeast(0L)
                val exceedsCap = selectedSpan > AnimatedStickerEngine.MAX_DURATION_MS
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Clip range", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                        Text(
                            text = "${MediaInspector.formatDuration(startMs)} – ${MediaInspector.formatDuration(endMs)} (${MediaInspector.formatDuration(selectedSpan)})",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (exceedsCap) StudioColors.Amber else StudioColors.InkSecondary
                        )
                    }
                    RangeSlider(
                        value = trimRange,
                        onValueChange = { next ->
                            val minSpan = AnimatedStickerEngine.MIN_DURATION_MS.toFloat()
                            val safeEnd = next.endInclusive.coerceAtLeast(next.start + minSpan).coerceAtMost(totalDurationMs.toFloat())
                            val safeStart = next.start.coerceAtMost(safeEnd - minSpan).coerceAtLeast(0f)
                            trimRange = safeStart..safeEnd
                        },
                        valueRange = 0f..totalDurationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioColors.Primary,
                            activeTrackColor = StudioColors.Primary,
                            inactiveTrackColor = StudioColors.Border
                        )
                    )
                    if (exceedsCap) {
                        Text(
                            text = "WhatsApp caps animated stickers at 10.0s — the first 10s of this range will be used.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.Amber
                        )
                    }
                }
            }

            // Quality preset selector (animated only)
            if (item.isAnimatedSource) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Compression profile", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        QualityPreset.entries.forEach { preset ->
                            val selected = preset == quality
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) StudioColors.SurfaceHover else StudioColors.Canvas,
                                border = BorderStroke(1.dp, if (selected) StudioColors.Ink else StudioColors.Border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { quality = preset }
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) StudioColors.Ink else StudioColors.InkSecondary,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Actions
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onSaveOriginal,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioColors.Border),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(StudioIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioColors.Ink)
                    Spacer(Modifier.width(6.dp))
                    Text("Save ${item.formatLabel}", color = StudioColors.Ink)
                }
                Button(
                    onClick = {
                        onConvert(
                            ConversionOptions(
                                framing = framing,
                                videoDefaultCrop = false,
                                quality = quality,
                                trimStartMs = if (canTrim) trimRange.start.toLong() else 0L,
                                trimEndMs = if (canTrim) trimRange.endInclusive.toLong() else AnimatedStickerEngine.MAX_DURATION_MS.toLong()
                            )
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.Primary,
                        contentColor = StudioColors.OnPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(if (busy) "Encoding…" else "Create sticker")
                }
            }
        }
    }
}

@Composable
private fun FramingOption(
    label: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) StudioColors.SurfaceHover else StudioColors.Canvas,
        border = BorderStroke(1.dp, if (selected) StudioColors.Ink else StudioColors.Border),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) StudioColors.Ink else StudioColors.InkMuted,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) StudioColors.Ink else StudioColors.InkSecondary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = StudioColors.InkMuted)
            }
        }
    }
}

@Composable
fun LiveAnimatedPreview(
    file: File,
    contentScale: ImageView.ScaleType,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
    DisposableEffect(file.absolutePath) {
        val loaded = runCatching {
            if (Build.VERSION.SDK_INT >= 28) {
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                imageView.setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.apply {
                    repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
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
            (imageView.drawable as? AnimatedImageDrawable)?.stop()
            imageView.setImageDrawable(null)
        }
    }
    AndroidView(
        factory = { imageView },
        update = { it.scaleType = contentScale },
        modifier = modifier
    )
}
