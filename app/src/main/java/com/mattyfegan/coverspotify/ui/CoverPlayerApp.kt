package com.mattyfegan.coverspotify.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mattyfegan.coverspotify.data.AppSection
import com.mattyfegan.coverspotify.data.LibraryFilter
import com.mattyfegan.coverspotify.data.LrcParser
import com.mattyfegan.coverspotify.data.PlayerSnapshot
import com.mattyfegan.coverspotify.data.PlayerUiState
import com.mattyfegan.coverspotify.data.SpotifyAlbum
import com.mattyfegan.coverspotify.data.SearchFilter
import com.mattyfegan.coverspotify.data.SpotifyArtist
import com.mattyfegan.coverspotify.data.SpotifyPlaylist
import com.mattyfegan.coverspotify.data.SpotifyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.abs

private val Ink = Color(0xFF10110E)
private val Lime = Color(0xFFD8FF69)
private val MutedWhite = Color(0xBFFFFFFF)

@Composable
fun CoverPlayerApp(
    viewModel: PlayerViewModel,
    onSpotifyLogin: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingTrack by remember { mutableStateOf<SpotifyTrack?>(null) }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(2_800)
            viewModel.clearMessage()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime,
            onPrimary = Ink,
            background = Ink,
            surface = Color(0xFF1B1D18),
            onSurface = Color.White,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AlbumArtBackdrop(state.player?.art)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Black.copy(alpha = 0.28f),
                            0.45f to Color.Black.copy(alpha = 0.38f),
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
                ),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Header(
                    connected = state.connected,
                    webAuthorized = state.webAuthorized,
                    onConnectRemote = viewModel::connectRemote,
                    onSpotifyLogin = onSpotifyLogin,
                )
                MainContent(
                    state = state,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onSearch = viewModel::search,
                    onSearchFilter = viewModel::setSearchFilter,
                    onPlayTrack = viewModel::playTrack,
                    onAddTrack = { pendingTrack = it },
                    onOpenPlaylist = viewModel::openPlaylist,
                    onOpenAlbum = viewModel::openAlbum,
                    onOpenArtist = viewModel::openArtist,
                    onClosePlaylist = viewModel::closePlaylist,
                    onLibraryFilter = viewModel::setLibraryFilter,
                    onConnectRemote = viewModel::connectRemote,
                    onSpotifyLogin = onSpotifyLogin,
                )
                if (state.section == AppSection.PLAYER) {
                    PlayerControls(
                        player = state.player,
                        lyricsAvailable = state.lyrics?.let {
                            it.synced.isNotEmpty() || !it.plain.isNullOrBlank()
                        } == true,
                        showLyrics = state.showLyrics,
                        onToggleLyrics = { viewModel.setShowLyrics(!state.showLyrics) },
                        onTogglePlayback = viewModel::togglePlayback,
                        onNext = viewModel::skipNext,
                        onPrevious = viewModel::skipPrevious,
                        onSeek = viewModel::seekTo,
                    )
                }
                BottomNavigation(
                    selected = state.section,
                    onSelect = viewModel::setSection,
                )
            }

            state.message?.let { message ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 54.dp, start = 16.dp, end = 16.dp),
                    color = Color(0xEE20221D),
                    shape = RoundedCornerShape(18.dp),
                    tonalElevation = 8.dp,
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            pendingTrack?.let { track ->
                AddToPlaylistDialog(
                    track = track,
                    playlists = state.playlists,
                    onDismiss = { pendingTrack = null },
                    onChoose = { playlist ->
                        viewModel.addTrackToPlaylist(track, playlist)
                        pendingTrack = null
                    },
                )
            }
        }
    }
}

