package com.rahilanwar.gif2sticker.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rahilanwar.gif2sticker.ConversionOptions
import com.rahilanwar.gif2sticker.R
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.data.MediaItem
import com.rahilanwar.gif2sticker.data.StickerItem
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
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
                banner = StatusBannerState("Added ${imported.size} item(s) to Studio.", BannerKind.SUCCESS)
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
                banner = StatusBannerState("Downloaded ${downloaded.size} $kind item(s).", BannerKind.SUCCESS)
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
                    "Saved ${if (sticker.animated) "animated" else "static"} sticker (${MediaInspector.formatBytes(sticker.size)}).",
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
                    StatusBannerState("Created $completed sticker(s) in Library.", BannerKind.SUCCESS)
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
        animatedCount >= 3 -> "$animatedCount animated · pack ready"
        stickers.isNotEmpty() -> "${stickers.size} saved · ${(3 - maxOf(animatedCount, staticCount)).coerceAtLeast(0)} more for pack"
        media.isNotEmpty() -> "${media.size} queued"
        else -> "Local-first sticker studio"
    }

    Scaffold(
        containerColor = StudioColors.Canvas,
        contentColor = StudioColors.Ink,
        topBar = {
            if (tab == 0) {
                StudioTopBar(
                    statusText = liveStatus,
                    statusHighlighted = animatedCount >= 3 && !busy,
                    darkTheme = darkTheme,
                    onStatusClick = { tab = 1 },
                    onToggleTheme = onToggleTheme,
                    onSettingsClick = { tab = 2 }
                )
            }
        },
        bottomBar = {
            StudioBottomBar(
                selectedTab = tab,
                stickerCount = stickers.size,
                onSelectTab = { tab = it }
            )
        }
    ) { padding ->
        Crossfade(
            targetState = tab,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            label = "tabTransition"
        ) { currentTab ->
            when (currentTab) {
                0 -> StudioScreen(
                    urlInput = urlInput,
                    onUrlChange = { urlInput = it },
                    onPaste = {
                        val pasted = clipboard.getText()?.text.orEmpty().trim()
                        if (pasted.isNotBlank()) {
                            urlInput = pasted
                        } else {
                            Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClear = { urlInput = "" },
                    onDownload = ::triggerDownload,
                    onImport = { picker.launch(arrayOf("image/*", "video/*")) },
                    onConvertAll = ::convertAll,
                    media = media,
                    banner = banner,
                    onDismissBanner = { banner = null },
                    onCancelTask = ::cancelActiveTask,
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
private fun StudioTopBar(
    statusText: String,
    statusHighlighted: Boolean,
    darkTheme: Boolean,
    onStatusClick: () -> Unit,
    onToggleTheme: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onStatusClick)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = "Gif2Sticker logo",
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Gif2Sticker",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.Ink,
                    maxLines = 1
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = if (statusHighlighted) StudioColors.Emerald else StudioColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onToggleTheme,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = if (darkTheme) StudioIcons.Sun else StudioIcons.Moon,
                contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                tint = StudioColors.InkSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = StudioIcons.Settings,
                contentDescription = "Settings",
                tint = StudioColors.InkSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun StudioBottomBar(
    selectedTab: Int,
    stickerCount: Int,
    onSelectTab: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioColors.Canvas)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = StudioColors.Surface,
            border = BorderStroke(1.dp, StudioColors.Border),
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
    val bg = if (selected) StudioColors.EmeraldMuted else Color.Transparent
    val fg = if (selected) StudioColors.Emerald else StudioColors.InkMuted
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1
        )
        if (badge != null) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) StudioColors.Emerald.copy(alpha = 0.2f) else StudioColors.SurfaceRaised)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = if (selected) StudioColors.Emerald else StudioColors.InkSecondary
                )
            }
        }
    }
}


