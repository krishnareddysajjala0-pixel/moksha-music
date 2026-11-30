package com.moksha.music.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

/**
 * Extracts the audio track from a local device video URI (`video/*`) into an `.m4a` file
 * using Android's native MediaExtractor + MediaMuxer (no external native libs needed).
 */
class VideoAudioExtractor(private val context: Context) {

    private val extractedDir: File = (
        context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.let { File(it, "MokshaExtracted") }
            ?: File(context.filesDir, "extracted_audio")
        ).apply { mkdirs() }

    fun getExtractedDirPath(): String = extractedDir.absolutePath

    suspend fun extractAudioFromVideos(uris: List<Uri>): List<Track> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()
        for (uri in uris) {
            extractSingleVideo(uri)?.let { result.add(it) }
        }
        result
    }

    private fun extractSingleVideo(uri: Uri): Track? {
        val baseTitle = queryDisplayName(uri)
        val safeName = baseTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
        val outFile = File(extractedDir, "${safeName}_${System.currentTimeMillis()}.m4a")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null

            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else {
                256 * 1024
            }
            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }
                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                extractor.advance()
            }

            Track(
                id = "extracted-${UUID.randomUUID()}",
                title = "$baseTitle (Audio)",
                artist = "Extracted from Video",
                albumTitle = "Extracted Audio",
                durationMs = durationUs / 1000L,
                audioUrl = Uri.fromFile(outFile).toString(),
                coverUrl = ""
            )
        } catch (_: Exception) {
            outFile.delete()
            null
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        var name = "Video"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        name = c.getString(idx)?.substringBeforeLast('.') ?: name
                    }
                }
            }
        return name
    }
}
