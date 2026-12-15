package com.moksha.music

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.moksha.music.ui.MusicScreen
import com.moksha.music.ui.MusicViewModel
import com.moksha.music.ui.theme.MokshaMusicTheme
import com.thraitha.granthalu.ui.MainScreen as GranthaluMainScreen
import com.thraitha.granthalu.ui.MainViewModel as GranthaluViewModel
import com.thraitha.granthalu.ui.ThraithaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels()
    private val granthaluViewModel: GranthaluViewModel by viewModels()
    private var showGranthaluAi by mutableStateOf(false)
    private var pendingLocalAlbumName: String = "My Local Album"

    private val recordVoicePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            granthaluViewModel.startVoiceInput()
        }
    }

    private val pickGranthaluDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            granthaluViewModel.uploadBookUri(uri)
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional for playback */ }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.scanDeviceAudio()
        }
    }

    private val pickAudioFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addLocalAlbumFromUris(pendingLocalAlbumName, uris)
        }
    }

    private val pickVideoFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.extractAudioFromVideos(uris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showGranthaluAi = intent?.getBooleanExtra("open_granthalu", false) == true
        granthaluViewModel.onAudioWillPlay = {
            if (viewModel.uiState.value.isPlaying) {
                viewModel.togglePlayPause()
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, true)
        requestNotificationPermissionIfNeeded()
        autoScanDeviceAudioIfPermitted()

        setContent {
            val state by viewModel.uiState.collectAsState()
            SideEffect {
                val barColor = if (state.isDarkTheme) {
                    AndroidColor.parseColor("#0A0C12")
                } else {
                    AndroidColor.parseColor("#F8FAFC")
                }
                @Suppress("DEPRECATION")
                window.statusBarColor = if (state.isDarkTheme) {
                    AndroidColor.parseColor("#141126")
                } else {
                    AndroidColor.parseColor("#EDE9FE")
                }
                @Suppress("DEPRECATION")
                window.navigationBarColor = barColor
                val insetsController = WindowInsetsControllerCompat(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !state.isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !state.isDarkTheme
            }
            MokshaMusicTheme(darkTheme = state.isDarkTheme) {
                MusicScreen(
                    state = state,
                    onToggleTheme = viewModel::toggleTheme,
                    onSelectAlbum = viewModel::selectAlbum,
                    onPlayTrack = viewModel::playAlbumTrack,
                    onPlaySingleTrack = viewModel::playSingleTrack,
                    onPlayShuffled = viewModel::playShuffled,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeatMode = viewModel::cycleRepeatMode,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onRefresh = viewModel::loadCatalog,
                    onClearCache = viewModel::clearAudioCache,
                    onClearOfflineDownloads = viewModel::clearAllOfflineDownloads,
                    onScanDeviceAudio = ::handleScanDeviceAudio,
                    onPickLocalAudioFiles = { albumName ->
                        pendingLocalAlbumName = albumName
                        pickAudioFilesLauncher.launch(arrayOf("audio/*"))
                    },
                    onExtractAudioFromVideos = {
                        pickVideoFilesLauncher.launch(arrayOf("video/*"))
                    },
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onToggleLike = viewModel::toggleLike,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onDownloadTrack = viewModel::downloadTrack,
                    onDownloadAlbum = viewModel::downloadAlbum,
                    onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                    onSetEqPreset = viewModel::setEqPreset,
                    onStartSleepTimer = viewModel::startSleepTimer,
                    onSleepAfterCurrentTrack = viewModel::setSleepAfterCurrentTrack,
                    onSaveCustomLyrics = viewModel::saveCustomLyrics,
                    onDismissStatus = viewModel::clearStatusMessage,
                    showGranthaluAi = showGranthaluAi,
                    onOpenGranthaluAi = { showGranthaluAi = true },
                    onCloseGranthaluAi = { showGranthaluAi = false },
                    granthaluContent = {
                        ThraithaTheme(darkTheme = state.isDarkTheme) {
                            GranthaluMainScreen(
                                vm = granthaluViewModel,
                                isDarkTheme = state.isDarkTheme,
                                onToggleTheme = viewModel::toggleTheme,
                                onRequestAudioAndStartVoice = {
                                    val hasAudio = ContextCompat.checkSelfPermission(
                                        this, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasAudio) {
                                        granthaluViewModel.startVoiceInput()
                                    } else {
                                        recordVoicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onPickUploadFile = {
                                    pickGranthaluDocumentLauncher.launch(arrayOf("application/pdf", "text/plain"))
                                },
                                onBackToMusic = { showGranthaluAi = false }
                            )
                        }
                    }
                )
            }
        }
    }

    private fun autoScanDeviceAudioIfPermitted() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.scanDeviceAudio()
        }
    }

    private fun handleScanDeviceAudio() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            permission
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.scanDeviceAudio()
        } else {
            audioPermissionLauncher.launch(permission)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
