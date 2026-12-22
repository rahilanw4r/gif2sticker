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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
    const val TELEGRAM_ANNOUNCEMENTS = "https://t.me/BootScreenChats"
    const val TELEGRAM_FEEDBACK = "https://t.me/BootScreenLabsChat"
    const val TELEGRAM_DEVELOPER = "https://t.me/RahilAnw4r"
    const val PRIVACY_POLICY = "https://github.com/rahilanw4r/gif2sticker/blob/main/PRIVACY.md"
    const val GITHUB_REPO = "https://github.com/rahilanw4r/gif2sticker"
    const val GITHUB_ISSUES = "https://github.com/rahilanw4r/gif2sticker/issues"
    const val WHATSAPP_CHANNEL = "https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L"
}

@Composable
fun SettingsScreen(
    stickerCount: Int,
    queueCount: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showGuide by remember { mutableStateOf(false) }

    val versionName = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.5.1"
        }.getOrDefault("0.5.1")
    }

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
                "Turn X GIFs, videos & photos into smooth WhatsApp stickers with Gif2Sticker: ${AppLinks.GITHUB_REPO}"
            )
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Gif2Sticker"))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Screen header
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = StudioColors.Ink
                )
                // Compact app identity banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = StudioColors.Surface,
                    border = BorderStroke(1.dp, StudioColors.BorderSubtle),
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
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Gif2Sticker",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioColors.Ink
                            )
                            Text(
                                text = "Local-first · $stickerCount stickers · $queueCount queued",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = StudioColors.InkMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioColors.SurfaceRaised,
                            border = BorderStroke(1.dp, StudioColors.BorderSubtle)
                        ) {
                            Text(
                                text = "v$versionName",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = StudioColors.InkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 1: About & Support (modeled after the clean grouped reference layout)
        item(key = "about_support") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader("About & Support")
                SettingsGroupCard {
                    SettingsRow(
                        icon = StudioIcons.Coffee,
                        iconTint = StudioColors.Amber,
                        iconBg = StudioColors.AmberSurface,
                        title = "Buy me a coffee",
                        subtitle = "Support independent open-source development",
                        trailingText = "Support",
                        trailingTint = StudioColors.Amber,
                        onClick = { openUrl(AppLinks.BUY_ME_A_COFFEE) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Help,
                        title = "How to use",
                        subtitle = "Quick 4-step guide to creating sticker packs",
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
                        icon = StudioIcons.Shield,
                        title = "Privacy policy",
                        subtitle = "No accounts, ads, or tracking · view on GitHub",
                        onClick = { openUrl(AppLinks.PRIVACY_POLICY) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Code,
                        title = "Source code",
                        subtitle = "Open-source on GitHub",
                        trailingText = "GitHub",
                        onClick = { openUrl(AppLinks.GITHUB_REPO) }
                    )
                }
            }
        }

        // Section 2: Community & Developer
        item(key = "community") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader("Community & Feedback")
                SettingsGroupCard {
                    SettingsRow(
                        icon = StudioIcons.Send,
                        iconTint = StudioColors.Emerald,
                        iconBg = StudioColors.EmeraldMuted,
                        title = "Official announcements",
                        subtitle = "Release updates & changelogs",
                        trailingText = "BootScreenChats",
                        onClick = { openUrl(AppLinks.TELEGRAM_ANNOUNCEMENTS) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.MessageCircle,
                        title = "Suggestions & feedback",
                        subtitle = "Share ideas or ask for help",
                        trailingText = "BootScreenLabsChat",
                        onClick = { openUrl(AppLinks.TELEGRAM_FEEDBACK) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.User,
                        title = "Developer",
                        subtitle = "Rahil Anwar",
                        trailingText = "@RahilAnw4r",
                        onClick = { openUrl(AppLinks.TELEGRAM_DEVELOPER) }
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = Icons.Default.Share,
                        title = "WhatsApp channel",
                        subtitle = "Community sticker drops & updates",
                        onClick = { openUrl(AppLinks.WHATSAPP_CHANNEL) }
                    )
                }
            }
        }

        // Section 3: App Actions
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader("More")
                SettingsGroupCard {
                    SettingsRow(
                        icon = Icons.Default.Share,
                        title = "Share Gif2Sticker",
                        subtitle = "Send the GitHub link to a friend",
                        onClick = ::shareApp
                    )
                    SettingsInsetDivider()
                    SettingsRow(
                        icon = StudioIcons.Bug,
                        title = "Report a bug",
                        subtitle = "Open an issue on GitHub",
                        onClick = { openUrl(AppLinks.GITHUB_ISSUES) }
                    )
                }
            }
        }

        // Quiet footer
        item(key = "footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Gif2Sticker v$versionName",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioColors.InkMuted
                )
                Text(
                    text = "Made by Rahil Anwar · MIT License",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkMuted.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp
        ),
        color = StudioColors.Amber,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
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
        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    trailingTint: Color = StudioColors.InkMuted,
    iconTint: Color = StudioColors.InkSecondary,
    iconBg: Color = StudioColors.SurfaceRaised,
    trailingIcon: ImageVector = StudioIcons.ChevronRight,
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
                .size(38.dp)
                .clip(CircleShape)
                .background(iconBg)
                .border(1.dp, StudioColors.BorderSubtle, CircleShape),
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = trailingTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = StudioColors.InkMuted.copy(alpha = 0.7f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun HowToUseContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, bottom = 14.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val steps = listOf(
            "1" to ("Paste a link or import" to "Drop any public X post link, direct .gif URL, or import GIFs, videos, and photos from your device."),
            "2" to ("Convert or customize" to "Tap Make for one-tap conversion, or tap any queued item to trim (up to 10s), choose Fit/Crop, or tune quality."),
            "3" to ("Build a pack (3–30)" to "WhatsApp packs need at least 3 animated or 3 static stickers. Keep all your favorites in Library."),
            "4" to ("Add to WhatsApp" to "Open Library and tap the emerald Add pack button, or tap any sticker to preview, share, or save as WebP.")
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
                        .background(StudioColors.SurfaceRaised)
                        .border(1.dp, StudioColors.Border, CircleShape),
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
 * Tasteful, compact Buy me a coffee card placed at the very bottom of Studio.
 */
@Composable
fun SupportCoffeeCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioColors.Surface,
        border = BorderStroke(1.dp, StudioColors.BorderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(StudioColors.AmberSurface)
                    .border(1.dp, StudioColors.Amber.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Coffee,
                    contentDescription = null,
                    tint = StudioColors.Amber,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Enjoying Gif2Sticker?",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioColors.Ink
                )
                Text(
                    text = "Buy me a coffee · keeps the app free & ad-free",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = StudioIcons.ArrowUpRight,
                contentDescription = null,
                tint = StudioColors.Amber,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
