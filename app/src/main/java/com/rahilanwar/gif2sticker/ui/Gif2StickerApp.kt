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
    var editingMedia by remember { mutableStateOf<MediaItem?>(null) }
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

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
        scope.launch {
            busy = true
            banner = StatusBannerState("Importing ${uris.size} file(s)…", BannerKind.INFO, busy = true)
            runCatching { importMedia(uris) }
                .onSuccess { imported ->
                    media.clear()
                    media.addAll(withContext(Dispatchers.IO) { loadMedia() })
                    banner = StatusBannerState(
                        "Added ${imported.size} item(s) to Studio.",
                        BannerKind.SUCCESS
                    )
                }
                .onFailure {
                    banner = StatusBannerState(it.message ?: "Import failed.", BannerKind.ERROR)
                }
            busy = false
        }
    }

    fun triggerDownload() {
        val target = urlInput.trim()
        if (target.isEmpty() || busy) return
        scope.launch {
            busy = true
            banner = StatusBannerState("Resolving link…", BannerKind.INFO, busy = true)
            runCatching {
                downloadFromUrl(target) { status ->
                    banner = StatusBannerState(status, BannerKind.INFO, busy = true)
                }
            }.onSuccess { downloaded ->
                media.clear()
                media.addAll(withContext(Dispatchers.IO) { loadMedia() })
                urlInput = ""
                val kind = if (downloaded.any { it.isGif }) "GIF" else "media"
                banner = StatusBannerState(
                    "Downloaded ${downloaded.size} $kind item(s).",
                    BannerKind.SUCCESS
                )
            }.onFailure {
                banner = StatusBannerState(it.message ?: "Download failed.", BannerKind.ERROR)
            }
            busy = false
        }
    }

    fun runConversion(item: MediaItem, options: ConversionOptions = ConversionOptions()) {
        if (busy) return
        scope.launch {
            busy = true
            banner = StatusBannerState("Preparing ${item.name}…", BannerKind.INFO, progress = 0.08f, busy = true)
            runCatching {
                convert(item, options) { progress, label ->
                    banner = StatusBannerState(label, BannerKind.INFO, progress = progress, busy = true)
                }
            }.onSuccess { sticker ->
                stickers.clear()
                stickers.addAll(withContext(Dispatchers.IO) { loadStickers() })
                editingMedia = null
                banner = StatusBannerState(
                    "Saved ${if (sticker.animated) "animated" else "static"} sticker (${MediaInspector.formatBytes(sticker.size)}).",
                    BannerKind.SUCCESS
                )
            }.onFailure {
                banner = StatusBannerState(it.message ?: "Conversion failed.", BannerKind.ERROR)
            }
            busy = false
        }
    }

    fun convertAll() {
        if (busy || media.isEmpty()) return
        val queue = media.toList()
        scope.launch {
            busy = true
            var completed = 0
            var failed = 0
            var lastError: String? = null
            queue.forEachIndexed { idx, item ->
                banner = StatusBannerState(
                    "Converting ${idx + 1}/${queue.size} · ${item.name}",
                    BannerKind.INFO,
                    progress = (idx.toFloat() / queue.size).coerceIn(0.05f, 0.95f),
                    busy = true
                )
                runCatching {
                    convert(item, ConversionOptions()) { _, _ -> }
                }.onSuccess {
                    completed++
                }.onFailure {
                    failed++
                    lastError = it.message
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
            busy = false
        }
    }

    fun openUrl(url: String, errorToast: String = "No app could open this link.") {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, errorToast, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = StudioColors.Canvas,
        contentColor = StudioColors.Ink,
        topBar = {
            StudioTopBar(
                showSettingsAction = tab != 2,
                onSettingsClick = { tab = 2 }
            )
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
                    busy = busy,
                    onEditMedia = { editingMedia = it },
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
                    onFilterChange = { filter = it },
                    onAddToWhatsApp = addToWhatsApp,
                    onPreviewSticker = { previewSticker = it },
                    onGoToStudio = { tab = 0 },
                    onOpenChannel = { openUrl(AppLinks.WHATSAPP_CHANNEL, "Could not open WhatsApp channel.") }
                )
                else -> SettingsScreen(
                    stickerCount = stickers.size,
                    queueCount = media.size
                )
            }
        }
    }

    editingMedia?.let { item ->
        StickerEditorSheet(
            item = item,
            busy = busy,
            onConvert = { opts -> runConversion(item, opts) },
            onSaveOriginal = {
                val ext = MediaInspector.extensionForMime(item.mimeType)
                val safeBase = item.name.substringBeforeLast('.').replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(40)
                    .ifBlank { "media" }
                exportFile(item.path, "$safeBase.$ext", item.mimeType)
            },
            onDismiss = { if (!busy) editingMedia = null }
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
private fun StudioTopBar(
    showSettingsAction: Boolean,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_logo),
            contentDescription = "Gif2Sticker logo",
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Gif2Sticker",
            style = MaterialTheme.typography.titleLarge,
            color = StudioColors.Ink
        )
        Spacer(Modifier.weight(1f))
        if (showSettingsAction) {
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.Settings,
                    contentDescription = "Settings",
                    tint = StudioColors.InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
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
    busy: Boolean,
    onEditMedia: (MediaItem) -> Unit,
    onQuickConvert: (MediaItem) -> Unit,
    onDeleteMedia: (MediaItem) -> Unit,
    onBuyMeACoffee: () -> Unit
) {
    var showQuickGuide by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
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
                shape = RoundedCornerShape(18.dp),
                color = StudioColors.Surface,
                border = BorderStroke(1.dp, StudioColors.Border),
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
                StatusBanner(state = banner, onDismiss = onDismissBanner)
            }
        }

        item(key = "queue_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Queue",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.Ink
                )
                if (media.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${media.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = StudioColors.InkMuted
                    )
                }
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

        if (media.isEmpty()) {
            item(key = "empty_studio") {
                EmptyStateView(
                    icon = StudioIcons.Film,
                    title = "No media queued yet",
                    description = "Fetch a GIF or clip from X above, or import photos, GIFs, and videos from your device.",
                    action = {
                        TextButton(
                            onClick = { showQuickGuide = !showQuickGuide },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = StudioIcons.Help,
                                contentDescription = null,
                                tint = StudioColors.InkSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (showQuickGuide) "Hide guide" else "How to use",
                                color = StudioColors.InkSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                )
            }
            if (showQuickGuide) {
                item(key = "quick_guide") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioColors.Surface,
                        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(top = 14.dp)) {
                            HowToUseContent()
                        }
                    }
                }
            }
        } else {
            items(media, key = { it.path }) { item ->
                MediaQueueCard(
                    item = item,
                    busy = busy,
                    onEdit = { onEditMedia(item) },
                    onConvert = { onQuickConvert(item) },
                    onDelete = { onDeleteMedia(item) }
                )
            }
        }

        // Last item on the home screen: tasteful Buy me a coffee support card.
        item(key = "coffee_footer") {
            Column(modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                SupportCoffeeCard(onClick = onBuyMeACoffee)
            }
        }
    }
}

