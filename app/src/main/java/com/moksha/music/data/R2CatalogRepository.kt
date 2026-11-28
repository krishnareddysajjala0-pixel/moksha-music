package com.moksha.music.data

import com.moksha.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

sealed interface CatalogResult {
    data class Success(val albums: List<Album>, val isDemoData: Boolean) : CatalogResult
    data class Error(val message: String, val fallbackAlbums: List<Album>) : CatalogResult
}

/**
 * Fetches album & track metadata from Cloudflare R2 (`<R2_BASE_URL>/catalog.json`).
 * Falls back to sample metadata if R2_BASE_URL has not been configured yet.
 */
class R2CatalogRepository(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = BuildConfig.R2_BASE_URL
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchCatalog(): CatalogResult = withContext(Dispatchers.IO) {
        val normalizedBase = baseUrl.trimEnd('/')
        if (normalizedBase.contains("pub-your-bucket-id.r2.dev")) {
            return@withContext CatalogResult.Success(
                albums = demoAlbums(),
                isDemoData = true
            )
        }

        val request = Request.Builder()
            .url("$normalizedBase/catalog.json")
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext CatalogResult.Error(
                        message = "Failed to load catalog from R2 (HTTP ${response.code})",
                        fallbackAlbums = demoAlbums()
                    )
                }
                val body = response.body?.string()
                    ?: throw IOException("Empty catalog response")
                val parsed = json.decodeFromString<CatalogResponse>(body)
                val albums = parsed.albums.map { albumDto ->
                    val resolvedCover = resolveUrl(normalizedBase, albumDto.coverUrl)
                    Album(
                        id = albumDto.id,
                        title = albumDto.title,
                        artist = albumDto.artist,
                        year = albumDto.year,
                        coverUrl = resolvedCover,
                        tracks = albumDto.tracks.map { trackDto ->
                            Track(
                                id = trackDto.id,
                                title = trackDto.title,
                                artist = albumDto.artist,
                                albumTitle = albumDto.title,
                                durationMs = trackDto.durationMs,
                                audioUrl = resolveUrl(normalizedBase, trackDto.audioUrl),
                                coverUrl = resolvedCover,
                                lyrics = trackDto.lyrics
                            )
                        }
                    )
                }
                CatalogResult.Success(albums = albums, isDemoData = false)
            }
        } catch (e: Exception) {
            CatalogResult.Error(
                message = e.localizedMessage ?: "Unable to reach Cloudflare R2",
                fallbackAlbums = demoAlbums()
            )
        }
    }

    private fun resolveUrl(base: String, path: String): String {
        return if (path.startsWith("http://") || path.startsWith("https://")) {
            path
        } else {
            "$base/${path.trimStart('/')}"
        }
    }

    private fun demoAlbums(): List<Album> = listOf(
        Album(
            id = "demo-album-01",
            title = "Moksha Demo Sessions",
            artist = "Configure R2_BASE_URL to stream your own",
            year = 2026,
            coverUrl = "",
            tracks = listOf(
                Track(
                    id = "demo-1",
                    title = "SoundHelix Demo Track 1",
                    artist = "Demo Artist",
                    albumTitle = "Moksha Demo Sessions",
                    durationMs = 372000L,
                    audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
                    coverUrl = ""
                ),
                Track(
                    id = "demo-2",
                    title = "SoundHelix Demo Track 2",
                    artist = "Demo Artist",
                    albumTitle = "Moksha Demo Sessions",
                    durationMs = 425000L,
                    audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
                    coverUrl = ""
                )
            )
        )
    )
}
