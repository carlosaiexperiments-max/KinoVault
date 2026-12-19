package com.example.data.model

enum class MediaFormat(val label: String) {
    MP4("MP4"),
    HLS("HLS / M3U8"),
    LOCAL_MP4("Offline MP4"),
    LOCAL_HLS("Offline HLS"),
    UNKNOWN("Stream"),
}

enum class MetadataSource(val label: String) {
    ARCHIVE_ORG("Internet Archive"),
    CINEMETA("Cinemeta"),
    IMDB_SUGGEST("IMDb Suggest"),
    CUSTOM_URL("URL Directa"),
}

enum class ChannelHealth {
    UNKNOWN,
    CHECKING,
    ONLINE,
    OFFLINE,
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class MovieItem(
    val id: String,
    val title: String,
    val year: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String = "",
    val rating: String? = null,
    val source: MetadataSource,
    val hasDirectStream: Boolean = false,
    val imdbId: String? = null,
    val tags: List<String> = emptyList(),
    val downloadsCount: Int? = null,
)

data class StreamSource(
    val id: String,
    val label: String,
    val url: String,
    val format: MediaFormat,
    val sizeBytes: Long? = null,
    val resolution: String? = null,
    val originLabel: String,
    val headers: Map<String, String> = emptyMap(),
)

data class MovieDetail(
    val item: MovieItem,
    val directors: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val runtime: String? = null,
    val licenseInfo: String? = null,
    val streams: List<StreamSource> = emptyList(),
    val isPlayableDirectly: Boolean = streams.isNotEmpty(),
)

data class PlaybackRequest(
    val mediaId: String,
    val title: String,
    val subtitle: String = "",
    val streamUrl: String,
    val format: MediaFormat,
    val isLive: Boolean = false,
    val posterUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val canDownload: Boolean = !isLive && !format.name.startsWith("LOCAL"),
    val originLabel: String = "",
)

data class ValidationResult(
    val online: Boolean,
    val statusCode: Int?,
    val latencyMs: Long,
    val isHlsManifest: Boolean = false,
    val resolution: String? = null,
    val bandwidthKbps: Int? = null,
    val isVod: Boolean = false,
    val detail: String = "",
)

data class ParsedM3uChannel(
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "General",
    val country: String? = null,
    val tvgId: String? = null,
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unitIdx = 0
    while (value >= 1024.0 && unitIdx < units.lastIndex) {
        value /= 1024.0
        unitIdx++
    }
    return if (unitIdx == 0) "${bytes} B" else String.format(java.util.Locale.US, "%.1f %s", value, units[unitIdx])
}

fun inferMediaFormat(url: String, isLocal: Boolean = false): MediaFormat {
    val clean = url.substringBefore('?').lowercase()
    return when {
        clean.endsWith(".m3u8") || clean.endsWith(".m3u") ->
            if (isLocal) MediaFormat.LOCAL_HLS else MediaFormat.HLS
        clean.endsWith(".mp4") || clean.endsWith(".m4v") || clean.endsWith(".webm") || clean.endsWith(".mkv") ->
            if (isLocal) MediaFormat.LOCAL_MP4 else MediaFormat.MP4
        url.contains("m3u8", ignoreCase = true) ->
            if (isLocal) MediaFormat.LOCAL_HLS else MediaFormat.HLS
        else -> if (isLocal) MediaFormat.LOCAL_MP4 else MediaFormat.UNKNOWN
    }
}
