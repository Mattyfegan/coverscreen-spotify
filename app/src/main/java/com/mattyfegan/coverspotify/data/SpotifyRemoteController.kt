package com.mattyfegan.coverspotify.data

import android.content.Context
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.protocol.client.Subscription
import com.spotify.protocol.types.Image
import com.spotify.protocol.types.PlayerState

class SpotifyRemoteController(
    context: Context,
    private val clientId: String,
    private val redirectUri: String,
    private val onPlayerState: (PlayerSnapshot) -> Unit,
    private val onConnectionChanged: (Boolean, String?) -> Unit,
) {
    private val appContext = context.applicationContext
    private var remote: SpotifyAppRemote? = null
    private var playerSubscription: Subscription<PlayerState>? = null
    private var currentTrackUri: String? = null
    private var pendingTrackUri: String? = null
    private var isConnecting = false

    fun connect() {
        if (clientId.isBlank()) {
            onConnectionChanged(false, "Add your Spotify client ID to local.properties.")
            return
        }
        if (remote?.isConnected == true || isConnecting) return

        isConnecting = true
        SpotifyAppRemote.disconnect(remote)
        val params = ConnectionParams.Builder(clientId)
            .setRedirectUri(redirectUri)
            .showAuthView(true)
            .build()
        SpotifyAppRemote.connect(
            appContext,
            params,
            object : Connector.ConnectionListener {
                override fun onConnected(spotifyAppRemote: SpotifyAppRemote) {
                    isConnecting = false
                    remote = spotifyAppRemote
                    onConnectionChanged(true, null)
                    subscribeToPlayer()
                    pendingTrackUri?.let { uri ->
                        pendingTrackUri = null
                        playConnected(uri)
                    }
                }

                override fun onFailure(error: Throwable) {
                    isConnecting = false
                    remote = null
                    onConnectionChanged(false, error.message ?: "Could not connect to Spotify.")
                }
            },
        )
    }

    fun disconnect() {
        playerSubscription?.let { if (!it.isCanceled) it.cancel() }
        playerSubscription = null
        SpotifyAppRemote.disconnect(remote)
        remote = null
        isConnecting = false
        currentTrackUri = null
        onConnectionChanged(false, null)
    }

    fun togglePlayback(isPlaying: Boolean) {
        val player = connectedRemote()?.playerApi ?: return
        val command = if (isPlaying) player.pause() else player.resume()
        command.setErrorCallback { onConnectionChanged(false, it.message) }
    }

    fun skipNext() {
        connectedRemote()?.playerApi?.skipNext()
            ?.setErrorCallback { onConnectionChanged(false, it.message) }
    }

    fun skipPrevious() {
        connectedRemote()?.playerApi?.skipPrevious()
            ?.setErrorCallback { onConnectionChanged(false, it.message) }
    }

    fun seekTo(positionMs: Long) {
        connectedRemote()?.playerApi?.seekTo(positionMs.coerceAtLeast(0))
            ?.setErrorCallback { onConnectionChanged(false, it.message) }
    }

    fun play(uri: String) {
        if (uri.isBlank()) return
        if (connectedRemote() == null) {
            pendingTrackUri = uri
            connect()
            return
        }
        playConnected(uri)
    }

    private fun playConnected(uri: String) {
        connectedRemote()?.playerApi?.play(uri)
            ?.setErrorCallback {
                onConnectionChanged(false, it.message ?: "Could not start this track in Spotify.")
            }
    }

    private fun connectedRemote(): SpotifyAppRemote? =
        remote?.takeIf { it.isConnected }

    private fun subscribeToPlayer() {
        val appRemote = connectedRemote() ?: return
        playerSubscription = appRemote.playerApi.subscribeToPlayerState()
            .setEventCallback { playerState -> publish(playerState, appRemote) }
            .setErrorCallback { error ->
                onConnectionChanged(false, error.message ?: "Lost the Spotify player connection.")
            } as Subscription<PlayerState>
    }

    private fun publish(playerState: PlayerState, appRemote: SpotifyAppRemote) {
        val track = playerState.track ?: return
        val uri = track.uri.orEmpty()
        val snapshot = PlayerSnapshot(
            trackUri = uri,
            title = track.name.orEmpty(),
            artist = track.artists?.joinToString(", ") { it.name }.orEmpty()
                .ifBlank { track.artist?.name.orEmpty() },
            album = track.album?.name.orEmpty(),
            durationMs = track.duration,
            positionMs = playerState.playbackPosition,
            isPlaying = !playerState.isPaused,
        )
        onPlayerState(snapshot)

        if (uri.isNotBlank() && uri != currentTrackUri) {
            currentTrackUri = uri
            appRemote.imagesApi
                .getImage(track.imageUri, Image.Dimension.LARGE)
                .setResultCallback { bitmap ->
                    if (currentTrackUri == uri) onPlayerState(snapshot.copy(art = bitmap))
                }
                .setErrorCallback { /* Keep the player usable without artwork. */ }
        }
    }
}
