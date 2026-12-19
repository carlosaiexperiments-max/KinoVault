package com.example.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.IptvChannelEntity
import com.example.data.local.IptvPlaylistEntity
import com.example.data.model.ChannelHealth
import com.example.ui.LiveFilter
import com.example.ui.LiveUiState
import com.example.ui.components.AddPlaylistDialog
import com.example.ui.components.DirectUrlDialog
import com.example.ui.components.ErrorInlineBanner
import com.example.ui.components.IllustratedEmptyState
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.OnlineEmeraldContainer
import com.example.ui.theme.TealSecondary

@Composable
fun LiveIptvScreen(
    state: LiveUiState,
    playlists: List<IptvPlaylistEntity>,
    allChannels: List<IptvChannelEntity>,
    savedIds: Set<String>,
    onSelectPlaylist: (String?) -> Unit,
    onFilterChange: (LiveFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onSyncPlaylist: (IptvPlaylistEntity) -> Unit,
    onAddPlaylist: (name: String, url: String) -> Unit,
    onValidateChannel: (IptvChannelEntity) -> Unit,
    onValidateVisible: (List<IptvChannelEntity>) -> Unit,
    onToggleSaveChannel: (IptvChannelEntity, Boolean) -> Unit,
    onPlayChannel: (IptvChannelEntity) -> Unit,
    onPlayDirectUrl: (title: String, url: String, isLive: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddPlaylistDialog by remember { mutableStateOf(false) }
    var showDirectUrlDialog by remember { mutableStateOf(false) }

    val filteredChannels by remember(allChannels, state.selectedPlaylistId, state.filter, state.query, savedIds) {
        derivedStateOf {
            allChannels.filter { ch ->
                val matchesPlaylist = state.selectedPlaylistId == null || ch.playlistId == state.selectedPlaylistId
                val matchesFilter = when (state.filter) {
                    LiveFilter.ALL -> true
                    LiveFilter.FOOTBALL -> ch.name.contains("futbol", true) ||
                        ch.name.contains("fútbol", true) ||
                        ch.name.contains("football", true) ||
                        ch.name.contains("soccer", true) ||
                        ch.name.contains("liga", true) ||
                        ch.name.contains("gol", true) ||
                        ch.name.contains("sport", true) ||
                        ch.groupTitle.contains("sport", true)
                    LiveFilter.ONLINE -> ch.healthStatus == ChannelHealth.ONLINE.name
                    LiveFilter.FAVORITES -> savedIds.contains(ch.id)
                }
                val matchesQuery = state.query.isBlank() ||
                    ch.name.contains(state.query, true) ||
                    ch.groupTitle.contains(state.query, true) ||
                    (ch.country?.contains(state.query, true) == true)
                matchesPlaylist && matchesFilter && matchesQuery
            }
        }
    }

    val onlineCount by remember(allChannels) {
        derivedStateOf { allChannels.count { it.healthStatus == ChannelHealth.ONLINE.name } }
    }

    if (showAddPlaylistDialog) {
        AddPlaylistDialog(
            onDismiss = { showAddPlaylistDialog = false },
            onAdd = onAddPlaylist,
        )
    }
    if (showDirectUrlDialog) {
        DirectUrlDialog(
            initialTitle = "Partido / Stream M3U8",
            initialIsLive = true,
            onDismiss = { showDirectUrlDialog = false },
            onPlay = onPlayDirectUrl,
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header Stadium Banner
            item {
                LiveSportsHeader(
                    channelCount = allChannels.size,
                    onlineCount = onlineCount,
                    onOpenDirectUrl = { showDirectUrlDialog = true },
                )
            }

            // Playlist selector chips + actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = state.selectedPlaylistId == null,
                                onClick = { onSelectPlaylist(null) },
                                label = { Text("Todas (${allChannels.size})") },
                            )
                        }
                        items(playlists, key = { it.id }) { pl ->
                            FilterChip(
                                selected = state.selectedPlaylistId == pl.id,
                                onClick = { onSelectPlaylist(pl.id) },
                                label = { Text("${pl.name} (${pl.channelCount})") },
                                modifier = Modifier.testTag("playlist_chip_${pl.id}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val targetPlaylist = playlists.firstOrNull { it.id == state.selectedPlaylistId }
                            ?: playlists.firstOrNull()
                        FilledTonalButton(
                            onClick = { targetPlaylist?.let(onSyncPlaylist) },
                            enabled = !state.isSyncing && targetPlaylist != null,
                            modifier = Modifier.weight(1f).testTag("sync_playlist_btn"),
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sincronizar", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onValidateVisible(filteredChannels) },
                            enabled = !state.isValidatingBatch && filteredChannels.isNotEmpty(),
                            modifier = Modifier.weight(1f).testTag("validate_batch_btn"),
                        ) {
                            if (state.isValidatingBatch) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Validar HTTP", maxLines = 1)
                        }
                    }

                    if (!state.statusMessage.isNullOrBlank()) {
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = TealSecondary,
                        )
                    }
                }
            }

            if (state.error != null) {
                item {
                    ErrorInlineBanner(
                        message = state.error,
                        onRetry = {
                            val target = playlists.firstOrNull { it.id == state.selectedPlaylistId } ?: playlists.firstOrNull()
                            target?.let(onSyncPlaylist)
                        },
                    )
                }
            }

            // Search & Quick filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Buscar canal, fútbol, país...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Buscar canal") },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Limpiar")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.secondary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("live_search_input"),
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LiveFilter.entries) { filter ->
                            FilterChip(
                                selected = state.filter == filter,
                                onClick = { onFilterChange(filter) },
                                label = { Text(filter.label) },
                                leadingIcon = if (filter == LiveFilter.FOOTBALL) {
                                    { Icon(Icons.Rounded.SportsSoccer, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.testTag("live_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (filteredChannels.isEmpty()) {
                item {
                    IllustratedEmptyState(
                        imageRes = R.drawable.img_empty_sports,
                        title = "Sin canales visibles",
                        subtitle = "Sincroniza iptv-org Sports o añade una lista M3U8 pública para validar y ver canales en vivo.",
                        actionLabel = if (allChannels.isEmpty()) "Sincronizar Deportes" else "Añadir lista M3U",
                        onAction = {
                            if (allChannels.isEmpty()) {
                                playlists.firstOrNull()?.let(onSyncPlaylist)
                            } else {
                                showAddPlaylistDialog = true
                            }
                        },
                    )
                }
            } else {
                items(filteredChannels, key = { it.id }) { channel ->
                    IptvChannelCard(
                        channel = channel,
                        isSaved = savedIds.contains(channel.id),
                        onPlay = { onPlayChannel(channel) },
                        onValidate = { onValidateChannel(channel) },
                        onToggleSave = { onToggleSaveChannel(channel, savedIds.contains(channel.id)) },
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddPlaylistDialog = true },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_playlist_fab"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Añadir lista M3U")
        }
    }
}

@Composable
private fun LiveSportsHeader(
    channelCount: Int,
    onlineCount: Int,
    onOpenDirectUrl: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(22.dp)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_sports),
            contentDescription = "Estadio IPTV en vivo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xEE0B0D12), Color(0xAA0B0D12), Color(0x330B0D12))
                    )
                )
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = "IPTV • M3U8",
                    containerColor = LiveCrimsonContainer.copy(alpha = 0.9f),
                    contentColor = Color(0xFFFFB4B4),
                    dotColor = LiveCrimson,
                )
                StatusPill(
                    text = "$onlineCount/$channelCount OK",
                    containerColor = Color(0xCC1D2330),
                    contentColor = TealSecondary,
                )
            }
            Column {
                Text(
                    "Deportes & TV en Vivo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                )
                Text(
                    "Parser M3U + validador HTTP/HLS on-device (sin ffprobe)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCFD6E3),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, TealSecondary.copy(alpha = 0.5f)),
                modifier = Modifier.clickable(onClick = onOpenDirectUrl).testTag("live_open_url_btn"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = TealSecondary, modifier = Modifier.size(14.dp))
                    Text("Pegar .m3u8 directo", style = MaterialTheme.typography.labelLarge, color = TealSecondary)
                }
            }
        }
    }
}

