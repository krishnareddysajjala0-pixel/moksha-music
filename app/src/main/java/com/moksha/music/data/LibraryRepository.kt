package com.moksha.music.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class SavedPlaylistDto(
    val id: String,
    val name: String,
    val tracks: List<SavedTrackDto> = emptyList()
)

@Serializable
data class SavedTrackDto(
    val id: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationMs: Long,
    val audioUrl: String,
    val coverUrl: String
)

@Serializable
data class UserLibraryData(
    val likedTracks: List<SavedTrackDto> = emptyList(),
    val playlists: List<SavedPlaylistDto> = emptyList(),
    val recentlyPlayed: List<SavedTrackDto> = emptyList(),
    val customLyrics: Map<String, String> = emptyMap()
)

/**
 * Persists user's Liked Songs and custom Playlists to app-private storage (`user_library.json`).
 */
class LibraryRepository(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val libraryFile = File(context.filesDir, "user_library.json")
    private val mutex = Mutex()

    suspend fun loadLibrary(): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            readLibraryUnsafe()
        }
    }

    private fun readLibraryUnsafe(): UserLibraryData {
        if (!libraryFile.exists()) return UserLibraryData()
        return try {
            json.decodeFromString<UserLibraryData>(libraryFile.readText())
        } catch (_: Exception) {
            UserLibraryData()
        }
    }

    suspend fun toggleLike(track: Track): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val exists = current.likedTracks.any { it.id == track.id }
            val updatedLiked = if (exists) {
                current.likedTracks.filterNot { it.id == track.id }
            } else {
                listOf(track.toSavedDto()) + current.likedTracks
            }
            val updated = current.copy(likedTracks = updatedLiked)
            save(updated)
            updated
        }
    }

    suspend fun createPlaylist(name: String): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().ifBlank { "My Playlist" }
            val current = readLibraryUnsafe()
            val newPlaylist = SavedPlaylistDto(
                id = "playlist-${UUID.randomUUID()}",
                name = cleanName,
                tracks = emptyList()
            )
            val updated = current.copy(playlists = listOf(newPlaylist) + current.playlists)
            save(updated)
            updated
        }
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val updatedPlaylists = current.playlists.map { pl ->
                if (pl.id == playlistId && pl.tracks.none { it.id == track.id }) {
                    pl.copy(tracks = pl.tracks + track.toSavedDto())
                } else {
                    pl
                }
            }
            val updated = current.copy(playlists = updatedPlaylists)
            save(updated)
            updated
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val updatedPlaylists = current.playlists.map { pl ->
                if (pl.id == playlistId) {
                    pl.copy(tracks = pl.tracks.filterNot { it.id == trackId })
                } else {
                    pl
                }
            }
            val updated = current.copy(playlists = updatedPlaylists)
            save(updated)
            updated
        }
    }

    suspend fun deletePlaylist(playlistId: String): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val updated = current.copy(
                playlists = current.playlists.filterNot { it.id == playlistId }
            )
            save(updated)
            updated
        }
    }

    suspend fun recordRecentlyPlayed(track: Track): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val filtered = current.recentlyPlayed.filterNot { it.id == track.id }
            val updated = current.copy(
                recentlyPlayed = (listOf(track.toSavedDto()) + filtered).take(20)
            )
            save(updated)
            updated
        }
    }

    suspend fun saveCustomLyrics(trackId: String, lyrics: String): UserLibraryData = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readLibraryUnsafe()
            val updatedMap = current.customLyrics.toMutableMap()
            if (lyrics.isBlank()) {
                updatedMap.remove(trackId)
            } else {
                updatedMap[trackId] = lyrics.trim()
            }
            val updated = current.copy(customLyrics = updatedMap)
            save(updated)
            updated
        }
    }

    private fun save(data: UserLibraryData) {
        libraryFile.writeText(json.encodeToString(data))
    }

    private fun Track.toSavedDto() = SavedTrackDto(
        id = id,
        title = title,
        artist = artist,
        albumTitle = albumTitle,
        durationMs = durationMs,
        audioUrl = audioUrl,
        coverUrl = coverUrl
    )
}

fun SavedTrackDto.toTrack() = Track(
    id = id,
    title = title,
    artist = artist,
    albumTitle = albumTitle,
    durationMs = durationMs,
    audioUrl = audioUrl,
    coverUrl = coverUrl
)
