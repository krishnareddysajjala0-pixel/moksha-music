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
import com.moksha.music.player.EqPreset
import com.moksha.music.player.PlaybackService
import kotlinx.coroutines.Job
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
    val recentlyPlayed: List<Track> = emptyList(),
    val downloadedTrackIds: Set<String> = emptySet(),
    val downloadingTrackIds: Set<String> = emptySet(),
    val queueTracks: List<Track> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isDemoData: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val currentTrackId: String? = null,
    val currentTrack: Track? = null,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val currentCoverUrl: String = "",
    val currentLyrics: String = "",
    val isPlaying: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val sleepTimerRemainingSec: Int? = null,
    val sleepAfterCurrentTrack: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val cacheSizeBytes: Long = 0L,
    val offlineStorageBytes: Long = 0L,
    val offlineStoragePath: String = ""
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
    private var sleepTimerJob: Job? = null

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
            if (_uiState.value.sleepAfterCurrentTrack &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                controller?.pause()
                _uiState.update {
                    it.copy(
                        sleepAfterCurrentTrack = false,
                        statusMessage = "Sleep timer paused playback at end of track"
                    )
                }
            }
            syncCurrentMediaItem(mediaItem)
            syncQueueFromPlayer()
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

    fun setPlaybackSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
    }

    fun setEqPreset(preset: EqPreset) {
        app.audioEffectsManager.applyPreset(preset)
        _uiState.update { it.copy(eqPreset = preset) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            controller?.volume = 1f
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepAfterCurrentTrack = false,
                    statusMessage = "Sleep timer turned off"
                )
            }
            return
        }
        val totalSec = minutes * 60
        _uiState.update {
            it.copy(
                sleepAfterCurrentTrack = false,
                sleepTimerRemainingSec = totalSec,
                statusMessage = "Sleep timer set for $minutes min"
            )
        }
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                if (remaining in 1..5) {
                    controller?.volume = remaining / 5f
                }
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            controller?.pause()
            controller?.volume = 1f
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    statusMessage = "Sleep timer paused playback"
                )
            }
        }
    }

    fun setSleepAfterCurrentTrack() {
        sleepTimerJob?.cancel()
        controller?.volume = 1f
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepAfterCurrentTrack = true,
                statusMessage = "Will pause after current track ends"
            )
        }
    }

    fun downloadTrack(track: Track) {
        if (!track.audioUrl.startsWith("http")) return
        if (app.offlineDownloadManager.isTrackDownloaded(track.id)) {
            app.offlineDownloadManager.removeDownload(track.id)
            refreshDownloadState("Removed offline copy of \"${track.title}\"")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(downloadingTrackIds = it.downloadingTrackIds + track.id)
            }
            val ok = app.offlineDownloadManager.downloadTrack(track)
            _uiState.update {
                it.copy(downloadingTrackIds = it.downloadingTrackIds - track.id)
            }
            refreshDownloadState(
                if (ok) "Saved \"${track.title}\" for offline playback"
                else "Failed to download \"${track.title}\""
            )
        }
    }

    fun downloadAlbum(album: Album) {
        val remoteTracks = album.tracks.filter {
            it.audioUrl.startsWith("http") && !app.offlineDownloadManager.isTrackDownloaded(it.id)
        }
        if (remoteTracks.isEmpty()) {
            refreshDownloadState("All tracks in \"${album.title}\" are already saved offline")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingTrackIds = it.downloadingTrackIds + remoteTracks.map { t -> t.id },
                    statusMessage = "Downloading ${remoteTracks.size} track(s) for offline playback..."
                )
            }
            var count = 0
            for (t in remoteTracks) {
                if (app.offlineDownloadManager.downloadTrack(t)) count++
                _uiState.update { it.copy(downloadingTrackIds = it.downloadingTrackIds - t.id) }
                refreshDownloadState()
            }
            refreshDownloadState("Saved $count track(s) offline")
        }
    }

    private fun refreshDownloadState(statusMessage: String? = null) {
        publishAlbums(
            isDemoData = _uiState.value.isDemoData,
            errorMessage = _uiState.value.errorMessage,
            statusMessage = statusMessage
        )
    }

    fun saveCustomLyrics(trackId: String, lyrics: String) {
        viewModelScope.launch {
            userLibrary = app.libraryRepository.saveCustomLyrics(trackId, lyrics)
            val currentId = _uiState.value.currentTrackId
            val updatedLyrics = if (currentId == trackId) {
                lyrics.ifBlank { _uiState.value.currentTrack?.lyrics.orEmpty() }
            } else {
                _uiState.value.currentLyrics
            }
            _uiState.update {
                it.copy(
                    currentLyrics = updatedLyrics,
                    statusMessage = "Saved lyrics"
                )
            }
        }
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

    fun extractAudioFromVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Extracting audio from ${uris.size} video(s)...") }
            val extractedTracks = app.videoAudioExtractor.extractAudioFromVideos(uris)
            if (extractedTracks.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "Could not extract audio from selected video(s).") }
                return@launch
            }
            val updatedAlbum = app.localAudioRepository.saveExtractedTracksAlbum("Extracted Audio", extractedTracks)
            customLocalAlbums = app.localAudioRepository.loadCustomLocalAlbums()
            publishAlbums(
                isDemoData = _uiState.value.isDemoData,
                errorMessage = _uiState.value.errorMessage,
                selected = updatedAlbum,
                statusMessage = "Extracted ${extractedTracks.size} audio track(s) to device storage."
            )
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

        val baseCombined = remoteAlbums + likedAlbum + playlistAlbums + customLocalAlbums + scannedDeviceAlbums
        val allUniqueTracks = baseCombined
            .flatMap { it.tracks }
            .distinctBy { it.id }
        val downloadedTracks = allUniqueTracks.filter { app.offlineDownloadManager.isTrackDownloaded(it.id) }
        val offlineAlbum = if (downloadedTracks.isNotEmpty()) {
            listOf(
                Album(
                    id = "offline-downloads",
                    title = "Offline Downloads",
                    artist = "Saved on Device",
                    year = null,
                    coverUrl = downloadedTracks.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty(),
                    tracks = downloadedTracks
                )
            )
        } else {
            emptyList()
        }

        val combined = remoteAlbums + offlineAlbum + likedAlbum + playlistAlbums + customLocalAlbums + scannedDeviceAlbums
        val currentSelectedId = selected?.id ?: _uiState.value.selectedAlbum?.id
        val nextSelected = combined.find { it.id == currentSelectedId } ?: combined.firstOrNull()
        val downloaded = downloadedTracks.map { it.id }.toSet()

        _uiState.update {
            it.copy(
                isLoading = false,
                albums = combined,
                selectedAlbum = nextSelected,
                likedTrackIds = userLibrary.likedTracks.map { t -> t.id }.toSet(),
                playlists = userLibrary.playlists,
                recentlyPlayed = userLibrary.recentlyPlayed.map { t -> t.toTrack() },
                downloadedTrackIds = downloaded,
                offlineStorageBytes = app.offlineDownloadManager.getOfflineStorageBytes(),
                offlineStoragePath = app.offlineDownloadManager.getStoragePath(),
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

    fun playSingleTrack(track: Track) {
        val player = controller ?: return
        val item = track.toMediaItem()
        player.setMediaItems(listOf(item), 0, 0L)
        player.prepare()
        player.play()
        syncCurrentMediaItem(item)
        syncQueueFromPlayer()
    }

    fun playAlbumTrack(album: Album, trackIndex: Int) {
        val player = controller ?: return
        val mediaItems = album.tracks.map { it.toMediaItem() }
        player.setMediaItems(mediaItems, trackIndex, 0L)
        player.prepare()
        player.play()
        syncCurrentMediaItem(mediaItems.getOrNull(trackIndex))
        syncQueueFromPlayer()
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
        syncQueueFromPlayer()
    }

    fun playNext(track: Track) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) {
            playSingleTrack(track)
            return
        }
        val insertIndex = (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
        player.addMediaItem(insertIndex, track.toMediaItem())
        syncQueueFromPlayer()
        _uiState.update { it.copy(statusMessage = "\"${track.title}\" will play next") }
    }

    fun addToQueue(track: Track) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) {
            playSingleTrack(track)
            return
        }
        player.addMediaItem(track.toMediaItem())
        syncQueueFromPlayer()
        _uiState.update { it.copy(statusMessage = "Added \"${track.title}\" to queue") }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount && index != player.currentMediaItemIndex) {
            player.removeMediaItem(index)
            syncQueueFromPlayer()
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            player.play()
            syncQueueFromPlayer()
        }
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
            it.copy(
                cacheSizeBytes = app.audioCacheManager.getCacheSizeBytes(),
                statusMessage = "Cleared stream cache"
            )
        }
    }

    fun clearAllOfflineDownloads() {
        app.offlineDownloadManager.clearAllDownloads()
        refreshDownloadState("Cleared all offline downloaded files")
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
            syncQueueFromPlayer()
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

    private fun syncQueueFromPlayer() {
        val player = controller ?: return
        val allTracksMap = _uiState.value.albums
            .flatMap { it.tracks }
            .associateBy { it.id }

        val queue = (0 until player.mediaItemCount).map { idx ->
            val item = player.getMediaItemAt(idx)
            allTracksMap[item.mediaId] ?: Track(
                id = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                albumTitle = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                durationMs = 0L,
                audioUrl = "",
                coverUrl = item.mediaMetadata.artworkUri?.toString().orEmpty()
            )
        }
        _uiState.update {
            it.copy(
                queueTracks = queue,
                currentQueueIndex = player.currentMediaItemIndex
            )
        }
    }

    private fun syncCurrentMediaItem(item: MediaItem?) {
        if (item == null) return
        val metadata = item.mediaMetadata
        val matchedTrack = _uiState.value.albums
            .asSequence()
            .flatMap { it.tracks.asSequence() }
            .firstOrNull { it.id == item.mediaId }

        val customLyrics = userLibrary.customLyrics[item.mediaId]
        val resolvedLyrics = customLyrics ?: matchedTrack?.lyrics.orEmpty()

        _uiState.update {
            it.copy(
                currentTrackId = item.mediaId,
                currentTrack = matchedTrack,
                currentTitle = metadata.title?.toString().orEmpty(),
                currentArtist = metadata.artist?.toString().orEmpty(),
                currentCoverUrl = metadata.artworkUri?.toString().orEmpty(),
                currentLyrics = resolvedLyrics
            )
        }

        if (matchedTrack != null) {
            viewModelScope.launch {
                userLibrary = app.libraryRepository.recordRecentlyPlayed(matchedTrack)
                _uiState.update {
                    it.copy(recentlyPlayed = userLibrary.recentlyPlayed.map { t -> t.toTrack() })
                }
            }
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val resolvedUri = app.offlineDownloadManager.getLocalUriIfDownloaded(id) ?: audioUrl
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumTitle)
        if (coverUrl.isNotBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(coverUrl))
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(resolvedUri)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