@Composable
private fun AlbumArtBackdrop(bitmap: Bitmap?) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF394238), Ink)))) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().blur(36.dp).graphicsLayer {
                    scaleX = 1.18f
                    scaleY = 1.18f
                },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Header(
    connected: Boolean,
    webAuthorized: Boolean,
    onConnectRemote: () -> Unit,
    onSpotifyLogin: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(9.dp)
                    .clip(CircleShape)
                    .background(if (connected) Lime else Color(0xFF9A9A90)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (connected) "CONNECTED" else "COVER PLAYER",
                style = MaterialTheme.typography.labelSmall,
                color = MutedWhite,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!connected) {
                TextButton(
                    onClick = onConnectRemote,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 8.dp,
                        vertical = 0.dp,
                    ),
                ) {
                    Text("CONNECT", color = Lime, fontSize = 10.sp, letterSpacing = 0.8.sp)
                }
            }
            if (!webAuthorized) {
                TextButton(
                    onClick = onSpotifyLogin,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 8.dp,
                        vertical = 0.dp,
                    ),
                ) {
                    Text("SIGN IN", color = Lime, fontSize = 10.sp, letterSpacing = 0.8.sp)
                }
            }
            if (connected && webAuthorized) {
                Text(
                    "SPOTIFY",
                    color = MutedWhite,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.5.sp,
                )
            }
        }
    }
}

