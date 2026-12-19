package com.mattyfegan.coverspotify.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray

class SpotifyApi(private val auth: SpotifyAuth) {
    private val httpClient = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun search(query: String): SpotifySearchResults {
        if (query.isBlank()) return SpotifySearchResults()
        val url = Uri.parse("$API_BASE/search").buildUpon()
            .appendQueryParameter("type", "track,artist,album,playlist")
            .appendQueryParameter("limit", SEARCH_PAGE_SIZE.toString())
            .appendQueryParameter("q", query)
            .build()
        val response = request("GET", url.toString())
        return SpotifySearchResults(
            tracks = response.objects("tracks").mapNotNull { it.toSpotifyTrack() },
            artists = response.objects("artists").mapNotNull { it.toSpotifyArtist() },
            albums = response.objects("albums").mapNotNull { it.toSpotifyAlbum() },
            playlists = response.objects("playlists").mapNotNull { it.toSpotifyPlaylist() },
        )
    }

    suspend fun playlists(): List<SpotifyPlaylist> {
        val response = request("GET", "$API_BASE/me/playlists?limit=$PAGE_SIZE")
        return response.objects("items").mapNotNull { it.toSpotifyPlaylist() }
    }

    suspend fun albums(): List<SpotifyAlbum> {
        val response = request("GET", "$API_BASE/me/albums?limit=$PAGE_SIZE")
        return response.objects("items").mapNotNull { item ->
            item.optJSONObject("album")?.toSpotifyAlbum()
        }
    }

    suspend fun savedTracks(): List<SpotifyTrack> {
        val response = request("GET", "$API_BASE/me/tracks?limit=$PAGE_SIZE")
        return response.objects("items").mapNotNull { item ->
            item.optJSONObject("track")?.takeUnless { it.isNull("name") }?.toSpotifyTrack()
        }
    }

    suspend fun playlistTracks(playlistId: String): List<SpotifyTrack> {
        val response = request(
            "GET",
            "$API_BASE/playlists/${Uri.encode(playlistId)}/items?limit=$PAGE_SIZE",
        )
        return response.objects("items").mapNotNull { item ->
            (item.optJSONObject("item") ?: item.optJSONObject("track"))
                ?.takeUnless { it.isNull("name") }?.toSpotifyTrack()
        }
    }

    suspend fun albumTracks(albumId: String): List<SpotifyTrack> {
        val response = request(
            "GET",
            "$API_BASE/albums/${Uri.encode(albumId)}/tracks?limit=$PAGE_SIZE",
        )
        return response.objects("items").mapNotNull { item ->
            item.takeUnless { it.isNull("name") }?.toSpotifyTrack()
        }
    }

    suspend fun playerQueue(): List<SpotifyTrack> {
        val response = request("GET", "$API_BASE/me/player/queue")
        val current = response.optJSONObject("currently_playing")
            ?.takeUnless { it.isNull("name") }
            ?.toSpotifyTrack()
        return listOfNotNull(current) + response.objects("queue")
            .filterNot { it.isNull("name") }
            .mapNotNull { it.toSpotifyTrack() }
    }

    suspend fun playContextTrack(contextUri: String, trackUri: String) {
        val body = JSONObject()
            .put("context_uri", contextUri)
            .put("offset", JSONObject().put("uri", trackUri))
            .toString()
        request("PUT", "$API_BASE/me/player/play", body)
    }

    suspend fun artistAlbums(artistId: String): List<SpotifyAlbum> {
        val url = Uri.parse("$API_BASE/artists/${Uri.encode(artistId)}/albums").buildUpon()
            .appendQueryParameter("include_groups", "album,single")
            .appendQueryParameter("limit", ARTIST_ALBUM_PAGE_SIZE.toString())
            .build()
        return request("GET", url.toString()).objects("items").mapNotNull { it.toSpotifyAlbum() }
    }

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val items = optJSONArray(key) ?: optJSONObject(key)?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull(items::optJSONObject)
    }

    private fun JSONObject.toSpotifyArtist(): SpotifyArtist? {
        val id = optString("id")
        if (id.isBlank()) return null
        val images = optJSONArray("images")
        return SpotifyArtist(
            id = id,
            name = optString("name", "Unknown artist"),
            imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
        )
    }

    private fun JSONObject.toSpotifyAlbum(): SpotifyAlbum? {
        val id = optString("id")
        if (id.isBlank()) return null
        val images = optJSONArray("images")
        val artists = optJSONArray("artists")
        val artistNames = if (artists == null) {
            ""
        } else {
            (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
                .filter(String::isNotBlank)
                .joinToString(", ")
        }
        return SpotifyAlbum(
            id = id,
            name = optString("name", "Untitled album"),
            artist = artistNames,
            imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
            trackCount = optInt("total_tracks"),
        )
    }

    private fun JSONObject.toSpotifyPlaylist(): SpotifyPlaylist? {
        val id = optString("id")
        if (id.isBlank()) return null
        val images = optJSONArray("images")
        return SpotifyPlaylist(
            id = id,
            name = optString("name", "Untitled playlist"),
            description = optString("description"),
            imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
            itemCount = optJSONObject("items")?.optInt("total")
                ?: optJSONObject("tracks")?.optInt("total")
                ?: 0,
        )
    }

    private fun JSONObject.toSpotifyTrack(): SpotifyTrack? {
        val uri = optString("uri")
        if (uri.isBlank()) return null
        val albumObject = optJSONObject("album")
        val images = albumObject?.optJSONArray("images")
        val artists = optJSONArray("artists")
        val artistNames = if (artists == null) {
            ""
        } else {
            (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
                .filter(String::isNotBlank)
                .joinToString(", ")
        }
        return SpotifyTrack(
            uri = uri,
            name = optString("name", "Unknown track"),
            artist = artistNames.ifBlank { "Unknown artist" },
            album = albumObject?.optString("name").orEmpty(),
            imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
        )
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackUri: String) {
        val body = JSONObject().put("uris", JSONArray().put(trackUri)).toString()
        request(
            method = "POST",
            url = "$API_BASE/playlists/${Uri.encode(playlistId)}/items",
            body = body,
        )
    }

    private suspend fun request(
        method: String,
        url: String,
        body: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val accessToken = auth.accessToken()
            ?: throw IllegalStateException("Sign in to Spotify to use search and playlists.")
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
        when (method) {
            "POST" -> builder.post((body ?: "{}").toRequestBody(jsonType))
            "PUT" -> builder.put((body ?: "{}").toRequestBody(jsonType))
            "DELETE" -> builder.delete((body ?: "{}").toRequestBody(jsonType))
            else -> builder.get()
        }
        httpClient.newCall(builder.build()).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    JSONObject(payload).getJSONObject("error").optString("message")
                }.getOrNull().orEmpty()
                throw IllegalStateException(
                    message.ifBlank { "Spotify API returned ${response.code}." },
                )
            }
            if (payload.isBlank()) JSONObject() else JSONObject(payload)
        }
    }

    private companion object {
        const val API_BASE = "https://api.spotify.com/v1"
        const val SEARCH_PAGE_SIZE = 10
        const val PAGE_SIZE = 50
        const val ARTIST_ALBUM_PAGE_SIZE = 10
    }
}
