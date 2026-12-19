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
    val shuffleEnabled: Boolean = false,
    val repeatMode: String = "off",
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

data class SpotifyArtist(
    val id: String,
    val name: String,
    val imageUrl: String?,
)

data class SpotifySearchResults(
    val tracks: List<SpotifyTrack> = emptyList(),
    val artists: List<SpotifyArtist> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val playlists: List<SpotifyPlaylist> = emptyList(),
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
}

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String?,
    val itemCount: Int,
)

data class SpotifyAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val imageUrl: String?,
    val trackCount: Int,
)

enum class LibraryFilter { PLAYLISTS, ALBUMS, LIKED_SONGS }

enum class SearchFilter { ALL, TRACKS, ARTISTS, ALBUMS, PLAYLISTS }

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
    val searchResults: SpotifySearchResults = SpotifySearchResults(),
    val searchFilter: SearchFilter = SearchFilter.ALL,
    val searchLoading: Boolean = false,
    val playlists: List<SpotifyPlaylist> = emptyList(),
    val albums: List<SpotifyAlbum> = emptyList(),
    val savedTracks: List<SpotifyTrack> = emptyList(),
    val libraryFilter: LibraryFilter = LibraryFilter.PLAYLISTS,
    val libraryLoading: Boolean = false,
    val playlistTracks: List<SpotifyTrack>? = null,
    val selectedAlbum: SpotifyAlbum? = null,
    val albumTracks: List<SpotifyTrack>? = null,
    val selectedArtist: SpotifyArtist? = null,
    val artistAlbums: List<SpotifyAlbum>? = null,
    val selectedPlaylist: SpotifyPlaylist? = null,
    val queueTracks: List<SpotifyTrack> = emptyList(),
    val priorityQueue: List<SpotifyTrack> = emptyList(),
    val queueLoading: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: String = "off",
    val message: String? = null,
)
