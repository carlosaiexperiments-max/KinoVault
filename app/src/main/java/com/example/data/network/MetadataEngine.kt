package com.example.data.network

import com.example.data.model.MediaFormat
import com.example.data.model.MetadataSource
import com.example.data.model.MovieDetail
import com.example.data.model.MovieItem
import com.example.data.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 100% on-device, keyless metadata & legal stream resolver engine.
 * - Internet Archive (public domain films + direct MP4 streams)
 * - Cinemeta (keyless IMDb-indexed movie catalog & metadata)
 * - IMDb Suggestion endpoint (keyless JSON-P fallback)
 */
class MetadataEngine(
    private val client: OkHttpClient = HttpClientProvider.apiClient,
) {
    suspend fun fetchArchiveFeatured(category: String = "feature_films", rows: Int = 24): List<MovieItem> =
        withContext(Dispatchers.IO) {
            val baseQuery = when (category) {
                "scifi" -> "mediatype:movies AND format:MPEG4 AND collection:SciFi_Horror"
                "noir" -> "mediatype:movies AND format:MPEG4 AND (collection:film_noir OR subject:\"film noir\")"
                "comedy" -> "mediatype:movies AND format:MPEG4 AND collection:comedy_films"
                "animation" -> "mediatype:movies AND format:MPEG4 AND collection:animationandcartoons"
                "silent" -> "mediatype:movies AND format:MPEG4 AND collection:silent_films"
                else -> "mediatype:movies AND format:MPEG4 AND collection:feature_films"
            }
            searchArchiveInternal(baseQuery, rows = rows, sort = "downloads desc")
        }

    suspend fun searchArchive(query: String, rows: Int = 24): List<MovieItem> =
        withContext(Dispatchers.IO) {
            val sanitized = query.trim().replace("\"", "")
            if (sanitized.isEmpty()) return@withContext fetchArchiveFeatured()
            val q = "mediatype:movies AND format:MPEG4 AND (title:($sanitized) OR subject:($sanitized))"
            searchArchiveInternal(q, rows = rows, sort = "downloads desc")
        }

    private fun searchArchiveInternal(query: String, rows: Int, sort: String): List<MovieItem> {
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val encodedSort = URLEncoder.encode(sort, "UTF-8")
        val url = buildString {
            append("https://archive.org/advancedsearch.php?q=").append(encodedQ)
            append("&fl[]=identifier&fl[]=title&fl[]=year&fl[]=description&fl[]=downloads&fl[]=subject")
            append("&sort[]=").append(encodedSort)
            append("&rows=").append(rows)
            append("&page=1&output=json")
        }

        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Internet Archive HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("Respuesta vacía de Internet Archive")
            val json = JSONObject(body)
            val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
            val results = mutableListOf<MovieItem>()
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val id = doc.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                val title = extractString(doc, "title").ifBlank { id }
                val year = extractString(doc, "year").take(4)
                val desc = extractString(doc, "description").replace(Regex("<[^>]+>"), "").trim()
                val downloads = doc.optInt("downloads", 0)
                val tags = extractStringList(doc, "subject").take(3)
                results.add(
                    MovieItem(
                        id = "ia:$id",
                        title = title,
                        year = year,
                        posterUrl = "https://archive.org/services/img/$id",
                        backdropUrl = "https://archive.org/services/img/$id",
                        overview = desc.ifBlank { "Película de dominio público disponible para reproducción directa y descarga offline." },
                        rating = null,
                        source = MetadataSource.ARCHIVE_ORG,
                        hasDirectStream = true,
                        tags = tags,
                        downloadsCount = if (downloads > 0) downloads else null,
                    )
                )
            }
            return results
        }
    }

    suspend fun fetchArchiveDetail(item: MovieItem): MovieDetail = withContext(Dispatchers.IO) {
        val identifier = item.id.removePrefix("ia:")
        val url = "https://archive.org/metadata/${URLEncoder.encode(identifier, "UTF-8")}"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Error obteniendo streams (HTTP ${resp.code})")
            val body = resp.body?.string() ?: error("Metadata vacía")
            val root = JSONObject(body)
            val meta = root.optJSONObject("metadata") ?: JSONObject()
            val files = root.optJSONArray("files") ?: JSONArray()

            val streams = mutableListOf<StreamSource>()
            for (i in 0 until files.length()) {
                val file = files.optJSONObject(i) ?: continue
                val name = file.optString("name")
                val formatStr = file.optString("format")
                val lowerName = name.lowercase()
                val isMp4 = lowerName.endsWith(".mp4") && !lowerName.contains("_sample")
                if (!isMp4) continue

                val size = file.optString("size").toLongOrNull()
                val width = file.optString("width")
                val height = file.optString("height")
                val res = if (width.isNotBlank() && height.isNotBlank()) "${width}x${height}" else null
                val cleanLabel = when {
                    formatStr.contains("h.264", true) -> "H.264 MP4"
                    formatStr.contains("512Kb", true) -> "MP4 Ligero (512Kb)"
                    formatStr.contains("MPEG4", true) -> "MPEG4"
                    else -> name.substringAfterLast('/').take(28)
                }
                val encodedPath = name.split("/").joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                val streamUrl = "https://archive.org/download/$identifier/$encodedPath"
                streams.add(
                    StreamSource(
                        id = "$identifier:$name",
                        label = cleanLabel,
                        url = streamUrl,
                        format = MediaFormat.MP4,
                        sizeBytes = size,
                        resolution = res,
                        originLabel = "Internet Archive",
                    )
                )
            }

            // Sort preferring H.264 / reasonable HD size first
            val sortedStreams = streams.sortedWith(
                compareByDescending<StreamSource> { it.label.contains("H.264", true) }
                    .thenByDescending { it.resolution?.substringBefore('x')?.toIntOrNull() ?: 0 }
                    .thenBy { it.sizeBytes ?: Long.MAX_VALUE }
            ).take(6)

            val creator = extractStringList(meta, "creator")
            val runtime = extractString(meta, "runtime").ifBlank { null }
            val license = extractString(meta, "licenseurl").ifBlank {
                extractString(meta, "rights").ifBlank { "Dominio público / Internet Archive" }
            }
            val overview = extractString(meta, "description")
                .replace(Regex("<[^>]+>"), "")
                .trim()
                .ifBlank { item.overview }

            MovieDetail(
                item = item.copy(
                    title = extractString(meta, "title").ifBlank { item.title },
                    year = extractString(meta, "year").ifBlank { item.year }.take(4),
                    overview = overview,
                    hasDirectStream = sortedStreams.isNotEmpty(),
                ),
                directors = creator,
                runtime = runtime,
                licenseInfo = license,
                streams = sortedStreams,
                isPlayableDirectly = sortedStreams.isNotEmpty(),
            )
        }
    }

    suspend fun fetchCinemetaCatalog(): List<MovieItem> = withContext(Dispatchers.IO) {
        val url = "https://v3-cinemeta.strem.io/catalog/movie/top.json"
        parseCinemetaCatalog(url)
    }

    suspend fun searchCinemeta(query: String): List<MovieItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext fetchCinemetaCatalog()
        val encoded = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
        val url = "https://v3-cinemeta.strem.io/catalog/movie/top/search=$encoded.json"
        val items = runCatching { parseCinemetaCatalog(url) }.getOrDefault(emptyList())
        if (items.isNotEmpty()) return@withContext items
        // Fallback to IMDb keyless suggestion API
        searchImdbSuggestions(q)
    }

    private fun parseCinemetaCatalog(url: String): List<MovieItem> {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Cinemeta HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("Respuesta vacía de Cinemeta")
            val metas = JSONObject(body).optJSONArray("metas") ?: JSONArray()
            val results = mutableListOf<MovieItem>()
            for (i in 0 until metas.length()) {
                val obj = metas.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString("name").ifBlank { continue }
                val year = obj.optString("year").ifBlank { obj.optString("releaseInfo") }.take(4)
                val poster = obj.optString("poster").takeIf { it.startsWith("http") }
                val background = obj.optString("background").takeIf { it.startsWith("http") }
                val desc = obj.optString("description")
                val rating = obj.optString("imdbRating").takeIf { it.isNotBlank() }
                val genres = extractStringList(obj, "genres").take(3)
                results.add(
                    MovieItem(
                        id = "cm:$id",
                        title = name,
                        year = year,
                        posterUrl = poster,
                        backdropUrl = background ?: poster,
                        overview = desc,
                        rating = rating,
                        source = MetadataSource.CINEMETA,
                        hasDirectStream = false,
                        imdbId = id,
                        tags = genres,
                    )
                )
            }
            return results
        }
    }

    suspend fun fetchCinemetaDetail(item: MovieItem): MovieDetail = withContext(Dispatchers.IO) {
        val imdbId = item.imdbId ?: item.id.removePrefix("cm:").removePrefix("imdb:")
        val url = "https://v3-cinemeta.strem.io/meta/movie/$imdbId.json"
        val req = Request.Builder().url(url).get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Cinemeta meta HTTP ${resp.code}")
                val meta = JSONObject(resp.body?.string() ?: "{}").optJSONObject("meta")
                    ?: return@runCatching MovieDetail(item = item)
                val cast = extractStringList(meta, "cast").take(8)
                val directors = extractStringList(meta, "director").take(3)
                val runtime = meta.optString("runtime").takeIf { it.isNotBlank() }
                val overview = meta.optString("description").ifBlank { item.overview }
                val rating = meta.optString("imdbRating").ifBlank { item.rating ?: "" }.ifBlank { null }
                val bg = meta.optString("background").takeIf { it.startsWith("http") } ?: item.backdropUrl
                MovieDetail(
                    item = item.copy(
                        overview = overview,
                        rating = rating,
                        backdropUrl = bg,
                        year = meta.optString("year").ifBlank { item.year }.take(4),
                        tags = extractStringList(meta, "genres").take(4).ifEmpty { item.tags },
                    ),
                    directors = directors,
                    cast = cast,
                    runtime = runtime,
                    licenseInfo = "Solo metadatos (Cinemeta / IMDb keyless). Sin fuente de video directa.",
                    streams = emptyList(),
                    isPlayableDirectly = false,
                )
            }
        }.getOrElse {
            MovieDetail(
                item = item,
                licenseInfo = "Solo metadatos keyless. Usa «Buscar en Internet Archive» o añade una URL directa.",
            )
        }
    }

    suspend fun searchImdbSuggestions(query: String): List<MovieItem> = withContext(Dispatchers.IO) {
        val clean = query.trim().lowercase().replace(Regex("\\s+"), "_")
        if (clean.isEmpty()) return@withContext emptyList()
        val firstChar = clean.firstOrNull()?.let { if (it.isLetter()) it else '_' } ?: '_'
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://v3.sg.media-imdb.com/suggestion/$firstChar/$encoded.json"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val raw = resp.body?.string() ?: return@use emptyList()
            val jsonText = if (raw.trimStart().startsWith("{")) {
                raw
            } else {
                Regex("^[^(]*\\(([\\s\\S]*)\\)[^)]*$").find(raw)?.groupValues?.getOrNull(1) ?: return@use emptyList()
            }
            val arr = JSONObject(jsonText).optJSONArray("d") ?: return@use emptyList()
            val list = mutableListOf<MovieItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (!id.startsWith("tt")) continue
                val qid = o.optString("qid")
                if (qid.isNotBlank() && qid != "movie" && qid != "tvMovie" && qid != "feature") continue
                val imgObj = o.optJSONObject("i")
                val poster = imgObj?.optString("imageUrl")?.takeIf { it.startsWith("http") }
                list.add(
                    MovieItem(
                        id = "imdb:$id",
                        title = o.optString("l"),
                        year = o.optInt("y", 0).takeIf { it > 0 }?.toString() ?: "",
                        posterUrl = poster,
                        backdropUrl = poster,
                        overview = o.optString("s").takeIf { it.isNotBlank() }?.let { "Reparto: $it" } ?: "",
                        source = MetadataSource.IMDB_SUGGEST,
                        hasDirectStream = false,
                        imdbId = id,
                        tags = listOfNotNull(qid.takeIf { it.isNotBlank() }),
                    )
                )
            }
            list
        }
    }

    private fun extractString(obj: JSONObject, key: String): String {
        val value = obj.opt(key) ?: return ""
        return when (value) {
            is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).takeIf(String::isNotBlank) }.joinToString(", ")
            is String -> value
            else -> value.toString()
        }
    }

    private fun extractStringList(obj: JSONObject, key: String): List<String> {
        val value = obj.opt(key) ?: return emptyList()
        return when (value) {
            is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
            is String -> if (value.isBlank()) emptyList() else value.split(",").map { it.trim() }.filter { it.isNotBlank() }
            else -> emptyList()
        }
    }
}
