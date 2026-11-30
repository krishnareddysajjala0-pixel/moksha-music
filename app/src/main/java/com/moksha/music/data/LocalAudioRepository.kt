package com.moksha.music.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Loads audio files from device storage via MediaStore and persists
 * user-selected local albums (via Storage Access Framework).
 */
class LocalAudioRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val customAlbumsFile = File(context.filesDir, "local_albums.json")

    /**
     * Scans device audio via MediaStore and groups tracks by album.
     */
    suspend fun scanDeviceAlbums(): List<Album> = withContext(Dispatchers.IO) {
        val grouped = linkedMapOf<String, MutableList<Track>>()
        val albumCovers = mutableMapOf<String, String>()
        val albumArtists = mutableMapOf<String, String>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'"
        val sortOrder = "${MediaStore.Audio.Media.ALBUM} ASC, ${MediaStore.Audio.Media.TRACK} ASC, ${MediaStore.Audio.Media.TITLE} ASC"

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Unknown Track"
                val artist = cursor.getString(artistCol)?.takeIf { it != "<unknown>" && it.isNotBlank() } ?: "Local Artist"
                val albumName = cursor.getString(albumCol)?.takeIf { it != "<unknown>" && it.isNotBlank() } ?: "Device Audio"
                val albumId = cursor.getLong(albumIdCol)
                val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                ).toString()

                val artUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId
                ).toString()

                albumCovers.putIfAbsent(albumName, artUri)
                albumArtists.putIfAbsent(albumName, artist)

                grouped.getOrPut(albumName) { mutableListOf() }.add(
                    Track(
                        id = "local-ms-$id",
                        title = title,
                        artist = artist,
                        albumTitle = albumName,
                        durationMs = durationMs,
                        audioUrl = contentUri,
                        coverUrl = artUri
                    )
                )
            }
        }

        grouped.entries.map { (albumName, tracks) ->
            Album(
                id = "local-album-${albumName.hashCode()}",
                title = albumName,
                artist = albumArtists[albumName] ?: "Local Device",
                year = null,
                coverUrl = albumCovers[albumName].orEmpty(),
                tracks = tracks,
                isLocal = true
            )
        }
    }

    /**
     * Reads previously saved custom local albums created via the file picker.
     */
    suspend fun loadCustomLocalAlbums(): List<Album> = withContext(Dispatchers.IO) {
        if (!customAlbumsFile.exists()) return@withContext emptyList()
        return@withContext try {
            val dtoList = json.decodeFromString<List<AlbumDto>>(customAlbumsFile.readText())
            dtoList.map { dto ->
                Album(
                    id = dto.id,
                    title = dto.title,
                    artist = dto.artist,
                    year = dto.year,
                    coverUrl = dto.coverUrl,
                    tracks = dto.tracks.map { t ->
                        Track(
                            id = t.id,
                            title = t.title,
                            artist = dto.artist,
                            albumTitle = dto.title,
                            durationMs = t.durationMs,
                            audioUrl = t.audioUrl,
                            coverUrl = dto.coverUrl
                        )
                    },
                    isLocal = true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Creates and persists a new local album from user-picked audio URIs.
     */
    suspend fun addCustomLocalAlbum(
        albumName: String,
        uris: List<Uri>
    ): Album? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null
        val cleanName = albumName.trim().ifBlank { "My Local Album" }
        val albumId = "custom-local-${UUID.randomUUID()}"

        val tracks = uris.mapIndexed { idx, uri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers don't support persistable permissions; still playable in-session.
            }

            val meta = extractTrackMeta(uri)
            Track(
                id = "$albumId-$idx",
                title = meta.title,
                artist = meta.artist,
                albumTitle = cleanName,
                durationMs = meta.durationMs,
                audioUrl = uri.toString(),
                coverUrl = ""
            )
        }

        val newAlbum = Album(
            id = albumId,
            title = cleanName,
            artist = "Local Storage",
            year = null,
            coverUrl = "",
            tracks = tracks,
            isLocal = true
        )

        val existing = loadCustomLocalAlbums().toMutableList()
        existing.add(0, newAlbum)
        saveCustomAlbums(existing)
        newAlbum
    }

    suspend fun saveExtractedTracksAlbum(
        albumName: String,
        tracks: List<Track>
    ): Album? = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext null
        val cleanName = albumName.trim().ifBlank { "Extracted Audio" }
        val existing = loadCustomLocalAlbums().toMutableList()
        val matchIdx = existing.indexOfFirst { it.title.equals(cleanName, ignoreCase = true) }
        val updatedAlbum = if (matchIdx >= 0) {
            val prev = existing[matchIdx]
            prev.copy(tracks = tracks + prev.tracks)
        } else {
            Album(
                id = "extracted-${UUID.randomUUID()}",
                title = cleanName,
                artist = "Extracted from Video",
                year = null,
                coverUrl = "",
                tracks = tracks,
                isLocal = true
            )
        }
        if (matchIdx >= 0) existing[matchIdx] = updatedAlbum else existing.add(0, updatedAlbum)
        saveCustomAlbums(existing)
        updatedAlbum
    }

    private fun saveCustomAlbums(albums: List<Album>) {
        val dtos = albums.map { album ->
            AlbumDto(
                id = album.id,
                title = album.title,
                artist = album.artist,
                year = album.year,
                coverUrl = album.coverUrl,
                tracks = album.tracks.map { t ->
                    TrackDto(
                        id = t.id,
                        title = t.title,
                        durationMs = t.durationMs,
                        audioUrl = t.audioUrl
                    )
                }
            )
        }
        customAlbumsFile.writeText(json.encodeToString(dtos))
    }

    private data class TrackMeta(val title: String, val artist: String, val durationMs: Long)

    private fun extractTrackMeta(uri: Uri): TrackMeta {
        var displayName = "Track"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = c.getString(idx)?.substringBeforeLast('.') ?: displayName
                    }
                }
            }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: displayName
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: "Local Storage"
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            TrackMeta(title, artist, dur)
        } catch (_: Exception) {
            TrackMeta(displayName, "Local Storage", 0L)
        } finally {
            retriever.release()
        }
    }
}
