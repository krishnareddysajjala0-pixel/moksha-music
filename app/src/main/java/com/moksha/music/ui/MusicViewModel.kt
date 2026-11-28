package com.moksha.music.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.moksha.music.MokshaMusicApp
import com.moksha.music.data.Album
import com.moksha.music.data.CatalogResult
import com.moksha.music.data.SavedPlaylistDto
import com.moksha.music.data.Track
import com.moksha.music.data.UserLibraryData
import com.moksha.music.data.toTrack
import com.moksha.music.player.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MusicUiState(
    val isLoading: Boolean = true,
    val isDarkTheme: Boolean = true,
    val albums: List<Album> = emptyList(),
    val selectedAlbum: Album? = null,
    val searchQuery: String = "",
    val likedTrackIds: Set<String> = emptySet(),
    val playlists: List<SavedPlaylistDto> = emptyList(),
    val isDemoData: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val currentTrackId: String? = null,
    val currentTrack: Track? = null,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val currentCoverUrl: String = "",
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val cacheSizeBytes: Long = 0L
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MokshaMusicApp
    private val prefs = application.getSharedPreferences("moksha_prefs", Application.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        MusicUiState(isDarkTheme = prefs.getBoolean("is_dark_theme", true))
    )
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null
    private var remoteAlbums: List<Album> = emptyList()
    private var customLocalAlbums: List<Album> = emptyList()
    private var scannedDeviceAlbums: List<Album> = emptyList()
    private var userLibrary: UserLibraryData = UserLibraryData()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentMediaItem(mediaItem)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = controller ?: return
            _uiState.update {
                it.copy(
                    durationMs = player.duration.coerceAtLeast(0L),
                    cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes()
                )
            }
        }
    }

    init {
        loadCatalog()
        connectMediaController()
        startProgressPoller()
    }

    fun loadCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            customLocalAlbums = app.localAudioRepository.loadCustomLocalAlbums()
            userLibrary = app.libraryRepository.loadLibrary()
            if (customLocalAlbums.isNotEmpty() ||
                userLibrary.likedTracks.isNotEmpty() ||
                userLibrary.playlists.isNotEmpty() ||
                scannedDeviceAlbums.isNotEmpty()
            ) {
                publishAlbums(isDemoData = false, errorMessage = null)
            }

            when (val result = app.catalogRepository.fetchCatalog()) {
                is CatalogResult.Success -> {
                    remoteAlbums = result.albums
                    publishAlbums(isDemoData = result.isDemoData, errorMessage = null)
                }
                is CatalogResult.Error -> {
                    remoteAlbums = result.fallbackAlbums
                    publishAlbums(isDemoData = true, errorMessage = result.message)
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        prefs.edit().putBoolean("is_dark_theme", next).apply()
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val wasLiked = _uiState.value.likedTrackIds.contains(track.id)
            userLibrary = app.libraryRepository.toggleLike(track)
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = if (wasLiked) "Removed from Liked Songs" else "Added to Liked Songs"
            )
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            userLibrary = app.libraryRepository.createPlaylist(name)
            val created = userLibrary.playlists.firstOrNull()
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = "Created playlist \"${created?.name ?: name}\""
            )
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            userLibrary = app.libraryRepository.addTrackToPlaylist(playlistId, track)
            val plName = userLibrary.playlists.find { it.id == playlistId }?.name ?: "Playlist"
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = "Added \"${track.title}\" to $plName"
            )
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            userLibrary = app.libraryRepository.removeTrackFromPlaylist(playlistId, trackId)
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = "Removed track from playlist"
            )
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            userLibrary = app.libraryRepository.deletePlaylist(playlistId)
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = "Deleted playlist"
            )
        }
    }

    fun scanDeviceAudio() {
        viewModelScope.launch {
            val scanned = app.localAudioRepository.scanDeviceAlbums()
            scannedDeviceAlbums = scanned
            val msg = if (scanned.isEmpty()) {
                "No audio files found in device MediaStore."
            } else {
                "Loaded ${scanned.size} local album(s) from device storage."
            }
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                statusMessage = msg
            )
        }
    }

    fun addLocalAlbumFromUris(albumName: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val created = app.localAudioRepository.addCustomLocalAlbum(albumName, uris)
            customLocalAlbums = app.localAudioRepository.loadCustomLocalAlbums()
            if (created != null) {
                publishAlbums(
                    isDemoData = _uiState.value.isDemoData,
                    errorMessage = _uiState.value.errorMessage,
                    selected = created,
                    statusMessage = "Added local album \"${created.title}\" (${created.tracks.size} tracks)."
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun publishAlbums(
        isDemoData: Boolean,
        errorMessage: String?,
        selected: Album? = null,
        statusMessage: String? = null
    ) {
        val likedAlbum = if (userLibrary.likedTracks.isNotEmpty()) {
            listOf(
                Album(
                    id = "liked-songs",
                    title = "Liked Songs",
                    artist = "Your Favorites",
                    year = null,
                    coverUrl = userLibrary.likedTracks.firstOrNull()?.coverUrl.orEmpty(),
                    tracks = userLibrary.likedTracks.map { it.toTrack() }
                )
            )
        } else {
            emptyList()
        }

        val playlistAlbums = userLibrary.playlists.map { pl ->
            Album(
                id = pl.id,
                title = pl.name,
                artist = "Playlist",
                year = null,
                coverUrl = pl.tracks.firstOrNull()?.coverUrl.orEmpty(),
                tracks = pl.tracks.map { it.toTrack() }
            )
        }

        val combined = remoteAlbums + likedAlbum + playlistAlbums + customLocalAlbums + scannedDeviceAlbums
        val currentSelectedId = selected?.id ?: _uiState.value.selectedAlbum?.id
        val nextSelected = combined.find { it.id == currentSelectedId } ?: combined.firstOrNull()
        _uiState.update {
            it.copy(
                isLoading = false,
                albums = combined,
                selectedAlbum = nextSelected,
                likedTrackIds = userLibrary.likedTracks.map { t -> t.id }.toSet(),
                playlists = userLibrary.playlists,
                isDemoData = isDemoData,
                errorMessage = errorMessage,
                statusMessage = statusMessage ?: it.statusMessage,
                cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes()
            )
        }
    }

    fun selectAlbum(album: Album) {
        _uiState.update { it.copy(selectedAlbum = album) }
    }

    fun playAlbumTrack(album: Album, trackIndex: Int) {
        val player = controller ?: return
        val mediaItems = album.tracks.map { it.toMediaItem() }
        player.setMediaItems(mediaItems, trackIndex, 0L)
        player.prepare()
        player.play()
        syncCurrentMediaItem(mediaItems.getOrNull(trackIndex))
    }

    fun playShuffled(album: Album) {
        if (album.tracks.isEmpty()) return
        val player = controller ?: return
        player.shuffleModeEnabled = true
        val startIndex = (album.tracks.indices).random()
        val mediaItems = album.tracks.map { it.toMediaItem() }
        player.setMediaItems(mediaItems, startIndex, 0L)
        player.prepare()
        player.play()
        syncCurrentMediaItem(mediaItems.getOrNull(startIndex))
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _uiState.update { it.copy(positionMs = positionMs) }
    }

    fun clearAudioCache() {
        app.audioCacheManager.clearCache()
        _uiState.update {
            it.copy(cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes())
        }
    }

    private fun connectMediaController() {
        viewModelScope.launch {
            val token = SessionToken(
                app,
                ComponentName(app, PlaybackService::class.java)
            )
            val mediaController = MediaController.Builder(app, token).buildAsync().await()
            controller = mediaController
            mediaController.addListener(playerListener)
            syncCurrentMediaItem(mediaController.currentMediaItem)
            _uiState.update {
                it.copy(
                    isPlaying = mediaController.isPlaying,
                    shuffleEnabled = mediaController.shuffleModeEnabled,
                    repeatMode = mediaController.repeatMode,
                    durationMs = mediaController.duration.coerceAtLeast(0L)
                )
            }
        }
    }

    private fun startProgressPoller() {
        viewModelScope.launch {
            while (isActive) {
                val player = controller
                if (player != null && player.isPlaying) {
                    _uiState.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.coerceAtLeast(0L),
                            cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes()
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private fun syncCurrentMediaItem(item: MediaItem?) {
        if (item == null) return
        val metadata = item.mediaMetadata
        val matchedTrack = _uiState.value.albums
            .asSequence()
            .flatMap { it.tracks.asSequence() }
            .firstOrNull { it.id == item.mediaId }

        _uiState.update {
            it.copy(
                currentTrackId = item.mediaId,
                currentTrack = matchedTrack,
                currentTitle = metadata.title?.toString().orEmpty(),
                currentArtist = metadata.artist?.toString().orEmpty(),
                currentCoverUrl = metadata.artworkUri?.toString().orEmpty()
            )
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumTitle)
        if (coverUrl.isNotBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(coverUrl))
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(audioUrl)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
