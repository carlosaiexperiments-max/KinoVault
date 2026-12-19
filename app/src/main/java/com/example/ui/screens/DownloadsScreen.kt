package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DownloadEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaFormat
import com.example.data.model.PlaybackRequest
import com.example.data.model.formatBytes
import com.example.ui.components.IllustratedEmptyState
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.OnlineEmeraldContainer
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    usedStorageBytes: Long,
    onPlayOffline: (PlaybackRequest) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteDownload: (DownloadEntity) -> Unit,
    onBrowseMovies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<DownloadEntity?>(null) }

    if (pendingDelete != null) {
        val target = pendingDelete!!
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Eliminar archivo local") },
            text = { Text("Se borrará «${target.title}» del almacenamiento interno de KinoVault.") },
            confirmButton = {
                Button(
                    onClick = { onDeleteDownload(target); pendingDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = LiveCrimson),
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            },
        )
    }

    val completedCount = downloads.count { it.status == DownloadStatus.COMPLETED.name }
    val activeCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Descargas Offline", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Scoped Storage privado • MP4 progresivo y HLS VOD local (sin ffmpeg-kit).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Storage Summary Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = AmberPrimary)
                        }
                        Column {
                            Text(
                                formatBytes(usedStorageBytes),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "$completedCount listos • $activeCount en curso",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(
                        text = "SCOPED",
                        containerColor = OnlineEmeraldContainer,
                        contentColor = OnlineEmerald,
                    )
                }
            }
        }

        if (downloads.isEmpty()) {
            item {
                IllustratedEmptyState(
                    imageRes = R.drawable.img_empty_downloads,
                    title = "Tu bóveda offline está vacía",
                    subtitle = "Abre una película de dominio público en Cine o un stream VOD y pulsa Descargar para guardarlo en tu dispositivo.",
                    actionLabel = "Explorar Cine",
                    onAction = onBrowseMovies,
                )
            }
        } else {
            items(downloads, key = { it.id }) { item ->
                DownloadItemCard(
                    item = item,
                    onPlay = {
                        val fmt = if (item.format == "HLS") MediaFormat.LOCAL_HLS else MediaFormat.LOCAL_MP4
                        onPlayOffline(
                            PlaybackRequest(
                                mediaId = "local:${item.id}",
                                title = item.title,
                                subtitle = "Offline • ${item.format}",
                                streamUrl = "file://${item.localPath}",
                                format = fmt,
                                isLive = false,
                                posterUrl = item.posterUrl,
                                canDownload = false,
                                originLabel = "Almacenamiento local",
                            )
                        )
                    },
                    onShare = {
                        val file = File(item.localPath)
                        if (file.exists() && item.format != "HLS") {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartir video"))
                            }
                        }
                    },
                    onCancel = { onCancelDownload(item.id) },
                    onDelete = { pendingDelete = item },
                )
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    item: DownloadEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.FAILED)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("download_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = AmberPrimary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                            val pct = (item.progress * 100).toInt()
                            Text(
                                text = if (item.totalBytes > 0) "$pct% • ${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                                else "$pct% • ${formatBytes(item.downloadedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberPrimary,
                            )
                        }
                        DownloadStatus.COMPLETED -> {
                            StatusPill(
                                text = "LISTO • ${item.format} • ${formatBytes(item.downloadedBytes)}",
                                containerColor = OnlineEmeraldContainer,
                                contentColor = OnlineEmerald,
                            )
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                            StatusPill(
                                text = item.errorMessage?.take(34) ?: status.name,
                                containerColor = LiveCrimsonContainer,
                                contentColor = Color(0xFFFFB4B4),
                            )
                        }
                    }
                }

                when (status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancelar descarga", tint = LiveCrimson)
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        IconButton(onClick = onPlay) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir offline", tint = AmberPrimary)
                        }
                        if (item.format == "MP4") {
                            IconButton(onClick = onShare) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartir", modifier = Modifier.size(20.dp))
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED) {
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                    color = AmberPrimary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}
