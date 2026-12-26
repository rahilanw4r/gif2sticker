package com.rahilanwar.gif2sticker.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.ConversionOptions
import com.rahilanwar.gif2sticker.R
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.data.MediaItem
import com.rahilanwar.gif2sticker.data.StickerItem
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class StickerFilter(val label: String) {
    ALL("All"),
    ANIMATED("Animated"),
    STATIC("Static")
}

@Composable
fun Gif2StickerApp(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    loadMedia: () -> List<MediaItem>,
    loadStickers: () -> List<StickerItem>,
    importMedia: suspend (List<Uri>) -> List<MediaItem>,
    downloadFromUrl: suspend (String, (String) -> Unit) -> List<MediaItem>,
    convert: suspend (MediaItem, ConversionOptions, (Float, String) -> Unit) -> StickerItem,
    deleteMedia: (MediaItem) -> Unit,
    deleteSticker: (StickerItem) -> Unit,
    shareSticker: (StickerItem) -> Unit,
    exportFile: (path: String, displayName: String, mimeType: String) -> Unit,
    addToWhatsApp: (Boolean) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(StickerFilter.ALL) }
    val media = remember { mutableStateListOf<MediaItem>() }
    val stickers = remember { mutableStateListOf<StickerItem>() }
    var urlInput by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<StatusBannerState?>(null) }
    var busy by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // Auto-dismiss non-busy floating toasts cleanly.
    LaunchedEffect(banner) {
        val current = banner ?: return@LaunchedEffect
        if (!current.busy) {
            delay(if (current.kind == BannerKind.ERROR) 4200L else 2800L)
            if (banner == current) {
                banner = null
            }
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        activeJob = null
        busy = false
        banner = StatusBannerState("Cancelled.", BannerKind.INFO)
    }

    LaunchedEffect(Unit) {
        val loadedMedia = withContext(Dispatchers.IO) { loadMedia() }
        val loadedStickers = withContext(Dispatchers.IO) { loadStickers() }
        media.clear()
        media.addAll(loadedMedia)
        stickers.clear()
        stickers.addAll(loadedStickers)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        activeJob?.cancel()
        activeJob = scope.launch {
            busy = true
            banner = StatusBannerState("Importing ${uris.size} file(s)…", BannerKind.INFO, busy = true)
            try {
                val imported = importMedia(uris)
                media.clear()
                media.addAll(withContext(Dispatchers.IO) { loadMedia() })
                banner = StatusBannerState("Added ${imported.size} item(s) to queue", BannerKind.SUCCESS)
            } catch (_: kotlinx.coroutines.CancellationException) {
                banner = StatusBannerState("Import cancelled.", BannerKind.INFO)
            } catch (error: Exception) {
                banner = StatusBannerState(error.message ?: "Import failed.", BannerKind.ERROR)
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    fun triggerDownload() {
        val target = urlInput.trim()
        if (target.isEmpty() || busy) return
        activeJob?.cancel()
        activeJob = scope.launch {
            busy = true
            banner = StatusBannerState("Resolving link…", BannerKind.INFO, busy = true)
            try {
                val downloaded = downloadFromUrl(target) { status ->
                    banner = StatusBannerState(status, BannerKind.INFO, busy = true)
                }
                media.clear()
                media.addAll(withContext(Dispatchers.IO) { loadMedia() })
                urlInput = ""
                val kind = if (downloaded.any { it.isGif }) "GIF" else "media"
                banner = StatusBannerState("Fetched ${downloaded.size} $kind item(s)", BannerKind.SUCCESS)
            } catch (_: kotlinx.coroutines.CancellationException) {
                banner = StatusBannerState("Download cancelled.", BannerKind.INFO)
            } catch (error: Exception) {
                banner = StatusBannerState(error.message ?: "Download failed.", BannerKind.ERROR)
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    fun runConversion(item: MediaItem, options: ConversionOptions = ConversionOptions()) {
        if (busy) return
        activeJob?.cancel()
        activeJob = scope.launch {
            busy = true
            banner = StatusBannerState("Preparing ${item.name}…", BannerKind.INFO, progress = 0.08f, busy = true)
            try {
                val sticker = convert(item, options) { progress, label ->
                    banner = StatusBannerState(label, BannerKind.INFO, progress = progress, busy = true)
                }
                stickers.clear()
                stickers.addAll(withContext(Dispatchers.IO) { loadStickers() })
                banner = StatusBannerState(
                    "Created ${if (sticker.animated) "animated" else "static"} sticker (${MediaInspector.formatBytes(sticker.size)})",
                    BannerKind.SUCCESS
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                banner = StatusBannerState("Conversion cancelled.", BannerKind.INFO)
            } catch (error: Exception) {
                banner = StatusBannerState(error.message ?: "Conversion failed.", BannerKind.ERROR)
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    fun convertAll() {
        if (busy || media.isEmpty()) return
        val queue = media.toList()
        activeJob?.cancel()
        activeJob = scope.launch {
            busy = true
            var completed = 0
            var failed = 0
            var lastError: String? = null
            try {
                queue.forEachIndexed { idx, item ->
                    banner = StatusBannerState(
                        "Converting ${idx + 1}/${queue.size} · ${item.name}",
                        BannerKind.INFO,
                        progress = (idx.toFloat() / queue.size).coerceIn(0.05f, 0.95f),
                        busy = true
                    )
                    try {
                        convert(item, ConversionOptions()) { _, _ -> }
                        completed++
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        failed++
                        lastError = error.message
                    }
                }
                stickers.clear()
                stickers.addAll(withContext(Dispatchers.IO) { loadStickers() })
                banner = if (failed == 0) {
                    StatusBannerState("Created $completed sticker(s) in Library", BannerKind.SUCCESS)
                } else {
                    StatusBannerState(
                        "Created $completed, failed $failed${lastError?.let { " · $it" }.orEmpty()}",
                        if (completed > 0) BannerKind.INFO else BannerKind.ERROR
                    )
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                stickers.clear()
                stickers.addAll(withContext(Dispatchers.IO) { loadStickers() })
                banner = StatusBannerState(
                    if (completed > 0) "Stopped after creating $completed sticker(s)." else "Cancelled.",
                    BannerKind.INFO
                )
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    fun openUrl(url: String, errorToast: String = "No app could open this link.") {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, errorToast, Toast.LENGTH_SHORT).show()
        }
    }

    val animatedCount = stickers.count { it.animated }
    val staticCount = stickers.count { !it.animated }
    val liveStatus = when {
        busy -> "Working…"
        animatedCount >= 3 -> "$animatedCount animated · ready"
        stickers.isNotEmpty() -> "${stickers.size} saved · ${(3 - maxOf(animatedCount, staticCount)).coerceAtLeast(0)} left"
        media.isNotEmpty() -> "${media.size} queued"
        else -> "Local · private"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Canvas)
    ) {
        Crossfade(
            targetState = tab,
            animationSpec = tween(durationMillis = 200),
            modifier = Modifier.fillMaxSize(),
            label = "tabTransition"
        ) { currentTab ->
            when (currentTab) {
                0 -> StudioScreen(
                    statusText = liveStatus,
                    statusHighlighted = animatedCount >= 3 && !busy,
                    darkTheme = darkTheme,
                    onStatusClick = { tab = 1 },
                    onToggleTheme = onToggleTheme,
                    onSettingsClick = { tab = 2 },
                    urlInput = urlInput,
                    onUrlChange = { urlInput = it },
                    onPaste = {
                        val pasted = clipboard.getText()?.text.orEmpty().trim()
                        if (pasted.isNotBlank()) {
                            urlInput = pasted
                        } else {
                            banner = StatusBannerState("Clipboard is empty", BannerKind.INFO)
                        }
                    },
                    onClear = { urlInput = "" },
                    onDownload = ::triggerDownload,
                    onImport = { picker.launch(arrayOf("image/*", "video/*")) },
                    onConvertAll = ::convertAll,
                    media = media,
                    busy = busy,
                    onSaveMedia = { item ->
                        val ext = MediaInspector.extensionForMime(item.mimeType)
                        val safeBase = item.name.substringBeforeLast('.')
                            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                            .take(40)
                            .ifBlank { "media" }
                        exportFile(item.path, "$safeBase.$ext", item.mimeType)
                    },
                    onQuickConvert = { runConversion(it) },
                    onDeleteMedia = { item ->
                        deleteMedia(item)
                        media.remove(item)
                    },
                    onBuyMeACoffee = { openUrl(AppLinks.BUY_ME_A_COFFEE) }
                )
                1 -> LibraryScreen(
                    stickers = stickers,
                    filter = filter,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onFilterChange = { filter = it },
                    onAddToWhatsApp = addToWhatsApp,
                    onPreviewSticker = { previewSticker = it },
                    onGoToStudio = { tab = 0 },
                    onOpenChannel = { openUrl(AppLinks.WHATSAPP_CHANNEL, "Could not open WhatsApp channel.") }
                )
                else -> SettingsScreen(
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    stickerCount = stickers.size,
                    queueCount = media.size
                )
            }
        }

        // Floating auto-dismissing toast anchored cleanly above the dock
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp),
            contentAlignment = Alignment.Center
        ) {
            FloatingStatusToast(
                state = banner,
                onDismiss = { banner = null },
                onCancel = ::cancelActiveTask
            )
        }

        // Floating frosted pill navigation dock
        StudioBottomBar(
            selectedTab = tab,
            stickerCount = stickers.size,
            onSelectTab = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    previewSticker?.let { item ->
        StickerPreviewDialog(
            sticker = item,
            onShare = { shareSticker(item) },
            onSave = {
                val safeBase = item.name.substringBeforeLast('.').replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(40)
                    .ifBlank { "sticker" }
                exportFile(item.path, "$safeBase.webp", "image/webp")
            },
            onDelete = {
                deleteSticker(item)
                stickers.remove(item)
                previewSticker = null
            },
            onDismiss = { previewSticker = null }
        )
    }
}

@Composable
private fun CircularIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.Border),
        modifier = modifier
            .size(44.dp)
            .tactileClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = StudioColors.Ink,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun StudioBottomBar(
    selectedTab: Int,
    stickerCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = StudioColors.DockSurface,
            border = BorderStroke(1.dp, StudioColors.DockBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BottomTabItem(
                    label = "Studio",
                    icon = StudioIcons.Sticker,
                    selected = selectedTab == 0,
                    badge = null,
                    onClick = { onSelectTab(0) },
                    modifier = Modifier.weight(1f)
                )
                BottomTabItem(
                    label = "Library",
                    icon = StudioIcons.Grid,
                    selected = selectedTab == 1,
                    badge = stickerCount.takeIf { it > 0 }?.toString(),
                    onClick = { onSelectTab(1) },
                    modifier = Modifier.weight(1f)
                )
                BottomTabItem(
                    label = "Settings",
                    icon = StudioIcons.Settings,
                    selected = selectedTab == 2,
                    badge = null,
                    onClick = { onSelectTab(2) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    badge: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) StudioColors.DockActivePill else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "tabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) StudioColors.Ink else StudioColors.InkMuted,
        animationSpec = tween(durationMillis = 200),
        label = "tabFg"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (selected) StudioColors.EmeraldMuted else StudioColors.SurfaceRaised,
        animationSpec = tween(durationMillis = 200),
        label = "tabBadgeBg"
    )
    val badgeFg by animateColorAsState(
        targetValue = if (selected) StudioColors.Emerald else StudioColors.InkSecondary,
        animationSpec = tween(durationMillis = 200),
        label = "tabBadgeFg"
    )

    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(44.dp)
            .pressScale(interactionSource, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = fg,
            maxLines = 1
        )
        if (badge != null) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = badgeFg
                )
            }
        }
    }
}

@Composable
private fun StudioScreen(
    statusText: String,
    statusHighlighted: Boolean,
    darkTheme: Boolean,
    onStatusClick: () -> Unit,
    onToggleTheme: () -> Unit,
    onSettingsClick: () -> Unit,
    urlInput: String,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onDownload: () -> Unit,
    onImport: () -> Unit,
    onConvertAll: () -> Unit,
    media: List<MediaItem>,
    busy: Boolean,
    onSaveMedia: (MediaItem) -> Unit,
    onQuickConvert: (MediaItem) -> Unit,
    onDeleteMedia: (MediaItem) -> Unit,
    onBuyMeACoffee: () -> Unit
) {
    var guideExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Compact header + sleek live status pill + circular icon actions
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .tactileClickable(onClick = onStatusClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = "Gif2Sticker logo",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Gif2Sticker",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = StudioColors.Ink,
                                maxLines = 1
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (statusHighlighted) StudioColors.EmeraldMuted else StudioColors.SurfaceRaised
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (statusHighlighted) StudioColors.Emerald else StudioColors.InkMuted
                                            )
                                    )
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (statusHighlighted) StudioColors.Emerald else StudioColors.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularIconButton(
                            icon = if (darkTheme) StudioIcons.Sun else StudioIcons.Moon,
                            contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                            onClick = onToggleTheme
                        )
                        CircularIconButton(
                            icon = StudioIcons.Settings,
                            contentDescription = "Settings",
                            onClick = onSettingsClick
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Create stickers",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StudioColors.Ink
                    )
                    Text(
                        text = "Import from device or paste an X / GIF link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioColors.InkSecondary
                    )
                }
            }
        }

        // Unified Hero Input Card (28.dp radius, 20.dp inner padding)
        item(key = "input_card") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = StudioColors.Surface,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "Paste X or GIF link",
                                color = StudioColors.InkMuted,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                StudioIcons.Link,
                                contentDescription = null,
                                tint = StudioColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onClear),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear link",
                                        tint = StudioColors.InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(StudioColors.SurfaceHover)
                                        .clickable(onClick = onPaste),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        StudioIcons.Paste,
                                        contentDescription = "Paste link",
                                        tint = StudioColors.Ink,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.InkMuted,
                            unfocusedBorderColor = StudioColors.BorderSubtle,
                            focusedContainerColor = StudioColors.SurfaceRaised,
                            unfocusedContainerColor = StudioColors.SurfaceRaised,
                            cursorColor = StudioColors.Primary,
                            focusedTextColor = StudioColors.Ink,
                            unfocusedTextColor = StudioColors.Ink
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { onDownload() })
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Primary inverted pill CTA: + Import
                        Surface(
                            shape = CircleShape,
                            color = if (busy) StudioColors.SurfaceRaised else StudioColors.Primary,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tactileClickable(enabled = !busy, onClick = onImport)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (busy) StudioColors.InkMuted else StudioColors.OnPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Import",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (busy) StudioColors.InkMuted else StudioColors.OnPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        // Secondary tonal pill CTA: Fetch media
                        val fetchEnabled = !busy && urlInput.isNotBlank()
                        Surface(
                            shape = CircleShape,
                            color = StudioColors.SurfaceRaised,
                            border = BorderStroke(
                                1.dp,
                                if (fetchEnabled) StudioColors.Border else Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tactileClickable(enabled = fetchEnabled, onClick = onDownload)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    StudioIcons.Download,
                                    contentDescription = null,
                                    tint = if (fetchEnabled) StudioColors.Ink else StudioColors.InkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (busy) "Working…" else "Fetch media",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (fetchEnabled) StudioColors.Ink else StudioColors.InkMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Queue section or sleek compact guide + empty state
        if (media.isNotEmpty() || busy) {
            item(key = "queue_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioColors.Ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(StudioColors.SurfaceRaised)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${media.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = StudioColors.InkSecondary
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (media.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = StudioColors.EmeraldMuted,
                            modifier = Modifier.tactileClickable(enabled = !busy, onClick = onConvertAll)
                        ) {
                            Text(
                                text = "Convert all",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = StudioColors.Emerald,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (busy && media.isEmpty()) {
                item(key = "skeleton_1") { QueueSkeletonCard() }
                item(key = "skeleton_2") { QueueSkeletonCard() }
            }

            items(media, key = { it.path }) { item ->
                MediaQueueCard(
                    item = item,
                    busy = busy,
                    onSave = { onSaveMedia(item) },
                    onConvert = { onQuickConvert(item) },
                    onDelete = { onDeleteMedia(item) }
                )
            }
        } else {
            // Compact 3-step horizontal guide strip (collapsible details)
            item(key = "quick_guide") {
                CompactGuideStrip(
                    expanded = guideExpanded,
                    onToggle = { guideExpanded = !guideExpanded }
                )
            }

            item(key = "queue_empty") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = StudioColors.Surface,
                    border = BorderStroke(1.dp, StudioColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EmptyStateView(
                        icon = StudioIcons.Sticker,
                        title = "Your queue is clear",
                        description = "Import a GIF, video, or photo to convert it into a crisp WhatsApp sticker.",
                        action = {
                            Surface(
                                shape = CircleShape,
                                color = StudioColors.Primary,
                                modifier = Modifier
                                    .height(44.dp)
                                    .tactileClickable(onClick = onImport)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = null,
                                        tint = StudioColors.OnPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Import media",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioColors.OnPrimary
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }

        // Subtle footer coffee pill
        item(key = "coffee_footer") {
            SupportCoffeeLink(onClick = onBuyMeACoffee)
        }
    }
}

@Composable
private fun CompactGuideStrip(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .tactileClickable(pressedScale = 0.99f, onClick = onToggle)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepChip(number = "1", label = "Import", modifier = Modifier.weight(1f))
                Text("·", color = StudioColors.InkMuted, modifier = Modifier.padding(horizontal = 4.dp))
                StepChip(number = "2", label = "Make 3+", modifier = Modifier.weight(1f))
                Text("·", color = StudioColors.InkMuted, modifier = Modifier.padding(horizontal = 4.dp))
                StepChip(number = "3", label = "Add pack", modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) StudioIcons.ChevronDown else StudioIcons.ChevronRight,
                    contentDescription = "Toggle details",
                    tint = StudioColors.InkMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Drop an X post link, direct .gif URL, or import files from your device. Tap Make to turn any queued item into a 512×512 WhatsApp sticker, then open Library to add your pack (3–30 stickers).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.InkSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StepChip(
    number: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(StudioColors.EmeraldMuted),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = StudioColors.Emerald
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = StudioColors.Ink,
            maxLines = 1
        )
    }
}

@Composable
private fun MediaQueueCard(
    item: MediaItem,
    busy: Boolean,
    onSave: () -> Unit,
    onConvert: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaThumbnail(
                path = item.path,
                isVideo = item.isVideo,
                contentDescription = item.name,
                cornerRadius = 14.dp,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.formatLabel} · ${MediaInspector.formatBytes(item.size)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (item.isGif) StudioColors.Emerald else StudioColors.InkMuted,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (busy) StudioColors.SurfaceRaised else StudioColors.Primary,
                    modifier = Modifier
                        .height(36.dp)
                        .tactileClickable(enabled = !busy, onClick = onConvert)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "Make",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (busy) StudioColors.InkMuted else StudioColors.OnPrimary,
                            maxLines = 1
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .tactileClickable(enabled = !busy, onClick = onSave),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.Download,
                        contentDescription = "Save ${item.formatLabel}",
                        tint = StudioColors.InkSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .tactileClickable(enabled = !busy, onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = StudioColors.InkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    stickers: List<StickerItem>,
    filter: StickerFilter,
    onFilterChange: (StickerFilter) -> Unit,
    onAddToWhatsApp: (Boolean) -> Unit,
    onPreviewSticker: (StickerItem) -> Unit,
    onGoToStudio: () -> Unit,
    onOpenChannel: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val animatedCount = stickers.count { it.animated }
    val staticCount = stickers.count { !it.animated }
    val filtered = remember(stickers.size, stickers.map { it.path }, filter) {
        when (filter) {
            StickerFilter.ALL -> stickers
            StickerFilter.ANIMATED -> stickers.filter { it.animated }
            StickerFilter.STATIC -> stickers.filter { !it.animated }
        }
    }

    val packIsAnimated = filter != StickerFilter.STATIC
    val activePackCount = if (packIsAnimated) animatedCount else staticCount
    val activePackReady = activePackCount >= 3
    val activePackCapped = activePackCount.coerceAtMost(30)
    val packLabel = if (packIsAnimated) "Animated pack" else "Photo pack"
    val progressTarget = if (activePackReady) {
        (activePackCapped.toFloat() / 30f).coerceIn(0.1f, 1f)
    } else {
        (activePackCount.toFloat() / 3f).coerceIn(0f, 1f)
    }
    val progressAnimated by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "packProgress"
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 116.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Header
        item(key = "lib_header", span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StudioColors.Ink
                    )
                    Text(
                        text = "${if (stickers.size == 1) "1 sticker" else "${stickers.size} stickers"} · up to 30 per pack",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = StudioColors.InkMuted
                    )
                }
                CircularIconButton(
                    icon = if (darkTheme) StudioIcons.Sun else StudioIcons.Moon,
                    contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                    onClick = onToggleTheme
                )
            }
        }

        // Pack Readiness Card (no harsh green outer border)
        item(key = "pack_card", span = { GridItemSpan(2) }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = StudioColors.Surface,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = packLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioColors.Ink
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (activePackReady) StudioColors.EmeraldMuted else StudioColors.SurfaceRaised
                        ) {
                            Text(
                                text = if (activePackReady) {
                                    "$activePackCapped / 30 · Ready"
                                } else {
                                    "$activePackCount / 3 · ${3 - activePackCount} left"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (activePackReady) StudioColors.Emerald else StudioColors.InkMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Slim 6.dp full-pill emerald progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(StudioColors.SurfaceRaised)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressAnimated)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activePackReady) StudioColors.Emerald else StudioColors.Primary
                                )
                        )
                    }

                    // Single-line full-pill emerald button
                    Surface(
                        shape = CircleShape,
                        color = if (activePackReady) StudioColors.Emerald else StudioColors.SurfaceRaised,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .tactileClickable(enabled = activePackReady) { onAddToWhatsApp(packIsAnimated) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = if (activePackReady) StudioColors.OnEmerald else StudioColors.InkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (activePackReady) {
                                    "Add to WhatsApp ($activePackCapped)"
                                } else {
                                    "Add to WhatsApp"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = if (activePackReady) StudioColors.OnEmerald else StudioColors.InkMuted,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Full-pill filter chips
        item(key = "filter_row", span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StickerFilter.entries.forEach { option ->
                    val selected = option == filter
                    val count = when (option) {
                        StickerFilter.ALL -> stickers.size
                        StickerFilter.ANIMATED -> animatedCount
                        StickerFilter.STATIC -> staticCount
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (selected) StudioColors.Primary else StudioColors.SurfaceRaised,
                        modifier = Modifier
                            .height(40.dp)
                            .tactileClickable { onFilterChange(option) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "${option.label} $count",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (selected) StudioColors.OnPrimary else StudioColors.InkSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "lib_empty", span = { GridItemSpan(2) }) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = StudioColors.Surface,
                    border = BorderStroke(1.dp, StudioColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EmptyStateView(
                        icon = StudioIcons.Sticker,
                        title = if (stickers.isEmpty()) "No stickers yet" else "No ${filter.label.lowercase()} stickers",
                        description = if (stickers.isEmpty()) {
                            "Convert a GIF, video, or photo in Studio to start building your WhatsApp pack."
                        } else {
                            "Switch filters or convert more media in Studio."
                        },
                        action = {
                            Surface(
                                shape = CircleShape,
                                color = StudioColors.Primary,
                                modifier = Modifier
                                    .height(44.dp)
                                    .tactileClickable(onClick = onGoToStudio)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 22.dp)
                                ) {
                                    Text(
                                        text = "Open Studio",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioColors.OnPrimary
                                    )
                                }
                            }
                        }
                    )
                }
            }
        } else {
            items(filtered, key = { it.path }) { item ->
                StickerGridTile(
                    sticker = item,
                    onClick = { onPreviewSticker(item) }
                )
            }
        }

        // Restrained community link row
        item(key = "community_row", span = { GridItemSpan(2) }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioColors.Surface,
                border = BorderStroke(1.dp, StudioColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .tactileClickable(onClick = onOpenChannel)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(StudioColors.EmeraldMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = null,
                            tint = StudioColors.Emerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Sticker community on WhatsApp",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                        color = StudioColors.Ink,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        StudioIcons.ArrowUpRight,
                        contentDescription = null,
                        tint = StudioColors.InkMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StickerGridTile(
    sticker: StickerItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .tactileClickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                MediaThumbnail(
                    path = sticker.path,
                    isVideo = false,
                    contentDescription = sticker.name,
                    cornerRadius = 14.dp,
                    showBorder = false,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                FrostedGlassBadge(
                    label = if (sticker.animated) "ANIM" else "STATIC",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = sticker.name.substringBeforeLast('.').ifBlank { "sticker" },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = StudioColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = MediaInspector.formatBytes(sticker.size),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = StudioColors.InkSecondary
                )
            }
        }
    }
}
