package com.mattyfegan.coverspotify.data

import android.graphics.Bitmap

data class PlayerSnapshot(
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val art: Bitmap? = null,
)

data class LyricsLine(val timeMs: Long, val text: String)

data class LyricsDocument(
    val synced: List<LyricsLine>,
    val plain: String?,
    val durationMs: Long = 0L,
)

data class SpotifyTrack(
    val uri: String,
    val name: String,
    val artist: String,
    val album: String,
    val imageUrl: String?,
)

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String?,
    val itemCount: Int,
)

enum class AppSection { PLAYER, SEARCH, LIBRARY }

data class PlayerUiState(
    val connected: Boolean = false,
    val webAuthorized: Boolean = false,
    val player: PlayerSnapshot? = null,
    val lyrics: LyricsDocument? = null,
    val lyricsLoading: Boolean = false,
    val showLyrics: Boolean = false,
    val section: AppSection = AppSection.PLAYER,
    val searchQuery: String = "",
    val searchResults: List<SpotifyTrack> = emptyList(),
    val searchLoading: Boolean = false,
    val playlists: List<SpotifyPlaylist> = emptyList(),
    val playlistTracks: List<SpotifyTrack>? = null,
    val selectedPlaylist: SpotifyPlaylist? = null,
    val message: String? = null,
)
