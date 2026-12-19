package com.example.data.repository

import com.example.data.download.VideoDownloader
import com.example.data.local.DownloadEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.IptvChannelEntity
import com.example.data.local.IptvPlaylistEntity
import com.example.data.local.KinoDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.WatchlistEntity
import com.example.data.model.ChannelHealth
import com.example.data.model.MediaFormat
import com.example.data.model.MetadataSource
import com.example.data.model.MovieDetail
import com.example.data.model.MovieItem
import com.example.data.model.PlaybackRequest
import com.example.data.network.M3uParserAndValidator
import com.example.data.network.MetadataEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

class KinoRepository(
    private val db: KinoDatabase,
    val prefs: PreferencesRepository,
    val downloader: VideoDownloader,
    private val metadataEngine: MetadataEngine = MetadataEngine(),
) {
    val watchlist: Flow<List<WatchlistEntity>> = db.watchlistDao().observeAll()
    val history: Flow<List<HistoryEntity>> = db.historyDao().observeRecent()
    val playlists: Flow<List<IptvPlaylistEntity>> = db.iptvDao().observePlaylists()
    val channels: Flow<List<IptvChannelEntity>> = db.iptvDao().observeAllChannels()
    val downloads: Flow<List<DownloadEntity>> = db.downloadDao().observeAll()

    fun observeIsSaved(id: String): Flow<Boolean> = db.watchlistDao().observeIsSaved(id)

    suspend fun ensureDefaultPlaylists() = withContext(Dispatchers.IO) {
        val existing = db.iptvDao().getAllPlaylists()
        if (existing.isEmpty()) {
            val defaults = listOf(
                IptvPlaylistEntity(
                    id = "iptv_org_sports",
                    name = "iptv-org • Deportes",
                    url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
                    isDefault = true,
                    isEnabled = true,
                ),
                IptvPlaylistEntity(
                    id = "free_tv_global",
                    name = "Free-TV • Abiertos",
                    url = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",
                    isDefault = true,
                    isEnabled = true,
                ),
            )
            defaults.forEach { db.iptvDao().upsertPlaylist(it) }
        }
    }

    suspend fun fetchArchiveMovies(category: String = "feature_films"): List<MovieItem> =
        metadataEngine.fetchArchiveFeatured(category)

    suspend fun searchArchiveMovies(query: String): List<MovieItem> =
        metadataEngine.searchArchive(query)

    suspend fun fetchCinemetaCatalog(): List<MovieItem> =
        metadataEngine.fetchCinemetaCatalog()

    suspend fun searchCinemetaMovies(query: String): List<MovieItem> =
        metadataEngine.searchCinemeta(query)

    suspend fun fetchMovieDetail(item: MovieItem): MovieDetail = when (item.source) {
        MetadataSource.ARCHIVE_ORG -> metadataEngine.fetchArchiveDetail(item)
        MetadataSource.CINEMETA, MetadataSource.IMDB_SUGGEST -> metadataEngine.fetchCinemetaDetail(item)
        MetadataSource.CUSTOM_URL -> MovieDetail(item = item)
    }

    suspend fun syncPlaylist(playlist: IptvPlaylistEntity): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = M3uParserAndValidator.fetchAndParsePlaylist(playlist.url, maxChannels = 300)
            val entities = parsed.map { ch ->
                IptvChannelEntity(
                    id = hashId("${playlist.id}:${ch.streamUrl}"),
                    playlistId = playlist.id,
                    name = ch.name,
                    streamUrl = ch.streamUrl,
                    logoUrl = ch.logoUrl,
                    groupTitle = ch.groupTitle,
                    country = ch.country,
                )
            }
            db.iptvDao().deleteChannelsForPlaylist(playlist.id)
            db.iptvDao().insertChannels(entities)
            db.iptvDao().upsertPlaylist(
                playlist.copy(
                    channelCount = entities.size,
                    lastSyncedAt = System.currentTimeMillis(),
                    lastError = null,
                )
            )
            entities.size
        }.onFailure { err ->
            db.iptvDao().upsertPlaylist(
                playlist.copy(lastError = err.localizedMessage ?: "Error al sincronizar")
            )
        }
    }

    suspend fun addCustomPlaylist(name: String, url: String): Result<Int> {
        val trimmedUrl = url.trim()
        val playlist = IptvPlaylistEntity(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "Lista IPTV" },
            url = trimmedUrl,
            isDefault = false,
            isEnabled = true,
        )
        db.iptvDao().upsertPlaylist(playlist)
        return syncPlaylist(playlist)
    }

    suspend fun deletePlaylist(playlist: IptvPlaylistEntity) = withContext(Dispatchers.IO) {
        db.iptvDao().deleteChannelsForPlaylist(playlist.id)
        db.iptvDao().deletePlaylist(playlist.id)
    }

    suspend fun validateChannel(channel: IptvChannelEntity): Boolean {
        db.iptvDao().updateChannelHealth(
            id = channel.id,
            status = ChannelHealth.CHECKING.name,
            latencyMs = null,
            resolution = null,
            detail = "Comprobando...",
            checkedAt = System.currentTimeMillis(),
        )
        val result = M3uParserAndValidator.validateStream(channel.streamUrl)
        db.iptvDao().updateChannelHealth(
            id = channel.id,
            status = if (result.online) ChannelHealth.ONLINE.name else ChannelHealth.OFFLINE.name,
            latencyMs = result.latencyMs,
            resolution = result.resolution,
            detail = result.detail,
            checkedAt = System.currentTimeMillis(),
        )
        return result.online
    }

    suspend fun validateChannelsBatch(channels: List<IptvChannelEntity>, concurrency: Int = 5) =
        coroutineScope {
            val sem = Semaphore(concurrency)
            channels.take(24).map { channel ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        validateChannel(channel)
                    }
                }
            }.awaitAll()
        }

    suspend fun resetChannelHealthStatuses() {
        db.iptvDao().resetAllHealthStatuses()
    }

    suspend fun setWatchlistSaved(
        id: String,
        save: Boolean,
        title: String,
        subtitle: String,
        itemType: String,
        source: String,
        posterUrl: String?,
        streamUrl: String?,
        mediaFormat: String,
    ) {
        if (save) {
            db.watchlistDao().upsert(
                WatchlistEntity(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    itemType = itemType,
                    source = source,
                    posterUrl = posterUrl,
                    streamUrl = streamUrl,
                    mediaFormat = mediaFormat,
                )
            )
        } else {
            db.watchlistDao().deleteById(id)
        }
    }

    suspend fun removeWatchlistItem(id: String) = db.watchlistDao().deleteById(id)

    suspend fun recordPlayback(request: PlaybackRequest) {
        db.historyDao().upsert(
            HistoryEntity(
                id = hashId(request.streamUrl),
                title = request.title,
                subtitle = request.subtitle.ifBlank { request.originLabel },
                itemType = if (request.isLive) "CHANNEL" else "MOVIE",
                posterUrl = request.posterUrl,
                streamUrl = request.streamUrl,
                mediaFormat = request.format.name,
                isLive = request.isLive,
                playedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearHistory() = db.historyDao().clearAll()

    fun startDownload(title: String, url: String, format: MediaFormat, posterUrl: String?): String =
        downloader.enqueueDownload(title, url, format, posterUrl)

    fun cancelDownload(id: String) = downloader.cancelDownload(id)

    suspend fun deleteDownload(entity: DownloadEntity) = downloader.deleteDownload(entity)

    fun getUsedStorageBytes(): Long = downloader.getUsedStorageBytes()

    private fun hashId(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
