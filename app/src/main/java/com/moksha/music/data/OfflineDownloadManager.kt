package com.moksha.music.data

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Downloads remote tracks (e.g., from Cloudflare R2) into app-specific Music storage
 * so they can be played with zero internet connection.
 */
class OfflineDownloadManager(
    context: Context,
    private val httpClient: OkHttpClient
) {
    private val offlineDir: File = (
        context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.let { File(it, "MokshaOffline") }
            ?: File(context.filesDir, "offline_tracks")
        ).apply { mkdirs() }

    private val legacyDir = File(context.filesDir, "offline_tracks")

    fun getStoragePath(): String = offlineDir.absolutePath

    private fun fileFor(trackId: String): File {
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val newFile = File(offlineDir, "$safeName.mp3")
        if (newFile.exists()) return newFile
        val oldFile = File(legacyDir, "$safeName.audio")
        return if (oldFile.exists()) oldFile else newFile
    }

    fun isDownloaded(trackId: String): Boolean {
        val f = fileFor(trackId)
        return f.exists() && f.length() > 0L
    }

    fun getLocalUriIfDownloaded(trackId: String): String? {
        val f = fileFor(trackId)
        return if (f.exists() && f.length() > 0L) f.toURI().toString() else null
    }

    fun getDownloadedTrackIds(): Set<String> {
        // Maps sanitized filenames back by matching against known track IDs when queried,
        // or returning raw keys for quick lookup.
        return offlineDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.map { it.name.removeSuffix(".audio") }
            ?.toSet()
            ?: emptySet()
    }

    fun isTrackDownloaded(trackId: String): Boolean = isDownloaded(trackId)

    suspend fun downloadTrack(track: Track): Boolean = withContext(Dispatchers.IO) {
        if (!track.audioUrl.startsWith("http")) return@withContext false
        val target = fileFor(track.id)
        if (target.exists() && target.length() > 0L) return@withContext true

        val temp = File(offlineDir, "${target.name}.part")
        try {
            val request = Request.Builder().url(track.audioUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty body")
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            temp.renameTo(target)
            true
        } catch (_: Exception) {
            temp.delete()
            false
        }
    }

    fun removeDownload(trackId: String) {
        fileFor(trackId).delete()
    }

    fun clearAllDownloads() {
        offlineDir.listFiles()?.forEach { it.delete() }
        legacyDir.listFiles()?.forEach { it.delete() }
    }

    fun getOfflineStorageBytes(): Long {
        val mainBytes = offlineDir.listFiles()?.sumOf { it.length() } ?: 0L
        val legacyBytes = legacyDir.listFiles()?.sumOf { it.length() } ?: 0L
        return mainBytes + legacyBytes
    }
}
