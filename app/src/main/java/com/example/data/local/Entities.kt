package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val itemType: String, // "MOVIE" or "CHANNEL"
    val source: String,
    val posterUrl: String?,
    val streamUrl: String?,
    val mediaFormat: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "watch_history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val itemType: String,
    val posterUrl: String?,
    val streamUrl: String,
    val mediaFormat: String,
    val isLive: Boolean,
    val playedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "iptv_playlists")
data class IptvPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val isDefault: Boolean = false,
    val isEnabled: Boolean = true,
    val channelCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null,
)

@Entity(
    tableName = "iptv_channels",
    indices = [Index("playlistId"), Index("groupTitle")],
)
data class IptvChannelEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val groupTitle: String,
    val country: String?,
    val healthStatus: String = "UNKNOWN", // UNKNOWN, CHECKING, ONLINE, OFFLINE
    val latencyMs: Long? = null,
    val resolution: String? = null,
    val statusDetail: String? = null,
    val lastCheckedAt: Long = 0L,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceUrl: String,
    val localPath: String,
    val posterUrl: String?,
    val format: String, // MP4 or HLS
    val status: String, // QUEUED, DOWNLOADING, COMPLETED, FAILED, CANCELLED
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
