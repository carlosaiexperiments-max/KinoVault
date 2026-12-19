package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.MovieItem
import com.example.data.model.PlaybackRequest
import com.example.data.model.StreamSource
import com.example.data.model.formatBytes
import com.example.ui.DetailUiState
import com.example.ui.components.DirectUrlDialog
import com.example.ui.components.ErrorInlineBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.OnlineEmeraldContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TealSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieDetailScreen(
    state: DetailUiState,
    isSaved: Boolean,
    onBack: () -> Unit,
    onToggleSave: (MovieItem, String?) -> Unit,
    onPlayStream: (PlaybackRequest) -> Unit,
    onDownloadStream: (title: String, stream: StreamSource, posterUrl: String?) -> Unit,
    onSearchInArchive: (String) -> Unit,
    onPlayCustomUrl: (title: String, url: String, isLive: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var showCustomUrlDialog by remember { mutableStateOf(false) }
    val detail = state.detail
    val item = detail?.item

    if (item == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (showCustomUrlDialog) {
        DirectUrlDialog(
            initialTitle = item.title,
            initialIsLive = false,
            onDismiss = { showCustomUrlDialog = false },
            onPlay = onPlayCustomUrl,
        )
    }

    val primaryStream = detail.streams.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 48.dp),
    ) {
        // Hero Backdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = item.backdropUrl ?: item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0x880B0D12),
                                Color(0x330B0D12),
                                MaterialTheme.colorScheme.background,
                            )
                        )
                    )
            )
            // Back button + Save button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_btn"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
                FilledTonalIconButton(
                    onClick = { onToggleSave(item, primaryStream?.url) },
                    modifier = Modifier.testTag("detail_save_btn"),
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isSaved) "Quitar de Biblioteca" else "Guardar en Biblioteca",
                        tint = if (isSaved) AmberPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Title & poster overlap at bottom of hero
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(92.dp)
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface),
                )
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(
                        text = if (detail.isPlayableDirectly) "REPRODUCIBLE • MP4" else item.source.label.uppercase(),
                        containerColor = if (detail.isPlayableDirectly) OnlineEmeraldContainer else TealContainer,
                        contentColor = if (detail.isPlayableDirectly) OnlineEmerald else TealSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (item.year.isNotBlank()) {
                            Text(
                                item.year,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!detail.runtime.isNullOrBlank()) {
                            Text(
                                "• ${detail.runtime}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!item.rating.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = AmberPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    item.rating,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.error != null) {
                ErrorInlineBanner(message = state.error)
            }

            // Primary action buttons
            if (primaryStream != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            onPlayStream(
                                PlaybackRequest(
                                    mediaId = item.id,
                                    title = item.title,
                                    subtitle = listOfNotNull(item.year.takeIf { it.isNotBlank() }, primaryStream.label).joinToString(" • "),
                                    streamUrl = primaryStream.url,
                                    format = primaryStream.format,
                                    isLive = false,
                                    posterUrl = item.posterUrl,
                                    canDownload = true,
                                    originLabel = primaryStream.originLabel,
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("detail_play_btn"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reproducir")
                    }
                    FilledTonalButton(
                        onClick = { onDownloadStream(item.title, primaryStream, item.posterUrl) },
                        modifier = Modifier.height(48.dp).testTag("detail_download_btn"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Descargar")
                    }
                }
            } else if (!state.isLoading) {
                // Honest keyless metadata notice with real actionable paths
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = TealSecondary)
                            Text(
                                "Solo metadatos keyless (sin host incluido)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            "Esta ficha proviene de ${item.source.label} (${item.imdbId ?: "ID local"}). Puedes buscar una copia de dominio público en Internet Archive o reproducir un enlace directo propio (.mp4 / .m3u8).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onSearchInArchive(item.title)
                                    onBack()
                                },
                                modifier = Modifier.weight(1f).testTag("detail_search_archive_btn"),
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Buscar en Archive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { showCustomUrlDialog = true },
                                modifier = Modifier.testTag("detail_custom_url_btn"),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("URL propia")
                            }
                        }
                    }
                }
            }

            // Synopsis
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sinopsis", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = item.overview.ifBlank { "Sin sinopsis disponible en la fuente pública." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Tags / genres
            if (item.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item.tags.forEach { tag ->
                        StatusPill(
                            text = tag,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Available streams selector
            if (state.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Resolviendo enlaces directos...", style = MaterialTheme.typography.bodySmall)
                }
            } else if (detail.streams.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Fuentes resueltas (${detail.streams.size})",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    detail.streams.forEach { stream ->
                        StreamOptionRow(
                            stream = stream,
                            onPlay = {
                                onPlayStream(
                                    PlaybackRequest(
                                        mediaId = "${item.id}:${stream.id}",
                                        title = item.title,
                                        subtitle = listOfNotNull(stream.label, stream.resolution).joinToString(" • "),
                                        streamUrl = stream.url,
                                        format = stream.format,
                                        isLive = false,
                                        posterUrl = item.posterUrl,
                                        canDownload = true,
                                        originLabel = stream.originLabel,
                                    )
                                )
                            },
                            onDownload = { onDownloadStream(item.title, stream, item.posterUrl) },
                        )
                    }
                }
            }

            // Directors / cast
            if (detail.directors.isNotEmpty() || detail.cast.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (detail.directors.isNotEmpty()) {
                            Text("Dirección", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(detail.directors.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (detail.cast.isNotEmpty()) {
                            Text("Reparto", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(detail.cast.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (!detail.licenseInfo.isNullOrBlank()) {
                Text(
                    text = "Licencia / origen: ${detail.licenseInfo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StreamOptionRow(
    stream: StreamSource,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stream.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = buildString {
                        append(stream.format.label)
                        if (stream.resolution != null) append(" • ${stream.resolution}")
                        if (stream.sizeBytes != null && stream.sizeBytes > 0L) append(" • ${formatBytes(stream.sizeBytes)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.Download, contentDescription = "Descargar ${stream.label}")
            }
            FilledTonalIconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir ${stream.label}", tint = AmberPrimary)
            }
        }
    }
}
