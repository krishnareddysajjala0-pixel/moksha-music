package com.moksha.music

import android.app.Application
import com.moksha.music.data.LibraryRepository
import com.moksha.music.data.LocalAudioRepository
import com.moksha.music.data.OfflineDownloadManager
import com.moksha.music.data.R2CatalogRepository
import com.moksha.music.data.VideoAudioExtractor
import com.moksha.music.player.AudioCacheManager
import com.moksha.music.player.AudioEffectsManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MokshaMusicApp : Application() {

    lateinit var httpClient: OkHttpClient
        private set

    lateinit var audioCacheManager: AudioCacheManager
        private set

    lateinit var catalogRepository: R2CatalogRepository
        private set

    lateinit var localAudioRepository: LocalAudioRepository
        private set

    lateinit var libraryRepository: LibraryRepository
        private set

    lateinit var offlineDownloadManager: OfflineDownloadManager
        private set

    lateinit var audioEffectsManager: AudioEffectsManager
        private set

    lateinit var videoAudioExtractor: VideoAudioExtractor
        private set

    override fun onCreate() {
        super.onCreate()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        audioCacheManager = AudioCacheManager(this, httpClient)
        catalogRepository = R2CatalogRepository(httpClient)
        localAudioRepository = LocalAudioRepository(this)
        libraryRepository = LibraryRepository(this)
        offlineDownloadManager = OfflineDownloadManager(this, httpClient)
        audioEffectsManager = AudioEffectsManager()
        videoAudioExtractor = VideoAudioExtractor(this)
    }
}
