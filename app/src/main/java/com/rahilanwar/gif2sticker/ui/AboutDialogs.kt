package com.rahilanwar.gif2sticker.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rahilanwar.gif2sticker.R
import com.rahilanwar.gif2sticker.ui.theme.StudioColors

@Composable
fun AboutGif2StickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showPrivacy by remember { mutableStateOf(false) }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "No app could open this link.", Toast.LENGTH_SHORT).show()
        }
    }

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
                modifier = Modifier
                    .padding(22.dp)
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = "Gif2Sticker",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Gif2Sticker", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Local-first sticker studio",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.InkSecondary
                        )
                    }
                }

                HorizontalDivider(color = StudioColors.BorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Capabilities", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                    Text("Download GIFs, videos and photos from public X posts or direct URLs.", style = MaterialTheme.typography.bodySmall)
                    Text("Trim clips, switch Fit/Crop framing, and tune WebP compression locally.", style = MaterialTheme.typography.bodySmall)
                    Text("Export individual WebP stickers or add 3–30 sticker packs to WhatsApp.", style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider(color = StudioColors.BorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Privacy", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                    Text(
                        "No account, ads, or analytics. Conversion happens entirely on your device; " +
                            "X downloads use FxTwitter / VXTwitter to fetch public media.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.InkSecondary
                    )
                    AboutLinkRow("Read Privacy Policy") { showPrivacy = true }
                }

                HorizontalDivider(color = StudioColors.BorderSubtle)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Developer", style = MaterialTheme.typography.labelMedium, color = StudioColors.InkSecondary)
                    Text("Rahil Anwar", style = MaterialTheme.typography.titleSmall)
                    AboutLinkRow("Contact on Telegram") { openUrl("https://t.me/RahilAnw4r") }
                    AboutLinkRow("Source code on GitHub") { openUrl("https://github.com/rahilanw4r/gif2sticker") }
                    AboutLinkRow("Report an issue") { openUrl("https://github.com/rahilanw4r/gif2sticker/issues") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = StudioColors.Ink)
                    }
                }
            }
        }
    }

    if (showPrivacy) {
        PrivacyPolicyDialog(onDismiss = { showPrivacy = false })
    }
}

@Composable
private fun AboutLinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StudioColors.Emerald)
        Icon(
            StudioIcons.ArrowUpRight,
            contentDescription = null,
            tint = StudioColors.Emerald,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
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
                modifier = Modifier
                    .padding(22.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Privacy Policy", style = MaterialTheme.typography.titleLarge)
                HorizontalDivider(color = StudioColors.BorderSubtle)
                Text(
                    "Gif2Sticker does not operate a server that stores your files or personal data. " +
                        "There are no accounts, ads, or analytics.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("On-device storage", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Only media you import or download, stickers you create, and a local index " +
                        "are kept in private app storage. Uninstalling removes all app data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkSecondary
                )
                Text("X downloads", style = MaterialTheme.typography.titleSmall)
                Text(
                    "The X post ID is sent to FxTwitter (or VXTwitter as fallback) to locate public media, " +
                        "which your device downloads directly from its media host.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkSecondary
                )
                AboutLinkRow("View full policy on GitHub") {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rahilanw4r/gif2sticker/blob/main/PRIVACY.md"))
                        )
                    }.onFailure {
                        Toast.makeText(context, "Could not open the full policy.", Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = StudioColors.Ink)
                    }
                }
            }
        }
    }
}
