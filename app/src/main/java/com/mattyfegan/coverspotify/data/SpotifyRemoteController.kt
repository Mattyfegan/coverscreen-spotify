package com.mattyfegan.coverspotify.data

import android.content.Context
import android.graphics.Bitmap
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.protocol.client.Subscription
import com.spotify.protocol.types.Image
import com.spotify.protocol.types.PlayerState
import com.spotify.protocol.types.Repeat

class SpotifyRemoteController(
    context: Context,
    private val clientId: String,
    private val redirectUri: String,
    private val onPlayerState: (PlayerSnapshot) -> Unit,
    private val onConnectionChanged: (Boolean, String?) -> Unit,
) {
    private sealed interface PendingCommand {
        data class Play(val uri: String) : PendingCommand
        data class Toggle(val isPlaying: Boolean) : PendingCommand
        data object Next : PendingCommand
        data object Previous : PendingCommand
        data class Seek(val positionMs: Long) : PendingCommand
        data class Shuffle(val enabled: Boolean) : PendingCommand
        data class RepeatMode(val mode: String) : PendingCommand
        data class ShufflePlay(val uri: String) : PendingCommand
    }

    private val appContext = context.applicationContext
    private var remote: SpotifyAppRemote? = null
    private var playerSubscription: Subscription<PlayerState>? = null
    private var currentTrackUri: String? = null
    private var currentTrackArt: Bitmap? = null
    private var pendingCommand: PendingCommand? = null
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
                    pendingCommand?.let { command ->
                        pendingCommand = null
                        runCommand(spotifyAppRemote, command)
                    }
                }

                override fun onFailure(error: Throwable) {
                    isConnecting = false
                    remote = null
                    pendingCommand = null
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
        currentTrackArt = null
        onConnectionChanged(false, null)
    }

    fun togglePlayback(isPlaying: Boolean) {
        dispatch(PendingCommand.Toggle(isPlaying))
    }

    fun skipNext() {
        dispatch(PendingCommand.Next)
    }

    fun skipPrevious() {
        dispatch(PendingCommand.Previous)
    }

    fun seekTo(positionMs: Long) {
        dispatch(PendingCommand.Seek(positionMs.coerceAtLeast(0)))
    }

    fun play(uri: String) {
        if (uri.isBlank()) return
        dispatch(PendingCommand.Play(uri))
    }

    fun setShuffle(enabled: Boolean) {
        dispatch(PendingCommand.Shuffle(enabled))
    }

    fun setRepeatMode(mode: String) {
        dispatch(PendingCommand.RepeatMode(mode))
    }

    fun shufflePlay(uri: String) {
        if (uri.isBlank()) return
        dispatch(PendingCommand.ShufflePlay(uri))
    }

    private fun dispatch(command: PendingCommand) {
        val appRemote = connectedRemote()
        if (appRemote == null) {
            pendingCommand = command
            connect()
        } else {
            runCommand(appRemote, command)
        }
    }

    private fun runCommand(appRemote: SpotifyAppRemote, command: PendingCommand) {
        val player = appRemote.playerApi
        val onError = { error: Throwable ->
            onConnectionChanged(
                false,
                error.message ?: "Spotify could not perform that playback command.",
            )
        }
        when (command) {
            is PendingCommand.Play -> player.play(command.uri).setErrorCallback(onError)
            is PendingCommand.Toggle -> {
                if (command.isPlaying) player.pause().setErrorCallback(onError)
                else player.resume().setErrorCallback(onError)
            }
            PendingCommand.Next -> player.skipNext().setErrorCallback(onError)
            PendingCommand.Previous -> player.skipPrevious().setErrorCallback(onError)
            is PendingCommand.Seek -> player.seekTo(command.positionMs).setErrorCallback(onError)
            is PendingCommand.Shuffle -> player.setShuffle(command.enabled).setErrorCallback(onError)
            is PendingCommand.RepeatMode -> {
                val repeatMode = when (command.mode) {
                    "context" -> Repeat.ALL
                    "track" -> Repeat.ONE
                    else -> Repeat.OFF
                }
                player.setRepeat(repeatMode).setErrorCallback(onError)
            }
            is PendingCommand.ShufflePlay -> {
                player.setShuffle(true)
                    .setResultCallback { player.play(command.uri).setErrorCallback(onError) }
                    .setErrorCallback(onError)
            }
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
        val changedTrack = uri.isNotBlank() && uri != currentTrackUri
        if (changedTrack) {
            currentTrackUri = uri
            currentTrackArt = null
        }
        val snapshot = PlayerSnapshot(
            trackUri = uri,
            title = track.name.orEmpty(),
            artist = track.artists?.joinToString(", ") { it.name }.orEmpty()
                .ifBlank { track.artist?.name.orEmpty() },
            album = track.album?.name.orEmpty(),
            durationMs = track.duration,
            positionMs = playerState.playbackPosition,
            isPlaying = !playerState.isPaused,
            art = currentTrackArt,
            shuffleEnabled = playerState.playbackOptions?.isShuffling ?: false,
            repeatMode = when (playerState.playbackOptions?.repeatMode) {
                Repeat.ALL -> "context"
                Repeat.ONE -> "track"
                else -> "off"
            },
        )
        onPlayerState(snapshot)

        if (changedTrack) {
            appRemote.imagesApi
                .getImage(track.imageUri, Image.Dimension.LARGE)
                .setResultCallback { bitmap ->
                    if (currentTrackUri == uri) {
                        currentTrackArt = bitmap
                        onPlayerState(snapshot.copy(art = bitmap))
                    }
                }
                .setErrorCallback { /* Keep the player usable without artwork. */ }
        }
    }
}
