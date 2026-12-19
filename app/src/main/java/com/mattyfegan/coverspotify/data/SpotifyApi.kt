package com.mattyfegan.coverspotify.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class SpotifyApi(private val auth: SpotifyAuth) {
    private val httpClient = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun searchTracks(query: String): List<SpotifyTrack> {
        if (query.isBlank()) return emptyList()
        val url = Uri.parse("$API_BASE/search").buildUpon()
            .appendQueryParameter("type", "track")
            .appendQueryParameter("limit", SEARCH_PAGE_SIZE.toString())
            .appendQueryParameter("q", query)
            .build()
        val response = request("GET", url.toString())
        val items = response.optJSONObject("tracks")?.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            items.optJSONObject(index)?.toSpotifyTrack()
        }
    }

    suspend fun playlists(): List<SpotifyPlaylist> {
        val response = request("GET", "$API_BASE/me/playlists?limit=$PAGE_SIZE")
        val items = response.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val images = item.optJSONArray("images")
            SpotifyPlaylist(
                id = item.optString("id"),
                name = item.optString("name", "Untitled playlist"),
                description = item.optString("description"),
                imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
                itemCount = item.optJSONObject("items")?.optInt("total")
                    ?: item.optJSONObject("tracks")?.optInt("total")
                    ?: 0,
            )
        }
    }

    suspend fun albums(): List<SpotifyAlbum> {
        val response = request("GET", "$API_BASE/me/albums?limit=$PAGE_SIZE")
        val items = response.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val album = items.optJSONObject(index)?.optJSONObject("album") ?: return@mapNotNull null
            val images = album.optJSONArray("images")
            val artists = album.optJSONArray("artists")
            SpotifyAlbum(
                id = album.optString("id"),
                name = album.optString("name", "Untitled album"),
                artist = artists?.let { values ->
                    (0 until values.length()).mapNotNull { values.optJSONObject(it)?.optString("name") }
                        .filter(String::isNotBlank)
                        .joinToString(", ")
                }.orEmpty(),
                imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
                trackCount = album.optJSONObject("tracks")?.optInt("total") ?: album.optInt("total_tracks"),
            )
        }
    }

    suspend fun savedTracks(): List<SpotifyTrack> {
        val response = request("GET", "$API_BASE/me/tracks?limit=$PAGE_SIZE")
        val items = response.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            items.optJSONObject(index)?.optJSONObject("track")
                ?.takeUnless { it.isNull("name") }
                ?.toSpotifyTrack()
        }
    }

    suspend fun playlistTracks(playlistId: String): List<SpotifyTrack> {
        val response = request(
            "GET",
            "$API_BASE/playlists/${Uri.encode(playlistId)}/items?limit=$PAGE_SIZE",
        )
        val items = response.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            (item.optJSONObject("item") ?: item.optJSONObject("track"))
                ?.takeUnless { it.isNull("name") }
                ?.toSpotifyTrack()
        }
    }

    suspend fun albumTracks(albumId: String): List<SpotifyTrack> {
        val response = request(
            "GET",
            "$API_BASE/albums/${Uri.encode(albumId)}/tracks?limit=$PAGE_SIZE",
        )
        val items = response.optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            items.optJSONObject(index)?.takeUnless { it.isNull("name") }?.toSpotifyTrack()
        }
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackUri: String) {
        val body = JSONObject().put("uris", listOf(trackUri)).toString()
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

    private fun JSONObject.toSpotifyTrack(): SpotifyTrack {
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
            uri = optString("uri"),
            name = optString("name", "Unknown track"),
            artist = artistNames.ifBlank { "Unknown artist" },
            album = albumObject?.optString("name").orEmpty(),
            imageUrl = images?.optJSONObject(0)?.optString("url")?.takeIf(String::isNotBlank),
        )
    }

    private companion object {
        const val API_BASE = "https://api.spotify.com/v1"
        const val SEARCH_PAGE_SIZE = 10
        const val PAGE_SIZE = 50
    }
}
