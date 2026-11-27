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
import com.moksha.music.data.Track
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
    val albums: List<Album> = emptyList(),
    val selectedAlbum: Album? = null,
    val isDemoData: Boolean = false,
    val errorMessage: String? = null,
    val currentTrackId: String? = null,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val currentCoverUrl: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val cacheSizeBytes: Long = 0L
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MokshaMusicApp
    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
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
            when (val result = app.catalogRepository.fetchCatalog()) {
                is CatalogResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            albums = result.albums,
                            selectedAlbum = result.albums.firstOrNull(),
                            isDemoData = result.isDemoData,
                            cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes()
                        )
                    }
                }
                is CatalogResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            albums = result.fallbackAlbums,
                            selectedAlbum = result.fallbackAlbums.firstOrNull(),
                            isDemoData = true,
                            errorMessage = result.message,
                            cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes()
                        )
                    }
                }
            }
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

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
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
        _uiState.update {
            it.copy(
                currentTrackId = item.mediaId,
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
