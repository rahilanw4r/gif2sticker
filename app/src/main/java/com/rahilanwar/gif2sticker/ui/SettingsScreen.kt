package com.rahilanwar.gif2sticker.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahilanwar.gif2sticker.R
import com.rahilanwar.gif2sticker.ui.theme.StudioColors

object AppLinks {
    const val BUY_ME_A_COFFEE = "https://buymeacoffee.com/rahilanwar"
    const val TELEGRAM_ANNOUNCEMENTS = "https://t.me/BootScreenLabs"
    const val TELEGRAM_FEEDBACK = "https://t.me/BootScreenLabsChat"
    const val TELEGRAM_DEVELOPER = "https://t.me/RahilAnw4r"
    const val PRIVACY_POLICY = "https://rahilanw4r.github.io/gif2sticker/privacy.html"
    const val GITHUB_REPO = "https://github.com/rahilanw4r/gif2sticker"
    const val GITHUB_RELEASES = "https://github.com/rahilanw4r/gif2sticker/releases/latest"
    const val WHATSAPP_CHANNEL = "https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L"
}

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    stickerCount: Int,
    queueCount: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showGuide by remember { mutableStateOf(false) }

    val versionName = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            val raw = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.6.0"
            raw.substringBefore('-')
        }.getOrDefault("0.6.0")
    }

    val stickerLabel = if (stickerCount == 1) "1 sticker" else "$stickerCount stickers"

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "No app could open this link.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareApp() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Turn X GIFs, videos & photos into smooth WhatsApp stickers with Gif2Sticker — free & ad-free: ${AppLinks.GITHUB_RELEASES}"
            )
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Gif2Sticker"))
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Clean editorial header without redundant app bar
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioColors.Ink
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = "Gif2Sticker",
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Gif2Sticker",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioColors.Ink,
                                maxLines = 1
                            )
                            Text(
                                text = "$stickerLabel · $queueCount queued",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = StudioColors.InkMuted,
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = StudioColors.SurfaceRaised
                        ) {
                            Text(
                                text = "v$versionName",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = StudioColors.InkSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 1: About & Support
        item(key = "about") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionHeader("Preferences & Support")
                SettingsGroupCard {
                    SettingsRow(
                        icon = if (darkTheme) StudioIcons.Moon else StudioIcons.Sun,
                        title = "Dark mode",
                        subtitle = if (darkTheme) "Graphite dark appearance" else "Clean light appearance",
                        trailingContent = {
                            androidx.compose.material3.Switch(
                                checked = darkTheme,
                                onCheckedChange = { onToggleTheme() },
                                colors = androidx.compose.material3.SwitchDefaults.colors(
                                    checkedThumbColor = StudioColors.OnEmerald,
                                    checkedTrackColor = StudioColors.Emerald,
                                    uncheckedThumbColor = StudioColors.InkSecondary,
                                    uncheckedTrackColor = StudioColors.SurfaceRaised,
                                    uncheckedBorderColor = StudioColors.Border
                                )
                            )
                        },
                        onClick = onToggleTheme
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Help,
                        title = "How to use",
                        subtitle = "4-step guide to creating sticker packs",
                        trailingIcon = if (showGuide) StudioIcons.ChevronDown else StudioIcons.ChevronRight,
                        onClick = { showGuide = !showGuide }
                    )
                    AnimatedVisibility(
                        visible = showGuide,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        HowToUseContent()
                    }
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Coffee,
                        iconTint = StudioColors.Amber,
                        iconBg = StudioColors.AmberSurface,
                        title = "Buy me a coffee",
                        subtitle = "Built solo · keeps it free & ad-free",
                        onClick = { openUrl(AppLinks.BUY_ME_A_COFFEE) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Shield,
                        title = "Privacy policy",
                        subtitle = "No accounts, ads, or tracking",
                        onClick = { openUrl(AppLinks.PRIVACY_POLICY) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Code,
                        title = "Source code",
                        subtitle = "github.com/rahilanw4r/gif2sticker",
                        onClick = { openUrl(AppLinks.GITHUB_REPO) }
                    )
                }
            }
        }

        // Section 2: Community (handles in subtitles so titles never truncate)
        item(key = "community") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionHeader("Community")
                SettingsGroupCard {
                    SettingsRow(
                        icon = Icons.Default.Share,
                        iconTint = StudioColors.Emerald,
                        iconBg = StudioColors.EmeraldMuted,
                        title = "WhatsApp channel",
                        subtitle = "Add ready-made stickers to your chats",
                        onClick = { openUrl(AppLinks.WHATSAPP_CHANNEL) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Send,
                        title = "Official announcements",
                        subtitle = "t.me/BootScreenLabs",
                        onClick = { openUrl(AppLinks.TELEGRAM_ANNOUNCEMENTS) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.MessageCircle,
                        title = "Suggestions & feedback",
                        subtitle = "t.me/BootScreenLabsChat",
                        onClick = { openUrl(AppLinks.TELEGRAM_FEEDBACK) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.User,
                        title = "Developer",
                        subtitle = "Rahil Anwar · t.me/RahilAnw4r",
                        onClick = { openUrl(AppLinks.TELEGRAM_DEVELOPER) }
                    )
                }
            }
        }

        // Section 3: Feedback & Sharing
        item(key = "more") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsSectionHeader("App")
                SettingsGroupCard {
                    SettingsRow(
                        icon = Icons.Default.Share,
                        title = "Share Gif2Sticker",
                        subtitle = "Share the GitHub Releases APK link",
                        onClick = ::shareApp
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Bug,
                        title = "Report a bug",
                        subtitle = "Message Rahil on t.me/RahilAnw4r",
                        onClick = { openUrl(AppLinks.TELEGRAM_DEVELOPER) }
                    )
                }
            }
        }

        // Minimal footer
        item(key = "footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Gif2Sticker v$versionName",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioColors.InkMuted
                )
                Text(
                    text = "Rahil Anwar · MIT License",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkMuted.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        ),
        color = StudioColors.InkMuted,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = StudioColors.Surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsInsetDivider() {
    HorizontalDivider(
        color = StudioColors.BorderSubtle,
        modifier = Modifier.padding(start = 66.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = StudioColors.InkSecondary,
    iconBg: Color = StudioColors.SurfaceRaised,
    trailingIcon: ImageVector = StudioIcons.ChevronRight,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = StudioColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailingContent != null) {
            trailingContent()
        } else {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = StudioColors.InkMuted.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun HowToUseContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val steps = listOf(
            "1" to ("Paste a link or import" to "Drop an X post link, direct .gif URL, or import from your device."),
            "2" to ("Save or convert" to "Tap the download icon to save the GIF to Files, or tap Make to convert it into a WhatsApp sticker."),
            "3" to ("Collect 3 or more" to "WhatsApp packs need at least 3 animated or 3 static stickers."),
            "4" to ("Add to WhatsApp" to "Open Library and tap Add to WhatsApp at the top.")
        )
        steps.forEach { (num, pair) ->
            val (heading, desc) = pair
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(StudioColors.EmeraldMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = num,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = StudioColors.Emerald
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = StudioColors.Ink
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.InkMuted
                    )
                }
            }
        }
    }
}

/**
 * Minimal, centered Buy me a coffee pill link placed quietly at the bottom of Studio.
 */
@Composable
fun SupportCoffeeLink(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Built solo, free forever — no ads, no tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.InkMuted
        )
        Surface(
            shape = CircleShape,
            color = StudioColors.Surface,
            border = BorderStroke(1.dp, StudioColors.BorderSubtle),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = StudioIcons.Coffee,
                    contentDescription = null,
                    tint = StudioColors.Amber,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Buy me a coffee",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = StudioColors.InkSecondary,
                    maxLines = 1
                )
                Icon(
                    imageVector = StudioIcons.ArrowUpRight,
                    contentDescription = null,
                    tint = StudioColors.InkMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