@Composable
private fun MediaQueueCard(
    item: MediaItem,
    busy: Boolean,
    onEdit: () -> Unit,
    onConvert: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !busy, onClick = onEdit)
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
                modifier = Modifier.size(60.dp)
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
                onClick = onEdit,
                enabled = !busy,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.Sliders,
                    contentDescription = "Edit options",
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
    onOpenChannel: () -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioColors.Ink
                )
                Text(
                    text = "${stickers.size} saved locally · up to 30 per pack",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioColors.InkSecondary
                )
            }
        }

        // WhatsApp pack readiness cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PackStatusCard(
                title = "Animated",
                subtitle = "${(3 - animatedCount).coerceAtLeast(0)} more needed",
                count = animatedCount,
                onAddClick = { onAddToWhatsApp(true) },
                modifier = Modifier.weight(1f)
            )
            PackStatusCard(
                title = "Static",
                subtitle = "${(3 - staticCount).coerceAtLeast(0)} more needed",
                count = staticCount,
                onAddClick = { onAddToWhatsApp(false) },
                modifier = Modifier.weight(1f)
            )
        }

        // Dedicated, unmistakable WhatsApp pack CTA button(s)
        val showAnimatedBtn = filter != StickerFilter.STATIC
        val showStaticBtn = filter == StickerFilter.STATIC || staticCount >= 3
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showAnimatedBtn) {
                val ready = animatedCount >= 3
                Button(
                    onClick = { onAddToWhatsApp(true) },
                    enabled = ready,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.Emerald,
                        contentColor = StudioColors.OnEmerald,
                        disabledContainerColor = StudioColors.SurfaceRaised,
                        disabledContentColor = StudioColors.InkMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (ready) {
                            "Add animated pack to WhatsApp (${animatedCount.coerceAtMost(30)})"
                        } else {
                            "Add animated pack to WhatsApp ($animatedCount/3)"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            if (showStaticBtn) {
                val ready = staticCount >= 3
                if (filter == StickerFilter.STATIC) {
                    Button(
                        onClick = { onAddToWhatsApp(false) },
                        enabled = ready,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.Emerald,
                            contentColor = StudioColors.OnEmerald,
                            disabledContainerColor = StudioColors.SurfaceRaised,
                            disabledContentColor = StudioColors.InkMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (ready) {
                                "Add photo pack to WhatsApp (${staticCount.coerceAtMost(30)})"
                            } else {
                                "Add photo pack to WhatsApp ($staticCount/3)"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onAddToWhatsApp(false) },
                        enabled = ready,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioColors.Emerald.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = StudioColors.Emerald,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Add photo pack to WhatsApp (${staticCount.coerceAtMost(30)})",
                            color = StudioColors.Emerald,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }


        // Filter row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StickerFilter.entries.forEach { option ->
                val selected = option == filter
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) StudioColors.Primary else StudioColors.Surface,
                    border = BorderStroke(1.dp, if (selected) StudioColors.Primary else StudioColors.BorderSubtle),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onFilterChange(option) }
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) StudioColors.OnPrimary else StudioColors.InkSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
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