@Composable
private fun StudioScreen(
    urlInput: String,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onDownload: () -> Unit,
    onImport: () -> Unit,
    onConvertAll: () -> Unit,
    media: List<MediaItem>,
    banner: StatusBannerState?,
    onDismissBanner: () -> Unit,
    onCancelTask: () -> Unit,
    busy: Boolean,
    onSaveMedia: (MediaItem) -> Unit,
    onQuickConvert: (MediaItem) -> Unit,
    onDeleteMedia: (MediaItem) -> Unit,
    onBuyMeACoffee: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Create stickers",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioColors.Ink
                )
                Text(
                    text = "Paste an X post link, direct GIF URL, or import from device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioColors.InkSecondary
                )
            }
        }

        item(key = "input_card") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioColors.Surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "Paste X or GIF link",
                                color = StudioColors.InkMuted,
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
                                IconButton(onClick = onClear) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear link",
                                        tint = StudioColors.InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(onClick = onPaste) {
                                    Icon(
                                        StudioIcons.Paste,
                                        contentDescription = "Paste link",
                                        tint = StudioColors.InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.InkSecondary,
                            unfocusedBorderColor = StudioColors.Border,
                            focusedContainerColor = StudioColors.Canvas,
                            unfocusedContainerColor = StudioColors.Canvas,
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDownload,
                            enabled = !busy && urlInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioColors.Primary,
                                contentColor = StudioColors.OnPrimary,
                                disabledContainerColor = StudioColors.SurfaceRaised,
                                disabledContentColor = StudioColors.InkMuted
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(
                                StudioIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (busy) "Working…" else "Fetch media")
                        }
                        OutlinedButton(
                            onClick = onImport,
                            enabled = !busy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioColors.Border),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = StudioColors.Ink,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Import", color = StudioColors.Ink)
                        }
                    }
                }
            }
        }

        if (banner != null) {
            item(key = "status_banner") {
                StatusBanner(
                    state = banner,
                    onDismiss = onDismissBanner,
                    onCancel = onCancelTask
                )
            }
        }

        if (media.isNotEmpty()) {
            item(key = "queue_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioColors.Ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${media.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = StudioColors.InkMuted
                    )
                    Spacer(Modifier.weight(1f))
                    if (media.size > 1) {
                        TextButton(
                            onClick = onConvertAll,
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Convert all", color = StudioColors.Emerald)
                        }
                    }
                }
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
            item(key = "quick_start") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "How it works",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioColors.Ink,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        HowToUseContent()
                    }
                }
            }
        }

        // Last item on the home screen: minimal Buy me a coffee pill link.
        item(key = "coffee_footer") {
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                SupportCoffeeLink(onClick = onBuyMeACoffee)
            }
        }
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
        shape = RoundedCornerShape(16.dp),
        color = StudioColors.Surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaThumbnail(
                path = item.path,
                isVideo = item.isVideo,
                contentDescription = item.name,
                modifier = Modifier.size(58.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FormatBadge(label = item.formatLabel, highlight = item.isGif)
                    Text(
                        text = MediaInspector.formatBytes(item.size),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = StudioColors.InkMuted
                    )
                }
            }
            IconButton(
                onClick = onSave,
                enabled = !busy,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.Download,
                    contentDescription = "Save ${item.formatLabel}",
                    tint = StudioColors.InkSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (busy) StudioColors.SurfaceRaised else StudioColors.Primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(enabled = !busy, onClick = onConvert)
            ) {
                Text(
                    text = "Make",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (busy) StudioColors.InkMuted else StudioColors.OnPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                enabled = !busy,
                modifier = Modifier.size(32.dp)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = "${if (stickers.size == 1) "1 sticker" else "${stickers.size} stickers"} saved · up to 30 per pack",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioColors.InkMuted
                )
            }
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (darkTheme) StudioIcons.Sun else StudioIcons.Moon,
                    contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                    tint = StudioColors.InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Single smart WhatsApp pack readiness bar tied to the active filter
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioColors.Surface,
            border = BorderStroke(
                1.dp,
                if (activePackReady) StudioColors.Emerald.copy(alpha = 0.35f) else StudioColors.BorderSubtle
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = packLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioColors.Ink
                    )
                    Text(
                        text = if (activePackReady) {
                            "$activePackCapped / 30 · Ready"
                        } else {
                            "$activePackCount / 3 · ${3 - activePackCount} more needed"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (activePackReady) StudioColors.Emerald else StudioColors.InkMuted
                    )
                }

                // 1 · 2 · 3 pack unlock step indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (step in 1..3) {
                        val reached = activePackCount >= step
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            activePackReady -> StudioColors.Emerald
                                            reached -> StudioColors.Primary
                                            else -> StudioColors.SurfaceRaised
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = step.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = when {
                                        activePackReady -> StudioColors.OnEmerald
                                        reached -> StudioColors.OnPrimary
                                        else -> StudioColors.InkMuted
                                    }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when {
                                            activePackReady -> StudioColors.Emerald
                                            reached -> StudioColors.Primary
                                            else -> StudioColors.Border
                                        }
                                    )
                            )
                        }
                    }
                }

                Button(
                    onClick = { onAddToWhatsApp(packIsAnimated) },
                    enabled = activePackReady,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.Emerald,
                        contentColor = StudioColors.OnEmerald,
                        disabledContainerColor = StudioColors.SurfaceRaised,
                        disabledContentColor = StudioColors.InkMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (packIsAnimated) {
                            if (activePackReady) "Add animated pack to WhatsApp ($activePackCapped)"
                            else "Add animated pack to WhatsApp"
                        } else {
                            if (activePackReady) "Add photo pack to WhatsApp ($activePackCapped)"
                            else "Add photo pack to WhatsApp"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Filter row with live counts
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) StudioColors.Primary else StudioColors.Surface,
                    border = BorderStroke(1.dp, if (selected) StudioColors.Primary else StudioColors.BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onFilterChange(option) }
                ) {
                    Text(
                        text = "${option.label} $count",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (selected) StudioColors.OnPrimary else StudioColors.InkSecondary,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = StudioIcons.Sticker,
                title = if (stickers.isEmpty()) "Your library is empty" else "No ${filter.label.lowercase()} stickers",
                description = if (stickers.isEmpty()) {
                    "Convert a GIF, video, or photo in Studio to start building your WhatsApp pack."
                } else {
                    "Switch filters or convert more media in Studio."
                },
                action = if (stickers.isEmpty()) {
                    {
                        OutlinedButton(
                            onClick = onGoToStudio,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, StudioColors.Border)
                        ) {
                            Text("Open Studio", color = StudioColors.Ink)
                        }
                    }
                } else null,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.path }) { item ->
                    StickerGridTile(
                        sticker = item,
                        onClick = { onPreviewSticker(item) }
                    )
                }
            }
        }

        // Restrained community link row
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioColors.Surface,
            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenChannel)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = null,
                    tint = StudioColors.Emerald,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Sticker community on WhatsApp",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkSecondary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    StudioIcons.ArrowUpRight,
                    contentDescription = null,
                    tint = StudioColors.InkMuted,
                    modifier = Modifier.size(14.dp)
                )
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
        shape = RoundedCornerShape(16.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                MediaThumbnail(
                    path = sticker.path,
                    isVideo = false,
                    contentDescription = sticker.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                FormatBadge(
                    label = if (sticker.animated) "ANIM" else "STATIC",
                    highlight = sticker.animated,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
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
                    text = sticker.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = MediaInspector.formatBytes(sticker.size),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioColors.InkMuted
                )
            }
        }
    }
}
