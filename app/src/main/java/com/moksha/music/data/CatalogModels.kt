package com.moksha.music.data

import kotlinx.serialization.Serializable

@Serializable
data class CatalogResponse(
    val albums: List<AlbumDto> = emptyList()
)

@Serializable
data class AlbumDto(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int? = null,
    val coverUrl: String,
    val tracks: List<TrackDto> = emptyList()
)

@Serializable
data class TrackDto(
    val id: String,
    val title: String,
    val durationMs: Long = 0L,
    val audioUrl: String,
    val lyrics: String = ""
)

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val coverUrl: String,
    val tracks: List<Track>,
    val isLocal: Boolean = false
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationMs: Long,
    val audioUrl: String,
    val coverUrl: String,
    val lyrics: String = ""
)