@Composable
private fun MainContent(
    state: PlayerUiState,
    modifier: Modifier,
    onSearch: (String) -> Unit,
    onSearchFilter: (SearchFilter) -> Unit,
    onPlayTrack: (SpotifyTrack) -> Unit,
    onAddTrack: (SpotifyTrack) -> Unit,
    onOpenPlaylist: (SpotifyPlaylist) -> Unit,
    onOpenAlbum: (SpotifyAlbum) -> Unit,
    onOpenArtist: (SpotifyArtist) -> Unit,
    onClosePlaylist: () -> Unit,
    onLibraryFilter: (LibraryFilter) -> Unit,
    onConnectRemote: () -> Unit,
    onSpotifyLogin: () -> Unit,
) {
    Box(modifier = modifier) {
        when (state.section) {
            AppSection.PLAYER -> {
                if (state.showLyrics) {
                    LyricsPanel(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    NowPlayingInfo(
                        player = state.player,
                        connected = state.connected,
                        onConnect = onConnectRemote,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            AppSection.SEARCH -> SearchPanel(
                state = state,
                modifier = Modifier.fillMaxSize(),
                onSearch = onSearch,
                onSearchFilter = onSearchFilter,
                onPlayTrack = onPlayTrack,
                onAddTrack = onAddTrack,
                onOpenPlaylist = onOpenPlaylist,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onSpotifyLogin = onSpotifyLogin,
            )
            AppSection.LIBRARY -> LibraryPanel(
                state = state,
                modifier = Modifier.fillMaxSize(),
                onOpenPlaylist = onOpenPlaylist,
                onOpenAlbum = onOpenAlbum,
                onClosePlaylist = onClosePlaylist,
                onLibraryFilter = onLibraryFilter,
                onPlayTrack = onPlayTrack,
                onSpotifyLogin = onSpotifyLogin,
            )
        }
    }
}

@Composable
private fun NowPlayingInfo(
    player: PlayerSnapshot?,
    connected: Boolean,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (player == null) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("♫", color = Lime, fontSize = 54.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(12.dp))
                Text(
                    if (connected) "Nothing playing" else "Connect to Spotify",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (connected) "Start a track in Spotify and it will appear here."
                    else "Open Spotify, then return here to control playback.",
                    color = MutedWhite,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!connected) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onConnect,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Lime,
                            contentColor = Ink,
                        ),
                    ) {
                        Text("CONNECT PLAYER", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = player.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = player.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MutedWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (player.album.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = player.album,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedWhite.copy(alpha = 0.76f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    val player = state.player
    val document = state.lyrics
    val lines = document?.synced.orEmpty()
    var positionMs by remember(player?.trackUri) {
        mutableLongStateOf(player?.positionMs ?: 0L)
    }
    LaunchedEffect(player?.trackUri, player?.isPlaying) {
        while (true) {
            delay(180)
            if (player?.isPlaying == true) {
                positionMs = (positionMs + 180).coerceAtMost(player.durationMs)
            }
        }
    }
    LaunchedEffect(player?.positionMs, player?.trackUri) {
        if (player != null && abs(positionMs - player.positionMs) > 1_500L) {
            positionMs = player.positionMs
        }
    }
    val activeIndex = LrcParser.activeLineIndex(lines, positionMs)
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) listState.animateScrollToItem(activeIndex)
    }

    when {
        state.lyricsLoading -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Lime, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
        }
        lines.isNotEmpty() -> LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = 32.dp,
                bottom = 24.dp,
                start = 2.dp,
                end = 2.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                Text(
                    text = line.text.ifBlank { "♪" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Medium,
                    color = if (index == activeIndex) Lime else Color.White.copy(alpha = 0.62f),
                    modifier = Modifier.fillMaxWidth()
                        .graphicsLayer { alpha = if (index == activeIndex) 1f else 0.82f }
                        .semantics {
                            stateDescription = if (index == activeIndex) "Current lyric" else "Lyric"
                        },
                )
            }
        }
        !document?.plain.isNullOrBlank() -> LazyColumn(
            modifier = modifier,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 32.dp),
        ) {
            item {
                Text(
                    document?.plain.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    lineHeight = 30.sp,
                )
            }
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) {
            Text("No lyrics found for this track.", color = MutedWhite)
        }
    }
}

@Composable
private fun PlayerControls(
    player: PlayerSnapshot?,
    lyricsAvailable: Boolean,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    var positionMs by remember(player?.trackUri) {
        mutableLongStateOf(player?.positionMs ?: 0L)
    }
    var isSeeking by remember(player?.trackUri) { mutableStateOf(false) }
    LaunchedEffect(player?.trackUri, player?.isPlaying) {
        while (true) {
            delay(180)
            if (!isSeeking && player?.isPlaying == true) {
                positionMs = (positionMs + 180).coerceAtMost(player.durationMs)
            }
        }
    }
    LaunchedEffect(player?.positionMs, player?.trackUri) {
        if (!isSeeking && player != null && abs(positionMs - player.positionMs) > 1_500L) {
            positionMs = player.positionMs
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (showLyrics) "LYRICS" else "NOW PLAYING",
                color = MutedWhite,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(
                onClick = onToggleLyrics,
                enabled = lyricsAvailable,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 12.dp,
                    vertical = 2.dp,
                ),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Lime,
                    disabledContentColor = MutedWhite.copy(alpha = 0.45f),
                ),
                modifier = Modifier.height(34.dp),
            ) {
                Text(
                    when {
                        !lyricsAvailable -> "NO LYRICS"
                        showLyrics -> "ARTWORK  ◇"
                        else -> "LYRICS  ♪"
                    },
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Slider(
            value = positionMs.toFloat().coerceIn(0f, (player?.durationMs ?: 0L).toFloat().coerceAtLeast(1f)),
            onValueChange = {
                isSeeking = true
                positionMs = it.toLong()
            },
            onValueChangeFinished = {
                onSeek(positionMs)
                isSeeking = false
            },
            valueRange = 0f..(player?.durationMs ?: 0L).toFloat().coerceAtLeast(1f),
            enabled = player != null,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Lime,
                activeTrackColor = Lime,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatTime(positionMs), color = MutedWhite, fontSize = 10.sp)
            Text(formatTime(player?.durationMs ?: 0L), color = MutedWhite, fontSize = 10.sp)
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton("Previous track", "‹‹", onPrevious, 48)
            Spacer(Modifier.width(22.dp))
            Box(
                Modifier.size(58.dp)
                    .clip(CircleShape)
                    .background(Lime)
                    .clickable(onClick = onTogglePlayback)
                    .semantics { contentDescription = if (player?.isPlaying == true) "Pause" else "Play" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (player?.isPlaying == true) "Ⅱ" else "▶",
                    color = Ink,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(22.dp))
            ControlButton("Next track", "››", onNext, 48)
        }
    }
}

@Composable
private fun ControlButton(
    label: String,
    text: String,
    onClick: () -> Unit,
    size: Int,
) {
    Box(
        Modifier.size(size.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BottomNavigation(
    selected: AppSection,
    onSelect: (AppSection) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .height(48.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavigationItem("PLAYER", "◉", selected == AppSection.PLAYER) { onSelect(AppSection.PLAYER) }
        NavigationItem("SEARCH", "⌕", selected == AppSection.SEARCH) { onSelect(AppSection.SEARCH) }
        NavigationItem("LIBRARY", "▤", selected == AppSection.LIBRARY) { onSelect(AppSection.LIBRARY) }
    }
}

@Composable
private fun NavigationItem(
    label: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
            )
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(icon, color = if (selected) Lime else MutedWhite, fontSize = 17.sp, lineHeight = 18.sp)
        Text(
            label,
            color = if (selected) Lime else MutedWhite,
            fontSize = 8.sp,
            letterSpacing = 1.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SearchPanel(
    state: PlayerUiState,
    modifier: Modifier,
    onSearch: (String) -> Unit,
    onSearchFilter: (SearchFilter) -> Unit,
    onPlayTrack: (SpotifyTrack) -> Unit,
    onAddTrack: (SpotifyTrack) -> Unit,
    onOpenPlaylist: (SpotifyPlaylist) -> Unit,
    onOpenAlbum: (SpotifyAlbum) -> Unit,
    onOpenArtist: (SpotifyArtist) -> Unit,
    onSpotifyLogin: () -> Unit,
) {
    Column(modifier.padding(top = 12.dp)) {
        Text("Search Spotify", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search Spotify") },
            placeholder = { Text("Tracks, artists, albums, playlists") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
        )
        if (!state.webAuthorized) {
            Spacer(Modifier.height(8.dp))
            EmptyPanel("Sign in to search Spotify.", onSpotifyLogin, "SIGN IN")
        } else if (state.searchLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Lime, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            }
        } else if (state.searchQuery.isBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("Find music, artists, albums, and playlists.", color = MutedWhite)
        } else {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchFilter.values().forEach { filter ->
                    FilterChip(
                        selected = state.searchFilter == filter,
                        onClick = { onSearchFilter(filter) },
                        label = { Text(filter.label()) },
                    )
                }
            }
            val results = state.searchResults
            val hasResults = when (state.searchFilter) {
                SearchFilter.ALL -> !results.isEmpty
                SearchFilter.TRACKS -> results.tracks.isNotEmpty()
                SearchFilter.ARTISTS -> results.artists.isNotEmpty()
                SearchFilter.ALBUMS -> results.albums.isNotEmpty()
                SearchFilter.PLAYLISTS -> results.playlists.isNotEmpty()
            }
            if (!hasResults) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No matching results.", color = MutedWhite)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.searchFilter == SearchFilter.ALL || state.searchFilter == SearchFilter.TRACKS) {
                        if (state.searchFilter == SearchFilter.ALL && results.tracks.isNotEmpty()) {
                            item { SearchSectionLabel("Tracks") }
                        }
                        itemsIndexed(results.tracks) { _, track ->
                            TrackRow(
                                track = track,
                                onPlay = { onPlayTrack(track) },
                                onAdd = { onAddTrack(track) },
                            )
                        }
                    }
                    if (state.searchFilter == SearchFilter.ALL || state.searchFilter == SearchFilter.ARTISTS) {
                        if (state.searchFilter == SearchFilter.ALL && results.artists.isNotEmpty()) {
                            item { SearchSectionLabel("Artists") }
                        }
                        itemsIndexed(results.artists) { _, artist ->
                            ArtistRow(artist = artist, onClick = { onOpenArtist(artist) })
                        }
                    }
                    if (state.searchFilter == SearchFilter.ALL || state.searchFilter == SearchFilter.ALBUMS) {
                        if (state.searchFilter == SearchFilter.ALL && results.albums.isNotEmpty()) {
                            item { SearchSectionLabel("Albums") }
                        }
                        itemsIndexed(results.albums) { _, album ->
                            AlbumRow(album = album, onClick = { onOpenAlbum(album) })
                        }
                    }
                    if (state.searchFilter == SearchFilter.ALL || state.searchFilter == SearchFilter.PLAYLISTS) {
                        if (state.searchFilter == SearchFilter.ALL && results.playlists.isNotEmpty()) {
                            item { SearchSectionLabel("Playlists") }
                        }
                        itemsIndexed(results.playlists) { _, playlist ->
                            PlaylistRow(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                        }
                    }
                }
            }
        }
    }
}

private fun SearchFilter.label(): String = when (this) {
    SearchFilter.ALL -> "All"
    SearchFilter.TRACKS -> "Tracks"
    SearchFilter.ARTISTS -> "Artists"
    SearchFilter.ALBUMS -> "Albums"
    SearchFilter.PLAYLISTS -> "Playlists"
}

@Composable
private fun SearchSectionLabel(label: String) {
    Text(
        text = label.uppercase(),
        color = Lime,
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun LibraryPanel(
    state: PlayerUiState,
    modifier: Modifier,
    onOpenPlaylist: (SpotifyPlaylist) -> Unit,
    onOpenAlbum: (SpotifyAlbum) -> Unit,
    onClosePlaylist: () -> Unit,
    onLibraryFilter: (LibraryFilter) -> Unit,
    onPlayTrack: (SpotifyTrack) -> Unit,
    onSpotifyLogin: () -> Unit,
) {
    Column(modifier.padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (
                state.selectedPlaylist != null ||
                state.selectedAlbum != null ||
                state.selectedArtist != null
            ) {
                TextButton(onClick = onClosePlaylist) {
                    Text("‹  LIBRARY", color = Lime, fontSize = 11.sp)
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                state.selectedPlaylist?.name
                    ?: state.selectedAlbum?.name
                    ?: state.selectedArtist?.name
                    ?: "Your library",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (
            state.selectedPlaylist == null &&
            state.selectedAlbum == null &&
            state.selectedArtist == null &&
            state.webAuthorized
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    LibraryFilter.PLAYLISTS to "Playlists",
                    LibraryFilter.ALBUMS to "Albums",
                    LibraryFilter.LIKED_SONGS to "Liked songs",
                ).forEach { (filter, label) ->
                    FilterChip(
                        selected = state.libraryFilter == filter,
                        onClick = { onLibraryFilter(filter) },
                        label = { Text(label) },
                    )
                }
            }
        }
        when {
            !state.webAuthorized -> EmptyPanel("Sign in to browse your playlists.", onSpotifyLogin, "SIGN IN")
            state.selectedPlaylist != null -> {
                val tracks = state.playlistTracks
                if (tracks == null || tracks.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (tracks == null) "Loading playlist…" else "This playlist is empty.",
                            color = MutedWhite,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(tracks) { _, track ->
                            TrackRow(track = track, onPlay = { onPlayTrack(track) })
                        }
                    }
                }
            }
            state.selectedAlbum != null -> {
                val tracks = state.albumTracks
                if (tracks == null || tracks.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(if (tracks == null) "Loading album…" else "This album has no tracks.", color = MutedWhite)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(tracks) { _, track -> TrackRow(track = track, onPlay = { onPlayTrack(track) }) }
                    }
                }
            }
            state.selectedArtist != null -> {
                val albums = state.artistAlbums
                if (albums == null || albums.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (albums == null) "Loading artist…" else "No albums found for this artist.",
                            color = MutedWhite,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        item { SearchSectionLabel("Albums and singles") }
                        itemsIndexed(albums) { _, album ->
                            AlbumRow(album = album, onClick = { onOpenAlbum(album) })
                        }
                    }
                }
            }
            state.libraryLoading -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Lime, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            }
            state.libraryFilter == LibraryFilter.PLAYLISTS -> {
                if (state.playlists.isEmpty()) {
                    LibraryEmpty("No playlists found.", Modifier.weight(1f))
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        itemsIndexed(state.playlists) { _, playlist ->
                            PlaylistRow(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                        }
                    }
                }
            }
            state.libraryFilter == LibraryFilter.ALBUMS -> {
                if (state.albums.isEmpty()) {
                    LibraryEmpty("No saved albums found.", Modifier.weight(1f))
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        itemsIndexed(state.albums) { _, album ->
                            AlbumRow(album = album, onClick = { onOpenAlbum(album) })
                        }
                    }
                }
            }
            state.savedTracks.isEmpty() -> LibraryEmpty("No liked songs found.", Modifier.weight(1f))
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.savedTracks) { _, track ->
                    TrackRow(track = track, onPlay = { onPlayTrack(track) })
                }
            }
        }
    }
}

