package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE id = :id)")
    fun observeIsSaved(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY playedAt DESC LIMIT 40")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HistoryEntity)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Dao
interface IptvDao {
    @Query("SELECT * FROM iptv_playlists ORDER BY isDefault DESC, name ASC")
    fun observePlaylists(): Flow<List<IptvPlaylistEntity>>

    @Query("SELECT * FROM iptv_playlists")
    suspend fun getAllPlaylists(): List<IptvPlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: IptvPlaylistEntity)

    @Query("DELETE FROM iptv_playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("SELECT * FROM iptv_channels ORDER BY CASE healthStatus WHEN 'ONLINE' THEN 0 WHEN 'CHECKING' THEN 1 WHEN 'UNKNOWN' THEN 2 ELSE 3 END, name ASC")
    fun observeAllChannels(): Flow<List<IptvChannelEntity>>

    @Query("SELECT * FROM iptv_channels WHERE playlistId = :playlistId")
    suspend fun getChannelsByPlaylist(playlistId: String): List<IptvChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<IptvChannelEntity>)

    @Query("DELETE FROM iptv_channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: String)

    @Query(
        "UPDATE iptv_channels SET healthStatus = :status, latencyMs = :latencyMs, " +
            "resolution = :resolution, statusDetail = :detail, lastCheckedAt = :checkedAt WHERE id = :id"
    )
    suspend fun updateChannelHealth(
        id: String,
        status: String,
        latencyMs: Long?,
        resolution: String?,
        detail: String?,
        checkedAt: Long,
    )

    @Query("UPDATE iptv_channels SET healthStatus = 'UNKNOWN', latencyMs = NULL, resolution = NULL, statusDetail = NULL")
    suspend fun resetAllHealthStatuses()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, progress = :progress, downloadedBytes = :downloaded, " +
            "totalBytes = :total, localPath = :localPath, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Float,
        downloaded: Long,
        total: Long,
        localPath: String,
        error: String?,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}
