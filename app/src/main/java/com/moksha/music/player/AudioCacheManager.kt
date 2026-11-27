package com.moksha.music.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.io.File

/**
 * Manages the bounded on-device audio stream cache (512 MB LRU) so replayed songs
 * do not re-download from Cloudflare R2.
 */
@OptIn(UnstableApi::class)
class AudioCacheManager(
    context: Context,
    httpClient: OkHttpClient
) {
    private val cacheDir = File(context.cacheDir, "audio_stream_cache")
    private val maxCacheBytes = 512L * 1024L * 1024L // 512 MB

    private val databaseProvider = StandaloneDatabaseProvider(context)
    val simpleCache: SimpleCache = SimpleCache(
        cacheDir,
        LeastRecentlyUsedCacheEvictor(maxCacheBytes),
        databaseProvider
    )

    private val upstreamFactory = OkHttpDataSource.Factory(httpClient)

    val cacheDataSourceFactory: DataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /**
     * Handles both remote HTTPS streams (via CacheDataSource + OkHttp) and
     * local content:// or file:// URIs (via DefaultDataSource).
     */
    val mediaDataSourceFactory: DataSource.Factory = DefaultDataSource.Factory(
        context,
        cacheDataSourceFactory
    )

    fun getCacheSizeBytes(): Long = simpleCache.cacheSpace

    fun clearCache() {
        simpleCache.keys.toList().forEach { key ->
            simpleCache.removeResource(key)
        }
    }

    fun release() {
        simpleCache.release()
    }
}
