package com.rahilanwar.gif2sticker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.rahilanwar.gif2sticker.data.LibraryStore
import com.rahilanwar.gif2sticker.data.MediaInspector
import com.rahilanwar.gif2sticker.data.MediaItem
import com.rahilanwar.gif2sticker.data.StickerItem
import com.rahilanwar.gif2sticker.data.XMediaDownloader
import com.rahilanwar.gif2sticker.ui.Gif2StickerApp
import com.rahilanwar.gif2sticker.ui.theme.Gif2StickerTheme
import com.rahilanwar.gif2sticker.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_IMPORT_BYTES = 100L * 1024L * 1024L

class MainActivity : ComponentActivity() {

    private val libraryStore by lazy { LibraryStore(applicationContext) }
    private val downloader by lazy { XMediaDownloader(applicationContext, libraryStore) }

    private var pendingExportPath: String? = null

    private val exportDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destUri ->
            val srcPath = pendingExportPath
            pendingExportPath = null
            if (destUri == null || srcPath == null) return@registerForActivityResult
            val srcFile = File(srcPath)
            if (!srcFile.isFile) {
                Toast.makeText(this, "Source file is no longer available.", Toast.LENGTH_SHORT).show()
                return@registerForActivityResult
            }
            runCatching {
                contentResolver.openOutputStream(destUri)?.use { output ->
                    srcFile.inputStream().use { input -> input.copyTo(output) }
                } ?: error("Could not open destination.")
            }.onSuccess {
                Toast.makeText(this, "Saved to device.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, it.message ?: "Save failed.", Toast.LENGTH_LONG).show()
            }
        }

