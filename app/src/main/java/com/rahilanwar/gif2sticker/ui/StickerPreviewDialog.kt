package com.rahilanwar.gif2sticker.ui

import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

    val withinBudget = sticker.size <= AnimatedStickerEngine.MAX_BYTES

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.9f),
            shape = RoundedCornerShape(22.dp),
            color = StudioColors.Surface,
            border = BorderStroke(1.dp, StudioColors.Border)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = sticker.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        Text(
                            text = if (sticker.animated) "Animated WebP sticker" else "Static WebP sticker",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.InkSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = StudioColors.InkSecondary)
                    }
                }

                // Live sticker stage with selectable transparency backdrop
                val stageModifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(16.dp))

                when (backdrop) {
                    PreviewBackdrop.CHECKER -> CheckerboardBox(modifier = stageModifier) {
                        LiveAnimatedPreview(
                            file = file,
                            contentScale = ImageView.ScaleType.FIT_CENTER,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )
                    }
                    PreviewBackdrop.DARK -> Box(
                        modifier = stageModifier.background(Color(0xFF0A0B0D)),
                        contentAlignment = Alignment.Center
                    ) {
                        LiveAnimatedPreview(
                            file = file,
                            contentScale = ImageView.ScaleType.FIT_CENTER,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )
                    }
                    PreviewBackdrop.LIGHT -> Box(
                        modifier = stageModifier.background(Color(0xFFF3F4F6)),
                        contentAlignment = Alignment.Center
                    ) {
                        LiveAnimatedPreview(
                            file = file,
                            contentScale = ImageView.ScaleType.FIT_CENTER,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        )
                    }
                }

                // Backdrop switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewBackdrop.entries.forEach { option ->
                        val selected = option == backdrop
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) StudioColors.SurfaceHover else StudioColors.Canvas)
                                .border(
                                    1.dp,
                                    if (selected) StudioColors.InkSecondary else StudioColors.BorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { backdrop = option }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) StudioColors.Ink else StudioColors.InkMuted
                            )
                        }
                    }
                }

                // Spec readout strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioColors.Canvas,
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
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

                // Action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioColors.Border),
                        modifier = Modifier.size(48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete sticker",
                            tint = StudioColors.Danger,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onSave,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioColors.Border),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(StudioIcons.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioColors.Ink)
                        Spacer(Modifier.width(6.dp))
                        Text("Save", color = StudioColors.Ink)
                    }
                    Button(
                        onClick = onShare,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.Primary,
                            contentColor = StudioColors.OnPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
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
            style = MaterialTheme.typography.labelSmall,
            color = StudioColors.InkMuted
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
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

