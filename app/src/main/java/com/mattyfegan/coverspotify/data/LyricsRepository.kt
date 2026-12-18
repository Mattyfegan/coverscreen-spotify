package com.mattyfegan.coverspotify.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class LyricsRepository(context: Context) {
    private val cache = context.applicationContext
        .getSharedPreferences("lyrics_cache", Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient()

    suspend fun lyricsFor(
        trackUri: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        cache.getString(trackUri, null)?.let { cached ->
            decode(cached)?.let { return@withContext it }
        }

        val durationSeconds = (durationMs / 1000.0).toInt().coerceIn(1, 3600)
        val exact = fetch(
            mapOf(
                "track_name" to title,
                "artist_name" to artist,
                "album_name" to album,
                "duration" to durationSeconds.toString(),
            ),
            endpoint = "get",
        )?.takeIf { it.synced.isNotEmpty() || !it.plain.isNullOrBlank() }
        val result = exact ?: run {
            val cleanedTitle = title
                .replace(Regex("""\s*\(feat\.?[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*-\s*(remaster(ed)?|radio edit|single version|20\d{2} remaster).*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            val candidates = fetchSearch(cleanedTitle, artist)
            val durationMatches: (LyricsDocument) -> Boolean = { candidate ->
                candidate.durationMs <= 0L ||
                    kotlin.math.abs(candidate.durationMs - durationMs) <= 2_000L
            }
            candidates.firstOrNull { candidate ->
                candidate.synced.isNotEmpty() &&
                    durationMatches(candidate)
            } ?: candidates.firstOrNull {
                !it.plain.isNullOrBlank() && durationMatches(it)
            }
        }

        if (result != null && (result.synced.isNotEmpty() || !result.plain.isNullOrBlank())) {
            cache.edit().putString(trackUri, encode(result)).apply()
            result
        } else {
            null
        }
    }

    private fun fetchSearch(title: String, artist: String): List<LyricsDocument> {
        val json = query(
            "search",
            mapOf("track_name" to title, "artist_name" to artist),
        )?.let { JSONArray(it) } ?: return emptyList()
        return (0 until json.length()).mapNotNull { index ->
            json.optJSONObject(index)?.toDocument()
        }
    }

    private fun fetch(params: Map<String, String>, endpoint: String): LyricsDocument? =
        query(endpoint, params)?.let { JSONObject(it).toDocument() }

    private fun query(endpoint: String, params: Map<String, String>): String? {
        val builder = Uri.parse("$LRCLIB_BASE/$endpoint").buildUpon()
        params.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
        val request = Request.Builder()
            .url(builder.build().toString())
            .header("User-Agent", "CoverSpotify/0.1.0 (Android personal project)")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        }.getOrNull()
    }

    private fun JSONObject.toDocument(): LyricsDocument {
        val syncedText = optString("syncedLyrics").takeUnless { it == "null" }.orEmpty()
        val plainText = optString("plainLyrics").takeUnless { it == "null" }
        val durationMs = (optDouble("duration", 0.0) * 1000).toLong()
        return LyricsDocument(LrcParser.parse(syncedText), plainText, durationMs)
    }

    private fun encode(document: LyricsDocument): String =
        JSONObject()
            .put("synced", document.synced.joinToString("\n") { "[${it.timeMs}]${it.text}" })
            .put("plain", document.plain)
            .put("duration", document.durationMs)
            .toString()

    private fun decode(json: String): LyricsDocument? = runCatching {
        val value = JSONObject(json)
        val synced = value.optString("synced")
            .lineSequence()
            .filter(String::isNotBlank)
            .mapNotNull { row ->
                val split = row.indexOf(']')
                if (!row.startsWith("[") || split < 0) null
                else row.substring(1, split).toLongOrNull()?.let { LyricsLine(it, row.substring(split + 1)) }
            }
            .toList()
        LyricsDocument(
            synced,
            value.optString("plain").takeUnless { it == "null" },
            value.optLong("duration"),
        )
    }.getOrNull()

    private companion object {
        const val LRCLIB_BASE = "https://lrclib.net/api"
    }
}
