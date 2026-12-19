package com.example.data.network

import com.example.data.model.ParsedM3uChannel
import com.example.data.model.ValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Lightweight 100% on-device M3U/M3U8 playlist parser and HTTP/HLS health validator.
 * Replaces heavy ffprobe binaries with targeted HTTP HEAD + ranged GET manifest inspection.
 */
object M3uParserAndValidator {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")
    private val resRegex = Regex("""RESOLUTION=(\d+x\d+)""", RegexOption.IGNORE_CASE)
    private val bwRegex = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)

    fun parseM3u(content: String, maxChannels: Int = 350): List<ParsedM3uChannel> {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val channels = mutableListOf<ParsedM3uChannel>()
        var currentMeta: String? = null

        for (line in lines) {
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    currentMeta = line
                }
                line.startsWith("#") -> {
                    // Ignore other tags (#EXTM3U, #EXTVLCOPT, etc.)
                }
                line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) -> {
                    val meta = currentMeta
                    currentMeta = null
                    if (meta == null) {
                        val guessedName = line.substringAfterLast('/').substringBefore('?').ifBlank { "Stream" }
                        channels.add(ParsedM3uChannel(name = guessedName, streamUrl = line))
                    } else {
                        val attrs = mutableMapOf<String, String>()
                        attrRegex.findAll(meta).forEach { m ->
                            attrs[m.groupValues[1].lowercase()] = m.groupValues[2]
                        }
                        val displayName = meta.substringAfterLast(',').trim()
                            .ifBlank { attrs["tvg-name"].orEmpty() }
                            .ifBlank { "Canal" }
                        val group = attrs["group-title"].orEmpty().ifBlank { "Deportes / General" }
                        val logo = attrs["tvg-logo"]?.takeIf { it.startsWith("http") }
                        val country = attrs["tvg-country"]?.takeIf { it.isNotBlank() }
                        val tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
                        channels.add(
                            ParsedM3uChannel(
                                name = displayName,
                                streamUrl = line,
                                logoUrl = logo,
                                groupTitle = group,
                                country = country,
                                tvgId = tvgId,
                            )
                        )
                    }
                    if (channels.size >= maxChannels) break
                }
            }
        }
        return channels
    }

    suspend fun fetchAndParsePlaylist(
        url: String,
        client: OkHttpClient = HttpClientProvider.apiClient,
        maxChannels: Int = 350,
    ): List<ParsedM3uChannel> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code} al descargar la lista")
            }
            val body = resp.body?.string().orEmpty()
            if (!body.contains("#EXTM3U", ignoreCase = true) && !body.contains("#EXTINF", ignoreCase = true)) {
                throw IOException("El archivo descargado no parece una lista M3U válida")
            }
            parseM3u(body, maxChannels = maxChannels)
        }
    }

    suspend fun validateStream(
        url: String,
        probeClient: OkHttpClient = HttpClientProvider.probeClient,
    ): ValidationResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            // Use ranged GET first for HLS manifests so we can inspect #EXTM3U and RESOLUTION in one round-trip.
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-16383")
                .get()
                .build()

            probeClient.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                val code = resp.code
                val contentType = resp.header("Content-Type").orEmpty().lowercase()

                if (code !in 200..299 && code != 302 && code != 301) {
                    return@withContext ValidationResult(
                        online = false,
                        statusCode = code,
                        latencyMs = latency,
                        detail = "HTTP $code",
                    )
                }

                val isLikelyTextPlaylist = url.contains(".m3u8", true) ||
                    contentType.contains("mpegurl") ||
                    contentType.contains("text")

                if (isLikelyTextPlaylist) {
                    val sampleBytes = resp.body?.source()?.let { src ->
                        src.request(16_384)
                        val count = minOf(src.buffer.size, 16_384L)
                        src.buffer.readUtf8(count)
                    }.orEmpty()

                    val isHls = sampleBytes.contains("#EXTM3U", ignoreCase = true)
                    val maxRes = resRegex.findAll(sampleBytes)
                        .map { it.groupValues[1] }
                        .maxByOrNull { res ->
                            res.substringBefore('x').toIntOrNull() ?: 0
                        }
                    val maxBwKbps = bwRegex.findAll(sampleBytes)
                        .mapNotNull { it.groupValues[1].toLongOrNull() }
                        .maxOrNull()
                        ?.div(1000L)
                        ?.toInt()
                    val isVod = sampleBytes.contains("#EXT-X-ENDLIST", ignoreCase = true) ||
                        sampleBytes.contains("#EXT-X-PLAYLIST-TYPE:VOD", ignoreCase = true)

                    return@withContext ValidationResult(
                        online = isHls || code in 200..299,
                        statusCode = code,
                        latencyMs = latency,
                        isHlsManifest = isHls,
                        resolution = maxRes,
                        bandwidthKbps = maxBwKbps,
                        isVod = isVod,
                        detail = buildString {
                            append(if (isHls) "HLS OK" else "HTTP $code")
                            if (maxRes != null) append(" • $maxRes")
                            else if (maxBwKbps != null) append(" • ${maxBwKbps}kbps")
                        },
                    )
                }

                ValidationResult(
                    online = true,
                    statusCode = code,
                    latencyMs = latency,
                    isHlsManifest = false,
                    detail = if (contentType.contains("video")) "Video HTTP $code" else "HTTP $code",
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            ValidationResult(
                online = false,
                statusCode = null,
                latencyMs = latency,
                detail = e.localizedMessage?.take(36) ?: "Sin respuesta",
            )
        }
    }
}
