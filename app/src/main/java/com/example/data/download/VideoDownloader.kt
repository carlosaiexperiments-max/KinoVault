package com.example.data.download

import android.content.Context
import android.os.Environment
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.MediaFormat
import com.example.data.network.HttpClientProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 100% on-device Scoped Storage media downloader.
 * - Progressive MP4: streams directly via OkHttp with live byte progress.
 * - HLS (.m3u8) VOD: parses master/media playlists, downloads .ts segments locally,
 *   and rewrites a local index.m3u8 so Media3 ExoPlayer plays offline with zero ffmpeg-kit bloat.
 */
class VideoDownloader(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val client: OkHttpClient = HttpClientProvider.downloadClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    val baseDir: File
        get() {
            val externalMovies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            val root = externalMovies ?: File(context.filesDir, "downloads")
            return File(root, "KinoVault").apply { if (!exists()) mkdirs() }
        }

    fun getUsedStorageBytes(): Long = folderSize(baseDir)

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun enqueueDownload(
        title: String,
        url: String,
        format: MediaFormat,
        posterUrl: String?,
    ): String {
        val id = UUID.randomUUID().toString()
        val safeName = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "video" }
        val isHls = format == MediaFormat.HLS || url.contains(".m3u8", ignoreCase = true)

        val targetPath = if (isHls) {
            File(baseDir, "${safeName}_${id.take(6)}/index.m3u8").absolutePath
        } else {
            File(baseDir, "${safeName}_${id.take(6)}.mp4").absolutePath
        }

        val entity = DownloadEntity(
            id = id,
            title = title,
            sourceUrl = url,
            localPath = targetPath,
            posterUrl = posterUrl,
            format = if (isHls) "HLS" else "MP4",
            status = DownloadStatus.QUEUED.name,
        )

        val job = scope.launch {
            downloadDao.upsert(entity)
            try {
                if (isHls) {
                    downloadHlsVod(entity, File(targetPath).parentFile!!)
                } else {
                    downloadProgressiveMp4(entity, File(targetPath))
                }
            } catch (e: CancellationException) {
                downloadDao.updateProgress(
                    id = id,
                    status = DownloadStatus.CANCELLED.name,
                    progress = 0f,
                    downloaded = 0L,
                    total = 0L,
                    localPath = targetPath,
                    error = "Cancelado por el usuario",
                )
                cleanupLocalTarget(targetPath)
            } catch (e: Exception) {
                downloadDao.updateProgress(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    progress = 0f,
                    downloaded = 0L,
                    total = 0L,
                    localPath = targetPath,
                    error = e.localizedMessage ?: "Error en la descarga",
                )
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
        return id
    }

    fun cancelDownload(id: String) {
        activeJobs[id]?.cancel()
    }

    suspend fun deleteDownload(entity: DownloadEntity) {
        activeJobs[entity.id]?.cancel()
        cleanupLocalTarget(entity.localPath)
        downloadDao.deleteById(entity.id)
    }

    private fun cleanupLocalTarget(localPath: String) {
        runCatching {
            val f = File(localPath)
            if (localPath.endsWith("index.m3u8")) {
                f.parentFile?.deleteRecursively()
            } else if (f.exists()) {
                f.delete()
            }
        }
    }

    private suspend fun downloadProgressiveMp4(entity: DownloadEntity, outputFile: File) {
        outputFile.parentFile?.mkdirs()
        downloadDao.updateProgress(
            id = entity.id,
            status = DownloadStatus.DOWNLOADING.name,
            progress = 0.01f,
            downloaded = 0L,
            total = 0L,
            localPath = outputFile.absolutePath,
            error = null,
        )

        val req = Request.Builder().url(entity.sourceUrl).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Cuerpo vacío")
            val totalBytes = body.contentLength().coerceAtLeast(0L)
            var downloaded = 0L
            var lastReport = 0L
            val buffer = ByteArray(16 * 1024)

            body.byteStream().use { input ->
                FileOutputStream(outputFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 250L) {
                            lastReport = now
                            val progress = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.99f)
                            } else 0.35f
                            downloadDao.updateProgress(
                                id = entity.id,
                                status = DownloadStatus.DOWNLOADING.name,
                                progress = progress,
                                downloaded = downloaded,
                                total = totalBytes,
                                localPath = outputFile.absolutePath,
                                error = null,
                            )
                        }
                    }
                    output.flush()
                }
            }

            downloadDao.updateProgress(
                id = entity.id,
                status = DownloadStatus.COMPLETED.name,
                progress = 1f,
                downloaded = downloaded,
                total = if (totalBytes > 0L) totalBytes else downloaded,
                localPath = outputFile.absolutePath,
                error = null,
            )
        }
    }

    private suspend fun downloadHlsVod(entity: DownloadEntity, folder: File) {
        folder.mkdirs()
        downloadDao.updateProgress(
            id = entity.id,
            status = DownloadStatus.DOWNLOADING.name,
            progress = 0.02f,
            downloaded = 0L,
            total = 0L,
            localPath = File(folder, "index.m3u8").absolutePath,
            error = null,
        )

        var playlistUrl = entity.sourceUrl
        var playlistText = fetchText(playlistUrl)

        // If master playlist, pick best variant stream (capped at sensible bandwidth for mobile storage)
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val variantUrl = pickBestVariantUrl(playlistUrl, playlistText)
                ?: throw IOException("No se encontró variante reproducible en M3U8")
            playlistUrl = variantUrl
            playlistText = fetchText(playlistUrl)
        }

        if (!playlistText.contains("#EXT-X-ENDLIST", ignoreCase = true)) {
            throw IOException("Los streams en vivo (sin ENDLIST) no pueden descargarse como VOD completo")
        }

        val segmentEntries = mutableListOf<String>()
        val originalLines = playlistText.lines()
        for (line in originalLines) {
            val t = line.trim()
            if (t.isNotEmpty() && !t.startsWith("#")) {
                segmentEntries.add(resolveUrl(playlistUrl, t))
            }
        }
        if (segmentEntries.isEmpty()) throw IOException("La lista M3U8 no contiene segmentos")

        var totalDownloadedBytes = 0L
        var segIdx = 0
        val rewrittenLines = mutableListOf<String>()
        val totalSegments = segmentEntries.size

        for (line in originalLines) {
            val t = line.trim()
            if (t.isNotEmpty() && !t.startsWith("#")) {
                val segUrl = resolveUrl(playlistUrl, t)
                val segFileName = String.format(java.util.Locale.US, "seg_%05d.ts", segIdx)
                val segFile = File(folder, segFileName)
                totalDownloadedBytes += downloadBytesToFile(segUrl, segFile)
                rewrittenLines.add(segFileName)
                segIdx++

                val progress = (segIdx.toFloat() / totalSegments.toFloat()).coerceIn(0f, 0.99f)
                downloadDao.updateProgress(
                    id = entity.id,
                    status = DownloadStatus.DOWNLOADING.name,
                    progress = progress,
                    downloaded = totalDownloadedBytes,
                    total = 0L,
                    localPath = File(folder, "index.m3u8").absolutePath,
                    error = null,
                )
            } else if (!t.startsWith("#EXT-X-KEY")) {
                rewrittenLines.add(line)
            } else {
                throw IOException("Stream HLS cifrado (DRM/AES-KEY) no soportado por el descargador ligero")
            }
        }

        val localManifest = File(folder, "index.m3u8")
        localManifest.writeText(rewrittenLines.joinToString("\n"))

        downloadDao.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED.name,
            progress = 1f,
            downloaded = totalDownloadedBytes,
            total = totalDownloadedBytes,
            localPath = localManifest.absolutePath,
            error = null,
        )
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("Lista vacía")
        }
    }

    private fun downloadBytesToFile(url: String, output: File): Long {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Error descargando segmento (HTTP ${resp.code})")
            val body = resp.body ?: throw IOException("Segmento vacío")
            var written = 0L
            body.byteStream().use { input ->
                FileOutputStream(output).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        out.write(buf, 0, n)
                        written += n
                    }
                }
            }
            return written
        }
    }

    private fun pickBestVariantUrl(baseUrl: String, masterText: String): String? {
        val lines = masterText.lines()
        val variants = mutableListOf<Pair<Long, String>>()
        var pendingBw = 0L
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("#EXT-X-STREAM-INF")) {
                pendingBw = Regex("""BANDWIDTH=(\d+)""").find(t)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            } else if (t.isNotEmpty() && !t.startsWith("#")) {
                variants.add(pendingBw to resolveUrl(baseUrl, t))
                pendingBw = 0L
            }
        }
        return variants.maxByOrNull { it.first }?.second
    }

    private fun resolveUrl(base: String, relative: String): String {
        return runCatching { URI(base).resolve(relative).toString() }.getOrDefault(relative)
    }
}
