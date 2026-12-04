package com.example.nexus.ui.components

import android.app.DownloadManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.nexus.data.NexusDownloadItem
import com.example.nexus.data.NexusDownloadManager
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassRadius
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.Typography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsBottomSheet(
    onDismiss: () -> Unit,
    onRequestNotificationPermission: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val downloads by NexusDownloadManager.downloads.collectAsState()
    val hasNotifPerm = remember(downloads.size) { NexusDownloadManager.hasNotificationPermission(context) }
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        NexusDownloadManager.refreshStatuses(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = GlassRadius.Sheet, topEnd = GlassRadius.Sheet),
        containerColor = colors.surfaceSheet,
        scrimColor = Color(0x280F172A)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .padding(bottom = 24.dp)
                .testTag("downloads_bottom_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NexusGoogleBlue.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = NexusGoogleBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Downloads",
                        style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${downloads.size} file${if (downloads.size == 1) "" else "s"} • Saved in Downloads/NEXUS",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
                GlassChip(
                    label = "System Folder",
                    selected = false,
                    accentColor = NexusGoogleBlue,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Open Downloads folder",
                            tint = NexusGoogleBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }

            if (!hasNotifPerm && onRequestNotificationPermission != null) {
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Enable notifications to see download alerts in your status bar.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary),
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            onClick = onRequestNotificationPermission,
                            isPrimary = true,
                            testTag = "enable_download_notifications_btn"
                        ) {
                            Text("Enable", style = Typography.labelMedium.copy(color = Color.White))
                        }
                    }
                }
            }

            if (downloads.isEmpty()) {
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No downloads yet",
                            style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Files, images, PDFs, and Deep Research reports you download appear here with status notifications.",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        DownloadRowCard(
                            item = item,
                            dateLabel = dateFmt.format(Date(item.createdAt)),
                            onOpen = { NexusDownloadManager.openDownload(context, item) },
                            onShare = { NexusDownloadManager.shareDownload(context, item) },
                            onDelete = { NexusDownloadManager.removeDownload(context, item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRowCard(
    item: NexusDownloadItem,
    dateLabel: String,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val mime = item.mimeType.lowercase()
    val icon = when {
        mime.contains("pdf") || item.fileName.endsWith(".pdf", true) -> Icons.Default.PictureAsPdf
        mime.startsWith("image/") -> Icons.Default.Image
        mime.startsWith("video/") -> Icons.Default.VideoFile
        mime.startsWith("audio/") -> Icons.Default.AudioFile
        mime.startsWith("text/") -> Icons.Default.Description
        else -> Icons.Default.InsertDriveFile
    }
    val statusColor = when (item.status.uppercase()) {
        "COMPLETED" -> NexusGoogleGreen
        "FAILED" -> NexusGoogleRed
        else -> NexusVibrantOrange
    }
    val sizeText = NexusDownloadManager.formatBytes(item.sizeBytes)
    val metaLine = buildList {
        add(item.status.lowercase().replaceFirstChar { it.uppercase() })
        if (sizeText.isNotBlank()) add(sizeText)
        add(dateLabel)
    }.joinToString(" • ")

    GlassInsetBox(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("download_item_${item.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusVibrantPurple.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = NexusVibrantPurple,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = Typography.bodyMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
                    style = Typography.labelSmall.copy(color = statusColor),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Share, contentDescription = "Share download", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Remove download", tint = NexusGoogleRed, modifier = Modifier.size(18.dp))
            }
        }
    }
}