@Composable
private fun IptvChannelCard(
    channel: IptvChannelEntity,
    isSaved: Boolean,
    onPlay: () -> Unit,
    onValidate: () -> Unit,
    onToggleSave: () -> Unit,
) {
    val health = runCatching { ChannelHealth.valueOf(channel.healthStatus) }.getOrDefault(ChannelHealth.UNKNOWN)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("channel_card_${channel.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (!channel.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = TealSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(channel.groupTitle, channel.country).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when (health) {
                    ChannelHealth.ONLINE -> {
                        val badge = buildString {
                            append("OK")
                            if (channel.latencyMs != null) append(" • ${channel.latencyMs}ms")
                            if (!channel.resolution.isNullOrBlank()) append(" • ${channel.resolution}")
                        }
                        StatusPill(
                            text = badge,
                            containerColor = OnlineEmeraldContainer,
                            contentColor = OnlineEmerald,
                            dotColor = OnlineEmerald,
                        )
                    }
                    ChannelHealth.OFFLINE -> {
                        StatusPill(
                            text = channel.statusDetail ?: "Sin respuesta",
                            containerColor = LiveCrimsonContainer,
                            contentColor = Color(0xFFFFB4B4),
                            dotColor = LiveCrimson,
                        )
                    }
                    ChannelHealth.CHECKING -> {
                        StatusPill(
                            text = "Comprobando...",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = AmberPrimary,
                        )
                    }
                    ChannelHealth.UNKNOWN -> {
                        StatusPill(
                            text = "Sin validar",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            IconButton(onClick = onValidate) {
                Icon(
                    imageVector = if (health == ChannelHealth.ONLINE) Icons.Rounded.CheckCircle else Icons.Rounded.NetworkCheck,
                    contentDescription = "Validar stream",
                    tint = if (health == ChannelHealth.ONLINE) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onToggleSave) {
                Icon(
                    imageVector = if (isSaved) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (isSaved) "Quitar favorito" else "Guardar favorito",
                    tint = if (isSaved) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Reproducir ${channel.name}",
                    tint = AmberPrimary,
                )
            }
        }
    }
}
