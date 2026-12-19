package com.mattyfegan.coverspotify.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mattyfegan.coverspotify.BuildConfig
import com.mattyfegan.coverspotify.data.AppSection
import com.mattyfegan.coverspotify.data.LibraryFilter
import com.mattyfegan.coverspotify.data.LyricsDocument
import com.mattyfegan.coverspotify.data.LyricsRepository
import com.mattyfegan.coverspotify.data.SearchFilter
import com.mattyfegan.coverspotify.data.PlayerSnapshot
import com.mattyfegan.coverspotify.data.PlayerUiState
import com.mattyfegan.coverspotify.data.SpotifyApi
import com.mattyfegan.coverspotify.data.SpotifyAlbum
import com.mattyfegan.coverspotify.data.SpotifyArtist
import com.mattyfegan.coverspotify.data.SpotifyAuth
import com.mattyfegan.coverspotify.data.SpotifyPlaylist
import com.mattyfegan.coverspotify.data.SpotifyRemoteController
import com.mattyfegan.coverspotify.data.SpotifySearchResults
import com.mattyfegan.coverspotify.data.SpotifyTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val auth = SpotifyAuth(
        application,
        BuildConfig.SPOTIFY_CLIENT_ID,
        BuildConfig.SPOTIFY_REDIRECT_URI,
    )
    private val api = SpotifyApi(auth)
    private val lyricsRepository = LyricsRepository(application)
    private val remote = SpotifyRemoteController(
        context = application,
        clientId = BuildConfig.SPOTIFY_CLIENT_ID,
        redirectUri = BuildConfig.SPOTIFY_REDIRECT_URI,
        onPlayerState = ::onPlayerState,
        onConnectionChanged = ::onConnectionChanged,
    )

    private val mutableState = MutableStateFlow(
        PlayerUiState(webAuthorized = auth.isSignedIn()),
    )
    val state: StateFlow<PlayerUiState> = mutableState.asStateFlow()
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null

    fun connectRemote() = remote.connect()

    fun disconnectRemote() = remote.disconnect()

    fun authorizationUri(): Uri? {
        val uri = auth.authorizationUri()
        if (uri == null) showMessage("Set spotifyClientId in local.properties first.")
        return uri
    }

    fun handleAuthorizationRedirect(uri: Uri) {
        viewModelScope.launch {
            runCatching { auth.handleRedirect(uri) }
                .onSuccess {
                    mutableState.update { it.copy(webAuthorized = true, message = "Spotify connected.") }
                    loadLibrary()
                    state.value.player?.let(::loadLyrics)
                }
                .onFailure { showMessage(it.message ?: "Spotify sign-in failed.") }
        }
    }

    fun signOut() {
        auth.signOut()
        mutableState.update {
            it.copy(
                webAuthorized = false,
                playlists = emptyList(),
                albums = emptyList(),
                savedTracks = emptyList(),
                libraryLoading = false,
                playlistTracks = null,
                selectedAlbum = null,
                albumTracks = null,
                selectedArtist = null,
                artistAlbums = null,
                selectedPlaylist = null,
                searchResults = SpotifySearchResults(),
                message = "Spotify account disconnected.",
            )
        }
    }

    fun setSection(section: AppSection) {
        mutableState.update { it.copy(section = section, showLyrics = false) }
        if (section == AppSection.LIBRARY && state.value.webAuthorized) loadLibrary()
    }

    fun setSearchFilter(filter: SearchFilter) {
        mutableState.update { it.copy(searchFilter = filter) }
    }

    fun setShowLyrics(show: Boolean) {
        mutableState.update { it.copy(showLyrics = show) }
    }

    fun search(query: String) {
        mutableState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank() || !state.value.webAuthorized) {
            mutableState.update {
                it.copy(searchResults = SpotifySearchResults(), searchLoading = false)
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300)
            mutableState.update { it.copy(searchLoading = true) }
            runCatching { api.search(query) }
                .onSuccess { results ->
                    mutableState.update { it.copy(searchResults = results, searchLoading = false) }
                }
                .onFailure {
                    mutableState.update { it.copy(searchLoading = false) }
                    showMessage(it.message ?: "Spotify search failed.")
                }
        }
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        mutableState.update {
            it.copy(
                libraryFilter = filter,
                selectedPlaylist = null,
                playlistTracks = null,
                selectedAlbum = null,
                albumTracks = null,
                selectedArtist = null,
                artistAlbums = null,
            )
        }
        loadLibrary(filter)
    }

    fun loadLibrary(filter: LibraryFilter = state.value.libraryFilter) {
        if (!state.value.webAuthorized) return
        mutableState.update { it.copy(libraryLoading = true) }
        viewModelScope.launch {
            when (filter) {
                LibraryFilter.PLAYLISTS -> runCatching { api.playlists() }
                    .onSuccess { playlists ->
                        mutableState.update { current ->
                            if (current.libraryFilter == filter) {
                                current.copy(playlists = playlists, libraryLoading = false)
                            } else current
                        }
                    }
                    .onFailure { handleLibraryLoadFailure(filter, it) }
                LibraryFilter.ALBUMS -> runCatching { api.albums() }
                    .onSuccess { albums ->
                        mutableState.update { current ->
                            if (current.libraryFilter == filter) {
                                current.copy(albums = albums, libraryLoading = false)
                            } else current
                        }
                    }
                    .onFailure { handleLibraryLoadFailure(filter, it) }
                LibraryFilter.LIKED_SONGS -> runCatching { api.savedTracks() }
                    .onSuccess { tracks ->
                        mutableState.update { current ->
                            if (current.libraryFilter == filter) {
                                current.copy(savedTracks = tracks, libraryLoading = false)
                            } else current
                        }
                    }
                    .onFailure { handleLibraryLoadFailure(filter, it) }
            }
        }
    }

    private fun handleLibraryLoadFailure(filter: LibraryFilter, error: Throwable) {
        mutableState.update { current ->
            if (current.libraryFilter == filter) current.copy(libraryLoading = false) else current
        }
        showMessage(error.message ?: "Could not load your library.")
    }

    fun openPlaylist(playlist: SpotifyPlaylist) {
        mutableState.update {
            it.copy(
                selectedPlaylist = playlist,
                playlistTracks = null,
                selectedAlbum = null,
                albumTracks = null,
                selectedArtist = null,
                artistAlbums = null,
            )
        }
        viewModelScope.launch {
            runCatching { api.playlistTracks(playlist.id) }
                .onSuccess { tracks ->
                    mutableState.update {
                        if (it.selectedPlaylist?.id == playlist.id) it.copy(playlistTracks = tracks) else it
                    }
                }
                .onFailure { showMessage(it.message ?: "Could not open this playlist.") }
        }
    }

    fun openAlbum(album: SpotifyAlbum) {
        mutableState.update {
            it.copy(
                selectedAlbum = album,
                albumTracks = null,
                selectedPlaylist = null,
                playlistTracks = null,
                selectedArtist = null,
                artistAlbums = null,
            )
        }
        viewModelScope.launch {
            runCatching { api.albumTracks(album.id) }
                .onSuccess { tracks ->
                    mutableState.update {
                        if (it.selectedAlbum?.id == album.id) it.copy(albumTracks = tracks) else it
                    }
                }
                .onFailure { showMessage(it.message ?: "Could not open this album.") }
        }
    }

    fun openArtist(artist: SpotifyArtist) {
        mutableState.update {
            it.copy(
                section = AppSection.LIBRARY,
                selectedArtist = artist,
                artistAlbums = null,
                selectedAlbum = null,
                albumTracks = null,
                selectedPlaylist = null,
                playlistTracks = null,
            )
        }
        viewModelScope.launch {
            runCatching { api.artistAlbums(artist.id) }
                .onSuccess { albums ->
                    mutableState.update {
                        if (it.selectedArtist?.id == artist.id) it.copy(artistAlbums = albums) else it
                    }
                }
                .onFailure { showMessage(it.message ?: "Could not open this artist.") }
        }
    }

    fun closePlaylist() {
        mutableState.update {
            it.copy(
                selectedPlaylist = null,
                playlistTracks = null,
                selectedAlbum = null,
                albumTracks = null,
                selectedArtist = null,
                artistAlbums = null,
            )
        }
    }

    fun addTrackToPlaylist(track: SpotifyTrack, playlist: SpotifyPlaylist) {
        viewModelScope.launch {
            runCatching { api.addTrackToPlaylist(playlist.id, track.uri) }
                .onSuccess { showMessage("Added to ${playlist.name}.") }
                .onFailure { showMessage(it.message ?: "Could not add the track.") }
        }
    }

    fun playTrack(track: SpotifyTrack) {
        remote.play(track.uri)
        setSection(AppSection.PLAYER)
    }

    fun togglePlayback() = remote.togglePlayback(state.value.player?.isPlaying == true)

    fun skipNext() = remote.skipNext()

    fun skipPrevious() = remote.skipPrevious()

    fun seekTo(positionMs: Long) = remote.seekTo(positionMs)

    fun clearMessage() {
        mutableState.update { it.copy(message = null) }
    }

    private fun onConnectionChanged(connected: Boolean, error: String?) {
        mutableState.update {
            it.copy(
                connected = connected,
                player = if (connected) it.player else null,
                message = error ?: it.message,
            )
        }
    }

    private fun onPlayerState(player: PlayerSnapshot) {
        val changedTrack = state.value.player?.trackUri != player.trackUri
        mutableState.update {
            it.copy(
                connected = true,
                player = player,
                lyrics = if (changedTrack) null else it.lyrics,
                lyricsLoading = if (changedTrack) true else it.lyricsLoading,
                showLyrics = if (changedTrack) false else it.showLyrics,
            )
        }
        if (changedTrack) loadLyrics(player)
    }

    private fun loadLyrics(player: PlayerSnapshot) {
        if (player.trackUri.isBlank()) return
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            val result: LyricsDocument? = runCatching {
                lyricsRepository.lyricsFor(
                    trackUri = player.trackUri,
                    title = player.title,
                    artist = player.artist,
                    album = player.album,
                    durationMs = player.durationMs,
                )
            }.getOrNull()
            if (state.value.player?.trackUri == player.trackUri) {
                mutableState.update { it.copy(lyrics = result, lyricsLoading = false) }
            }
        }
    }

    private fun showMessage(message: String) {
        mutableState.update { it.copy(message = message) }
    }

    override fun onCleared() {
        remote.disconnect()
        super.onCleared()
    }
}
