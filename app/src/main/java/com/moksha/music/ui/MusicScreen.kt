package com.moksha.music.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.moksha.music.data.Album
import com.moksha.music.data.SavedPlaylistDto
import com.moksha.music.data.Track
import com.moksha.music.player.EqPreset
import com.moksha.music.ui.theme.AccentGold
import com.moksha.music.ui.theme.AccentViolet
import com.moksha.music.ui.theme.LightBgBottom
import com.moksha.music.ui.theme.LightBgTop
import com.moksha.music.ui.theme.MidnightBgBottom
import com.moksha.music.ui.theme.MidnightBgTop
import java.util.Locale

private val GreenOn = Color(0xFF22C55E)
private val RedOff = Color(0xFFEF4444)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MusicScreen(
    state: MusicUiState,
    onToggleTheme: () -> Unit,
    onSelectAlbum: (Album) -> Unit,
    onPlayTrack: (Album, Int) -> Unit,
    onPlaySingleTrack: (Track) -> Unit,
    onPlayShuffled: (Album) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRefresh: () -> Unit,
    onClearCache: () -> Unit,
    onClearOfflineDownloads: () -> Unit,
    onScanDeviceAudio: () -> Unit,
    onPickLocalAudioFiles: (albumName: String) -> Unit,
    onExtractAudioFromVideos: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleLike: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (playlistId: String, Track) -> Unit,
    onRemoveTrackFromPlaylist: (playlistId: String, trackId: String) -> Unit,
    onDeletePlaylist: (playlistId: String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onDownloadAlbum: (Album) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetEqPreset: (EqPreset) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onSleepAfterCurrentTrack: () -> Unit,
    onSaveCustomLyrics: (trackId: String, lyrics: String) -> Unit,
    onDismissStatus: () -> Unit,
    showGranthaluAi: Boolean = false,
    onOpenGranthaluAi: () -> Unit = {},
    onCloseGranthaluAi: () -> Unit = {},
    granthaluContent: @Composable () -> Unit = {}
) {
    if (showGranthaluAi) {
        BackHandler { onCloseGranthaluAi() }
        granthaluContent()
        return
    }
    var showStorageDialog by remember { mutableStateOf(false) }
    var showNewLocalAlbumDialog by remember { mutableStateOf(false) }
    var newLocalAlbumName by remember { mutableStateOf("My Local Album") }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackForPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var showExpandedPlayer by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }
    var showQueueDialog by remember { mutableStateOf(false) }
    var showRecentDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var lyricsDialogTrack by remember { mutableStateOf<Track?>(null) }
    var showRecorderDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showRecorderDialog = true
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onDismissStatus()
        }
    }

    val bgTop = if (state.isDarkTheme) MidnightBgTop else LightBgTop
    val bgBottom = if (state.isDarkTheme) MidnightBgBottom else LightBgBottom
    val sleepActive = state.sleepTimerRemainingSec != null || state.sleepAfterCurrentTrack

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.background(Brush.verticalGradient(colors = listOf(bgTop, bgBottom))),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Moksha Music",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                actions = {
                    FilledTonalButton(
                        onClick = onOpenGranthaluAi,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF8B261D),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            Icons.Rounded.MenuBook,
                            contentDescription = "గ్రంథాలు AI",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("AI", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            if (state.isPlaying) onTogglePlayPause()
                            showRecorderDialog = true
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Record Audio",
                            tint = Color(0xFFEF4444)
                        )
                    }
                    IconButton(onClick = { showSleepTimerDialog = true }) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = if (sleepActive) GreenOn else Color(0xFF0284C7)
                        )
                    }
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (state.isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle light/dark mode",
                            tint = Color(0xFFD97706)
                        )
                    }
                    IconButton(onClick = {
                        newPlaylistName = ""
                        showCreatePlaylistDialog = true
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Create playlist",
                            tint = Color(0xFFDB2777)
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh catalog",
                            tint = Color(0xFF7C3AED)
                        )
                    }
                    IconButton(onClick = { showStorageDialog = true }) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = "Storage cache",
                            tint = Color(0xFF0D9488)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (state.currentTitle.isNotBlank()) {
                    NowPlayingBar(
                        title = state.currentTitle,
                        artist = state.currentArtist,
                        coverUrl = state.currentCoverUrl,
                        isPlaying = state.isPlaying,
                        isLiked = state.currentTrackId != null && state.likedTrackIds.contains(state.currentTrackId),
                        shuffleEnabled = state.shuffleEnabled,
                        repeatMode = state.repeatMode,
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        onExpand = { showExpandedPlayer = true },
                        onToggleLike = { state.currentTrack?.let(onToggleLike) },
                        onTogglePlayPause = onTogglePlayPause,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeatMode = onCycleRepeatMode,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSeekTo = onSeekTo,
                        onOpenQueue = { showQueueDialog = true },
                        onOpenEq = { showEqDialog = true },
                        onOpenSleepTimer = { showSleepTimerDialog = true },
                        onOpenLyrics = { state.currentTrack?.let { lyricsDialogTrack = it } }
                    )
                }
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    val homeSel = !showSearchBar && !showRecentDialog && !showSleepTimerDialog && !showStorageDialog
                    NavigationBarItem(
                        selected = homeSel,
                        onClick = {
                            showSearchBar = false
                            onSearchQueryChange("")
                            state.albums.firstOrNull()?.let(onSelectAlbum)
                        },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = "Home", tint = if (homeSel) GreenOn else Color(0xFF818CF8)) },
                        label = { Text("Home", color = if (homeSel) GreenOn else Color(0xFF818CF8)) }
                    )
                    NavigationBarItem(
                        selected = showRecentDialog,
                        onClick = { showRecentDialog = true },
                        icon = { Icon(Icons.Rounded.History, contentDescription = "Recent", tint = if (showRecentDialog) GreenOn else Color(0xFFF59E0B)) },
                        label = { Text("Recent", color = if (showRecentDialog) GreenOn else Color(0xFFF59E0B)) }
                    )
                    NavigationBarItem(
                        selected = showSearchBar,
                        onClick = { showSearchBar = !showSearchBar },
                        icon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = if (showSearchBar) GreenOn else Color(0xFFEC4899)) },
                        label = { Text("Search", color = if (showSearchBar) GreenOn else Color(0xFFEC4899)) }
                    )
                    val sleepSel = showSleepTimerDialog || sleepActive
                    NavigationBarItem(
                        selected = sleepSel,
                        onClick = { showSleepTimerDialog = true },
                        icon = { Icon(Icons.Rounded.Bedtime, contentDescription = "Sleep", tint = if (sleepSel) GreenOn else Color(0xFF0EA5E9)) },
                        label = { Text("Sleep", color = if (sleepSel) GreenOn else Color(0xFF0EA5E9)) }
                    )
                    NavigationBarItem(
                        selected = showStorageDialog,
                        onClick = { showStorageDialog = true },
                        icon = { Icon(Icons.Rounded.Storage, contentDescription = "Storage", tint = if (showStorageDialog) GreenOn else Color(0xFF14B8A6)) },
                        label = { Text("Storage", color = if (showStorageDialog) GreenOn else Color(0xFF14B8A6)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val query = state.searchQuery.trim().lowercase()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                if (showSearchBar || state.searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search all songs & albums...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = {
                                onSearchQueryChange("")
                                showSearchBar = false
                            }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Close search")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (query.isNotEmpty()) {
                        val searchMatches = state.albums
                            .flatMap { it.tracks }
                            .distinctBy { it.id }
                            .filter {
                                it.title.lowercase().contains(query) ||
                                    it.artist.lowercase().contains(query) ||
                                    it.albumTitle.lowercase().contains(query)
                            }
                        item {
                            Text(
                                text = "Search Results (${searchMatches.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        if (searchMatches.isEmpty()) {
                            item {
                                Text(
                                    text = "No songs match \"${state.searchQuery}\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                                )
                            }
                        } else {
                            itemsIndexed(searchMatches, key = { _, t -> "search_${t.id}" }) { idx, track ->
                                TrackRow(
                                    index = idx + 1,
                                    track = track,
                                    isCurrent = track.id == state.currentTrackId,
                                    isLiked = state.likedTrackIds.contains(track.id),
                                    isDownloaded = state.downloadedTrackIds.contains(track.id),
                                    isDownloading = state.downloadingTrackIds.contains(track.id),
                                    isInCustomPlaylist = false,
                                    onClick = { onPlaySingleTrack(track) },
                                    onToggleLike = { onToggleLike(track) },
                                    onAddToPlaylist = { trackForPlaylistPicker = track },
                                    onRemoveFromPlaylist = {},
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onOpenLyrics = { lyricsDialogTrack = track }
                                )
                            }
                        }
                    } else {
                        if (state.sleepTimerRemainingSec != null || state.sleepAfterCurrentTrack) {
                            item {
                                val label = if (state.sleepAfterCurrentTrack) {
                                    "Sleep Timer: pausing after current track"
                                } else {
                                    val sec = state.sleepTimerRemainingSec ?: 0
                                    String.format(Locale.US, "Sleep Timer: %02d:%02d remaining", sec / 60, sec % 60)
                                }
                                Surface(
                                    color = GreenOn.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clickable { showSleepTimerDialog = true }
                                ) {
                                    Text(
                                        text = label,
                                        color = GreenOn,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        if (state.isDemoData && state.errorMessage != null) {
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Text(
                                        text = state.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        item {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Albums & Playlists",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onScanDeviceAudio,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF4F46E5),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Scan", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Button(
                                        onClick = { showNewLocalAlbumDialog = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFEA580C),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Local", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Button(
                                        onClick = onExtractAudioFromVideos,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF7C3AED),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Video→Audio", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.albums, key = { it.id }) { album ->
                                    AlbumCard(
                                        album = album,
                                        isSelected = album.id == state.selectedAlbum?.id,
                                        onClick = { onSelectAlbum(album) }
                                    )
                                }
                            }
                        }

                        val selectedAlbum = state.selectedAlbum
                        if (selectedAlbum != null) {
                            val isCustomPlaylist = state.playlists.any { it.id == selectedAlbum.id }
                            val visibleTracks = selectedAlbum.tracks

                            item {
                                Spacer(modifier = Modifier.height(14.dp))
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.25f)),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.horizontalGradient(listOf(AccentViolet.copy(alpha = 0.16f), Color.Transparent))
                                            )
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        CoverArt(
                                            url = selectedAlbum.coverUrl,
                                            modifier = Modifier
                                                .size(68.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = selectedAlbum.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${selectedAlbum.artist} • ${visibleTracks.size} songs",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (visibleTracks.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Button(
                                                        onClick = { onPlayTrack(selectedAlbum, 0) },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = Color(0xFF6366F1),
                                                            contentColor = Color.White
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(999.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Play", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    Button(
                                                        onClick = { onPlayShuffled(selectedAlbum) },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = Color(0xFF0891B2),
                                                            contentColor = Color.White
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(999.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Shuffle", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    if (selectedAlbum.tracks.any { it.audioUrl.startsWith("http") }) {
                                                        Button(
                                                            onClick = { onDownloadAlbum(selectedAlbum) },
                                                            colors = ButtonDefaults.buttonColors(
                                                                containerColor = Color(0xFFD97706),
                                                                contentColor = Color.White
                                                            ),
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                            shape = RoundedCornerShape(999.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Save Offline", style = MaterialTheme.typography.labelMedium)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (isCustomPlaylist) {
                                            IconButton(onClick = { onDeletePlaylist(selectedAlbum.id) }) {
                                                Icon(
                                                    Icons.Rounded.Delete,
                                                    contentDescription = "Delete playlist",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (visibleTracks.isEmpty()) {
                                item {
                                    Text(
                                        text = "This playlist is empty. Tap + next to any song to add it here.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(visibleTracks, key = { _, track -> "${selectedAlbum.id}_${track.id}" }) { _, track ->
                                    val actualIndex = selectedAlbum.tracks.indexOf(track).coerceAtLeast(0)
                                    TrackRow(
                                        index = actualIndex + 1,
                                        track = track,
                                        isCurrent = track.id == state.currentTrackId,
                                        isLiked = state.likedTrackIds.contains(track.id),
                                        isDownloaded = state.downloadedTrackIds.contains(track.id),
                                        isDownloading = state.downloadingTrackIds.contains(track.id),
                                        isInCustomPlaylist = isCustomPlaylist,
                                        onClick = { onPlayTrack(selectedAlbum, actualIndex) },
                                        onToggleLike = { onToggleLike(track) },
                                        onAddToPlaylist = { trackForPlaylistPicker = track },
                                        onRemoveFromPlaylist = { onRemoveTrackFromPlaylist(selectedAlbum.id, track.id) },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onDownload = { onDownloadTrack(track) },
                                        onOpenLyrics = { lyricsDialogTrack = track }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExpandedPlayer && state.currentTitle.isNotBlank()) {
        ExpandedNowPlayingDialog(
            state = state,
            onDismiss = { showExpandedPlayer = false },
            onTogglePlayPause = onTogglePlayPause,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeatMode = onCycleRepeatMode,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onSeekTo = onSeekTo,
            onToggleLike = { state.currentTrack?.let(onToggleLike) },
            onAddToPlaylist = { trackForPlaylistPicker = state.currentTrack },
            onOpenQueue = { showQueueDialog = true },
            onOpenEq = { showEqDialog = true },
            onOpenSleepTimer = { showSleepTimerDialog = true },
            onOpenLyrics = { state.currentTrack?.let { lyricsDialogTrack = it } }
        )
    }

    if (showRecorderDialog) {
        AudioRecorderDialog(
            onDismiss = { showRecorderDialog = false },
            onSavedToLibrary = {
                onScanDeviceAudio()
            }
        )
    }

    if (showStorageDialog) {
        val cacheMb = state.cacheSizeBytes / (1024.0 * 1024.0)
        val offlineMb = state.offlineStorageBytes / (1024.0 * 1024.0)
        val offlineTracks = state.albums
            .flatMap { it.tracks }
            .distinctBy { it.id }
            .filter { state.downloadedTrackIds.contains(it.id) }
        val context = androidx.compose.ui.platform.LocalContext.current

        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            title = { Text("Storage & Offline Files") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        String.format(
                            Locale.US,
                            "Stream Cache: %.2f MB / 512 MB\nOffline Saved Songs: %d tracks (%.2f MB)",
                            cacheMb,
                            offlineTracks.size,
                            offlineMb
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (state.offlineStoragePath.isNotBlank()) {
                        Text(
                            text = "Stored at:\n${state.offlineStoragePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (offlineTracks.isNotEmpty()) {
                        Text(
                            text = "Saved Files (${offlineTracks.size}):",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LazyColumn(modifier = Modifier.height(140.dp)) {
                            items(offlineTracks, key = { "dlg_${it.id}" }) { t ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPlaySingleTrack(t)
                                            showStorageDialog = false
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = t.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDownloadTrack(t) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Remove offline",
                                            tint = RedOff,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            try {
                                val intent = android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                android.widget.Toast.makeText(
                                    context,
                                    "Folder: ${state.offlineStoragePath}",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Device Files")
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (offlineTracks.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                onClearOfflineDownloads()
                                showStorageDialog = false
                            }
                        ) { Text("Clear Offline", color = RedOff) }
                    }
                    TextButton(
                        onClick = {
                            onClearCache()
                            showStorageDialog = false
                        }
                    ) { Text("Clear Cache") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showStorageDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            remainingSec = state.sleepTimerRemainingSec,
            afterCurrent = state.sleepAfterCurrentTrack,
            onSelectMinutes = { mins ->
                onStartSleepTimer(mins)
                showSleepTimerDialog = false
            },
            onSelectAfterTrack = {
                onSleepAfterCurrentTrack()
                showSleepTimerDialog = false
            },
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    if (showEqDialog) {
        EqualizerSpeedDialog(
            currentSpeed = state.playbackSpeed,
            currentPreset = state.eqPreset,
            onSelectSpeed = onSetPlaybackSpeed,
            onSelectPreset = onSetEqPreset,
            onDismiss = { showEqDialog = false }
        )
    }

    if (showQueueDialog) {
        QueueDialog(
            queue = state.queueTracks,
            currentIndex = state.currentQueueIndex,
            onJumpToIndex = onJumpToQueueIndex,
            onRemoveAt = onRemoveFromQueue,
            onDismiss = { showQueueDialog = false }
        )
    }

    if (showRecentDialog) {
        AlertDialog(
            onDismissRequest = { showRecentDialog = false },
            title = { Text("Recently Played (${state.recentlyPlayed.size})") },
            text = {
                if (state.recentlyPlayed.isEmpty()) {
                    Text("No recently played songs yet.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        itemsIndexed(state.recentlyPlayed, key = { _, t -> "recent_dlg_${t.id}" }) { idx, t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlaySingleTrack(t)
                                        showRecentDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${idx + 1}.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = GreenOn)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecentDialog = false }) { Text("Close") }
            }
        )
    }

    val lyrTrack = lyricsDialogTrack
    if (lyrTrack != null) {
        val initialText = if (lyrTrack.id == state.currentTrackId && state.currentLyrics.isNotBlank()) {
            state.currentLyrics
        } else {
            lyrTrack.lyrics
        }
        LyricsDialog(
            trackTitle = lyrTrack.title,
            initialLyrics = initialText,
            onSave = { updated ->
                onSaveCustomLyrics(lyrTrack.id, updated)
                lyricsDialogTrack = null
            },
            onDismiss = { lyricsDialogTrack = null }
        )
    }

    if (showNewLocalAlbumDialog) {
        AlertDialog(
            onDismissRequest = { showNewLocalAlbumDialog = false },
            title = { Text("Create Local Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a name for your local album, then pick audio files from your phone storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newLocalAlbumName,
                        onValueChange = { newLocalAlbumName = it },
                        label = { Text("Album Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNewLocalAlbumDialog = false
                        onPickLocalAudioFiles(newLocalAlbumName)
                    }
                ) { Text("Choose Audio Files") }
            },
            dismissButton = {
                TextButton(onClick = { showNewLocalAlbumDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Playlist Name") },
                    placeholder = { Text("e.g. Morning Devotional") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        showCreatePlaylistDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    val pendingTrack = trackForPlaylistPicker
    if (pendingTrack != null) {
        AddToPlaylistDialog(
            track = pendingTrack,
            playlists = state.playlists,
            onSelectPlaylist = { playlistId ->
                onAddTrackToPlaylist(playlistId, pendingTrack)
                trackForPlaylistPicker = null
            },
            onCreateNewPlaylist = {
                trackForPlaylistPicker = null
                newPlaylistName = ""
                showCreatePlaylistDialog = true
            },
            onDismiss = { trackForPlaylistPicker = null }
        )
    }
}

@Composable
private fun SleepTimerDialog(
    remainingSec: Int?,
    afterCurrent: Boolean,
    onSelectMinutes: (Int) -> Unit,
    onSelectAfterTrack: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep Timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (remainingSec != null) {
                    Text("Remaining: ${remainingSec / 60}m ${remainingSec % 60}s", color = GreenOn)
                } else if (afterCurrent) {
                    Text("Active: Pause after current track", color = GreenOn)
                }
                listOf(15, 30, 45, 60).forEach { mins ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectMinutes(mins) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text("$mins minutes", modifier = Modifier.padding(12.dp))
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAfterTrack() },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text("End of current track", modifier = Modifier.padding(12.dp))
                }
            }
        },
        confirmButton = {
            if (remainingSec != null || afterCurrent) {
                TextButton(onClick = { onSelectMinutes(0) }) {
                    Text("Turn Off", color = RedOff)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualizerSpeedDialog(
    currentSpeed: Float,
    currentPreset: EqPreset,
    onSelectSpeed: (Float) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Equalizer & Playback Speed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Playback Speed", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                        FilterChip(
                            selected = currentSpeed == spd,
                            onClick = { onSelectSpeed(spd) },
                            label = { Text("${spd}x") }
                        )
                    }
                }
                Text("Equalizer Preset", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = currentPreset == preset,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun QueueDialog(
    queue: List<Track>,
    currentIndex: Int,
    onJumpToIndex: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Up Next Queue (${queue.size})") },
        text = {
            if (queue.isEmpty()) {
                Text("Queue is empty. Play any song to start.")
            } else {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    itemsIndexed(queue) { idx, t ->
                        val isCur = idx == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToIndex(idx) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCur) "♫" else "${idx + 1}.",
                                color = if (isCur) GreenOn else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    t.title,
                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCur) GreenOn else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    t.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            if (!isCur) {
                                IconButton(onClick = { onRemoveAt(idx) }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun LyricsDialog(
    trackTitle: String,
    initialLyrics: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    var text by remember(initialLyrics) { mutableStateOf(initialLyrics) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lyrics / Sloka — $trackTitle", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            if (editing || text.isBlank()) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Paste or type lyrics / notes") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            if (editing || text.isBlank()) {
                TextButton(onClick = { onSave(text) }) { Text("Save") }
            } else {
                TextButton(onClick = { editing = true }) { Text("Edit") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun AddToPlaylistDialog(
    track: Track,
    playlists: List<SavedPlaylistDto>,
    onSelectPlaylist: (String) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (playlists.isEmpty()) {
                    Text("No playlists yet. Create one first!", style = MaterialTheme.typography.bodyMedium)
                } else {
                    playlists.forEach { pl ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylist(pl.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pl.name, fontWeight = FontWeight.Medium)
                                Text(
                                    "${pl.tracks.size} songs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreateNewPlaylist) { Text("New Playlist") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AlbumCard(
    album: Album,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val badgeText = when {
        album.id == "offline-downloads" -> "OFFLINE"
        album.id == "liked-songs" -> "LIKED"
        album.artist == "Playlist" -> "PLAYLIST"
        album.isLocal -> "LOCAL"
        else -> null
    }
    Card(
        modifier = Modifier
            .width(142.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) {
            BorderStroke(1.5.dp, AccentGold.copy(alpha = 0.85f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                CoverArt(
                    url = album.coverUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                if (badgeText != null) {
                    Surface(
                        color = if (badgeText == "LIKED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = album.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.tracks.size} songs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrackRow(
    index: Int,
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isInCustomPlaylist: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                AnimatedEqBars()
            } else {
                Text(
                    text = "$index",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDownloaded) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Saved offline",
                        tint = GreenOn,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.durationMs > 0) {
                    Text(
                        text = "• ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        IconButton(onClick = onToggleLike) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) GreenOn else RedOff,
                modifier = Modifier.size(20.dp)
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                if (isDownloading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    onClick = { menuExpanded = false; onPlayNext() }
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    onClick = { menuExpanded = false; onAddToQueue() }
                )
                if (isInCustomPlaylist) {
                    DropdownMenuItem(
                        text = { Text("Remove from Playlist") },
                        onClick = { menuExpanded = false; onRemoveFromPlaylist() }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Add to Playlist") },
                        onClick = { menuExpanded = false; onAddToPlaylist() }
                    )
                }
                if (track.audioUrl.startsWith("http")) {
                    DropdownMenuItem(
                        text = { Text(if (isDownloaded) "Remove Offline Copy" else "Save Offline") },
                        onClick = { menuExpanded = false; onDownload() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Lyrics / Notes") },
                    onClick = { menuExpanded = false; onOpenLyrics() }
                )
            }
        }
    }
}

@Composable
private fun NowPlayingBar(
    title: String,
    artist: String,
    coverUrl: String,
    isPlaying: Boolean,
    isLiked: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    positionMs: Long,
    durationMs: Long,
    onExpand: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Surface(
            tonalElevation = 12.dp,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.35f)),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(listOf(AccentViolet.copy(alpha = 0.14f), AccentGold.copy(alpha = 0.06f)))
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onExpand)
                ) {
                    CoverArt(
                        url = coverUrl,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Queue", modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onToggleLike) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (isLiked) GreenOn else RedOff,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (shuffleEnabled) GreenOn.copy(alpha = 0.2f) else RedOff.copy(alpha = 0.16f)
                    ) {
                        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(42.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (shuffleEnabled) GreenOn else RedOff,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    IconButton(onClick = onSkipPrevious, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(28.dp))
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) GreenOn else RedOff
                    ) {
                        IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(50.dp)) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(28.dp))
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (repeatMode != Player.REPEAT_MODE_OFF) GreenOn.copy(alpha = 0.2f) else RedOff.copy(alpha = 0.16f)
                    ) {
                        IconButton(onClick = onCycleRepeatMode, modifier = Modifier.size(42.dp)) {
                            Icon(
                                imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) GreenOn else RedOff,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilledTonalButton(
                        onClick = onOpenEq,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFA78BFA).copy(alpha = 0.18f),
                            contentColor = Color(0xFFA78BFA)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("EQ", style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = onOpenSleepTimer,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF38BDF8).copy(alpha = 0.18f),
                            contentColor = Color(0xFF38BDF8)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sleep", style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = onOpenLyrics,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFFBBF24).copy(alpha = 0.18f),
                            contentColor = Color(0xFFFBBF24)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lyrics", style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = onOpenQueue,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFF472B6).copy(alpha = 0.18f),
                            contentColor = Color(0xFFF472B6)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Queue", style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (durationMs > 0L) {
                    Slider(
                        value = positionMs.coerceIn(0L, durationMs).toFloat(),
                        onValueChange = { onSeekTo(it.toLong()) },
                        valueRange = 0f..durationMs.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedNowPlayingDialog(
    state: MusicUiState,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    val isLiked = state.currentTrackId != null && state.likedTrackIds.contains(state.currentTrackId)
    val expTop = if (state.isDarkTheme) MidnightBgTop else LightBgTop
    val expBottom = if (state.isDarkTheme) MidnightBgBottom else LightBgBottom

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(AccentViolet.copy(alpha = 0.28f), expTop, expBottom)))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse")
                    }
                    Text("Now Playing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onAddToPlaylist) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist")
                    }
                }

                CoverArt(
                    url = state.currentCoverUrl,
                    modifier = Modifier
                        .size(260.dp)
                        .clip(RoundedCornerShape(20.dp))
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.currentTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            Text(
                                text = state.currentArtist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onToggleLike) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isLiked) GreenOn else RedOff
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (state.durationMs > 0L) {
                        Slider(
                            value = state.positionMs.coerceIn(0L, state.durationMs).toFloat(),
                            onValueChange = { onSeekTo(it.toLong()) },
                            valueRange = 0f..state.durationMs.toFloat(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatDuration(state.positionMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatDuration(state.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.shuffleEnabled) GreenOn.copy(alpha = 0.2f) else RedOff.copy(alpha = 0.16f)
                        ) {
                            IconButton(onClick = onToggleShuffle) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (state.shuffleEnabled) GreenOn else RedOff
                                )
                            }
                        }
                        IconButton(onClick = onSkipPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(36.dp))
                        }
                        Button(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isPlaying) GreenOn else RedOff,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.size(68.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        IconButton(onClick = onSkipNext) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(36.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (state.repeatMode != Player.REPEAT_MODE_OFF) GreenOn.copy(alpha = 0.2f) else RedOff.copy(alpha = 0.16f)
                        ) {
                            IconButton(onClick = onCycleRepeatMode) {
                                Icon(
                                    imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = "Repeat",
                                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) GreenOn else RedOff
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = onOpenEq) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Equalizer & Speed")
                        }
                        IconButton(onClick = onOpenSleepTimer) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = "Sleep Timer")
                        }
                        IconButton(onClick = onOpenLyrics) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = "Lyrics / Notes")
                        }
                        IconButton(onClick = onOpenQueue) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Queue")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArt(
    url: String,
    modifier: Modifier = Modifier
) {
    if (url.isNotBlank()) {
        AsyncImage(
            model = url,
            contentDescription = "Album cover",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
private fun AnimatedEqBars() {
    val transition = rememberInfiniteTransition(label = "eq")
    val h1 by transition.animateFloat(
        initialValue = 4f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by transition.animateFloat(
        initialValue = 14f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by transition.animateFloat(
        initialValue = 6f,
        targetValue = 15f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(16.dp)
    ) {
        listOf(h1, h2, h3).forEach { barH ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barH.dp)
                    .background(GreenOn, RoundedCornerShape(2.dp))
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