    private val whatsappPackLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val validationError = data?.getStringExtra("validation_error")
            when {
                validationError != null -> {
                    android.util.Log.e("Gif2Sticker", "WhatsApp rejected pack: $validationError")
                    Toast.makeText(this, "WhatsApp rejected this pack: $validationError", Toast.LENGTH_LONG).show()
                }
                data?.getBooleanExtra("add_successful", false) == true ||
                    data?.getBooleanExtra("already_added", false) == true -> {
                    Toast.makeText(this, "Sticker pack added to WhatsApp.", Toast.LENGTH_LONG).show()
                }
                else -> {
                    Toast.makeText(this, "WhatsApp import cancelled.", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setContent {
            var darkTheme by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(libraryStore.isDarkTheme())
            }
            androidx.compose.runtime.SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }
            var showSplash by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(true)
            }
            Gif2StickerTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = StudioColors.Canvas
                ) {
                    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                        Gif2StickerApp(
                            darkTheme = darkTheme,
                            onToggleTheme = {
                                val next = !darkTheme
                                darkTheme = next
                                libraryStore.setDarkTheme(next)
                            },
                            loadMedia = libraryStore::loadMedia,
                            loadStickers = libraryStore::loadStickers,
                            importMedia = ::copyImportedMedia,
                            downloadFromUrl = { url, onStatus -> downloader.downloadFromUrl(url, onStatus) },
                            convert = ::convertToSticker,
                            deleteMedia = libraryStore::removeMedia,
                            deleteSticker = libraryStore::removeSticker,
                            shareSticker = ::shareSticker,
                            exportFile = { path, displayName, _ ->
                                pendingExportPath = path
                                exportDocumentLauncher.launch(displayName)
                            },
                            addToWhatsApp = ::addToWhatsApp
                        )
                        com.rahilanwar.gif2sticker.ui.SplashScreenOverlay(
                            visible = showSplash,
                            onFinished = { showSplash = false }
                        )
                    }
                }
            }
        }
    }

    private suspend fun copyImportedMedia(uris: List<Uri>): List<MediaItem> = withContext(Dispatchers.IO) {
        val imported = ArrayList<MediaItem>()
        val errors = ArrayList<String>()
        uris.forEach { uri ->
            runCatching { copySingleImportedMedia(uri) }
                .onSuccess { imported += it }
                .onFailure { errors += (it.message ?: "Import failed") }
        }
        if (imported.isNotEmpty()) {
            libraryStore.addMedia(imported)
        } else if (errors.isNotEmpty()) {
            error(errors.first())
        }
        imported
    }

    private fun copySingleImportedMedia(uri: Uri): MediaItem {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported media"
        val providerMime = contentResolver.getType(uri)?.lowercase().orEmpty()
        val guessedMime = MediaInspector.guessMime(name)
        val initialMime = if (providerMime.startsWith("image/") || providerMime.startsWith("video/")) {
            providerMime
        } else guessedMime

        val mediaDir = File(filesDir, "media").apply { mkdirs() }
        val temp = File(mediaDir, "import_${System.nanoTime()}.tmp")
        var finalFile: File? = null
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_IMPORT_BYTES) { "Media exceeds the 100 MB import limit." }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: error("Could not read this file.")
            require(temp.length() > 0L) { "The selected file is empty." }

            // Trust magic bytes over provider MIME declarations (some pickers
            // report animated GIFs as application/octet-stream or image/png).
            val finalMime = MediaInspector.detectMediaMime(temp) ?: initialMime
            require(finalMime.startsWith("image/") || finalMime.startsWith("video/")) {
                "Unsupported file. Import a GIF, image, or video."
            }

            val ext = MediaInspector.extensionForMime(finalMime)
            val target = File(mediaDir, "source_${System.nanoTime()}.$ext")
            finalFile = target
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return MediaItem(name, target.absolutePath, finalMime, target.length())
        } catch (error: Exception) {
            temp.delete()
            finalFile?.delete()
            throw error
        }
    }

    private suspend fun convertToSticker(
        item: MediaItem,
        options: ConversionOptions,
        onProgress: (Float, String) -> Unit
    ): StickerItem = withContext(Dispatchers.IO) {
        val output = File(File(filesDir, "stickers").apply { mkdirs() }, "sticker_${System.nanoTime()}.webp")
        val source = File(item.path)
        val animated = item.isAnimatedSource
        try {
            if (animated) {
                AnimatedStickerEngine.encode(
                    context = this@MainActivity,
                    source = source,
                    mime = item.mimeType,
                    output = output,
                    options = options,
                    isCancelled = { !coroutineContext[kotlinx.coroutines.Job]!!.isActive },
                    onProgress = onProgress
                )
            } else {
                onProgress(0.4f, "Encoding static WebP…")
                AnimatedStickerEngine.encodeStatic(source, output, options.framing)
                onProgress(1f, "Done")
            }
            val sticker = StickerItem(item.name, output.absolutePath, output.length(), animated)
            withContext(Dispatchers.Main) { libraryStore.addSticker(sticker) }
            sticker
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            output.delete()
            throw cancel
        }
    }

    private fun addToWhatsApp(animated: Boolean) {
        val packId = if (animated) "animated_library" else "static_library"
        val packName = if (animated) "My Animated Stickers" else "My Photo Stickers"
        val count = libraryStore.loadStickers().count { it.animated == animated }
        if (count < 3) {
            Toast.makeText(this, "Create at least 3 stickers for this pack first.", Toast.LENGTH_LONG).show()
            return
        }
        val base = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", packId)
            putExtra("sticker_pack_authority", "$packageName.stickercontentprovider")
            putExtra("sticker_pack_name", packName)
        }
        for (target in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val intent = Intent(base).setPackage(target)
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    whatsappPackLauncher.launch(intent)
                    return
                } catch (error: Exception) {
                    android.util.Log.e("Gif2Sticker", "Could not open WhatsApp import in $target", error)
                }
            }
        }
        Toast.makeText(
            this,
            "WhatsApp was not found or does not support sticker import.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun shareSticker(item: StickerItem) {
        val file = File(item.path)
        if (!file.isFile) {
            Toast.makeText(this, "Sticker file not found.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/webp"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share sticker"))
    }
}