@Composable
private fun LibraryEmpty(message: String, modifier: Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(message, color = MutedWhite)
    }
}

@Composable
private fun TrackRow(
    track: SpotifyTrack,
    onPlay: () -> Unit,
    onAdd: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onPlay)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteArtwork(track.imageUrl, track.name, Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(track.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MutedWhite,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (onAdd != null) {
            TextButton(
                onClick = onAdd,
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = "Add ${track.name} to a playlist"
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            ) {
                Text("+", color = Lime, fontSize = 24.sp, fontWeight = FontWeight.Light)
            }
        } else {
            Text("▶", color = Lime, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

@Composable
private fun PlaylistRow(playlist: SpotifyPlaylist, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteArtwork(
            playlist.imageUrl,
            playlist.name,
            Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)),
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text("${playlist.itemCount} tracks", color = MutedWhite, style = MaterialTheme.typography.bodySmall)
        }
        Text("›", color = Lime, fontSize = 25.sp)
    }
}

@Composable
private fun ArtistRow(artist: SpotifyArtist, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteArtwork(
            artist.imageUrl,
            artist.name,
            Modifier.size(46.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text("ARTIST", color = MutedWhite, style = MaterialTheme.typography.bodySmall)
        }
        Text("›", color = Lime, fontSize = 25.sp)
    }
}

@Composable
private fun AlbumRow(album: SpotifyAlbum, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .padding(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteArtwork(album.imageUrl, album.name, Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(album.artist, "${album.trackCount} tracks").filter(String::isNotBlank).joinToString(" · "),
                color = MutedWhite,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text("›", color = Lime, fontSize = 25.sp)
    }
}

@Composable
private fun EmptyPanel(message: String, onAction: () -> Unit, action: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = MutedWhite, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink),
        ) {
            Text(action, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    track: SpotifyTrack,
    playlists: List<SpotifyPlaylist>,
    onDismiss: () -> Unit,
    onChoose: (SpotifyPlaylist) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            if (playlists.isEmpty()) {
                Text("No playlists are available. Check your Spotify sign-in and playlist access.")
            } else {
                Column {
                    Text(
                        track.name,
                        color = MutedWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.height(240.dp)) {
                        itemsIndexed(playlists) { _, playlist ->
                            Text(
                                playlist.name,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { onChoose(playlist) }
                                    .padding(vertical = 12.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
    )
}

@Composable
private fun RemoteArtwork(url: String?, description: String, modifier: Modifier = Modifier) {
    val bitmap by rememberArtwork(url)
    if (bitmap == null) {
        Box(
            modifier.background(Color(0xFF393D34)),
            contentAlignment = Alignment.Center,
        ) {
            Text("♫", color = Lime, fontSize = 18.sp, modifier = Modifier.semantics {
                contentDescription = description
            })
        }
    } else {
        Image(
            bitmap = bitmap!!,
            contentDescription = description,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun rememberArtwork(url: String?): androidx.compose.runtime.State<ImageBitmap?> {
    val context = LocalContext.current
    return androidx.compose.runtime.produceState<ImageBitmap?>(initialValue = null, url) {
        value = if (url.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openStream().use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
}

private fun formatTime(timeMs: Long): String {
    val totalSeconds = (timeMs.coerceAtLeast(0L) / 1000).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
