package com.mattyfegan.coverspotify.data

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SpotifyToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
)

class SpotifyAuth(
    context: Context,
    private val clientId: String,
    private val redirectUri: String,
) {
    private val appContext = context.applicationContext
    private val temporaryPrefs =
        appContext.getSharedPreferences("spotify_oauth_pending", Context.MODE_PRIVATE)
    private val tokenVault = TokenVault(appContext)
    private val httpClient = OkHttpClient()

    fun authorizationUri(): Uri? {
        if (clientId.isBlank()) return null

        val verifier = randomUrlSafe(64)
        val state = randomUrlSafe(24)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        temporaryPrefs.edit()
            .putString("verifier", verifier)
            .putString("state", state)
            .apply()

        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("scope", SCOPES.joinToString(" "))
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .build()
    }

    suspend fun handleRedirect(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val expectedState = temporaryPrefs.getString("state", null)
        val verifier = temporaryPrefs.getString("verifier", null)
        val returnedState = uri.getQueryParameter("state")
        val code = uri.getQueryParameter("code")

        temporaryPrefs.edit().clear().apply()
        if (uri.getQueryParameter("error") != null) {
            throw IllegalStateException("Spotify authorization was cancelled or denied.")
        }
        require(expectedState != null && returnedState == expectedState) {
            "Spotify sign-in state did not match. Please try again."
        }
        require(!code.isNullOrBlank() && !verifier.isNullOrBlank()) {
            "Spotify did not return an authorization code."
        }

        val requestBody = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("code_verifier", verifier)
            .build()
        val request = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(requestBody)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .build()
        httpClient.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Spotify sign-in failed (${response.code}).")
            }
            val json = JSONObject(payload)
            val accessToken = json.getString("access_token")
            val refreshToken = json.optString("refresh_token")
                .ifBlank { tokenVault.read()?.refreshToken.orEmpty() }
            tokenVault.write(
                SpotifyToken(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtMs = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000,
                ),
            )
        }
        true
    }

    suspend fun accessToken(): String? = withContext(Dispatchers.IO) {
        val current = tokenVault.read() ?: return@withContext null
        if (current.expiresAtMs > System.currentTimeMillis() + TOKEN_REFRESH_MARGIN_MS) {
            return@withContext current.accessToken
        }
        if (current.refreshToken.isBlank()) {
            tokenVault.clear()
            return@withContext null
        }

        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", current.refreshToken)
            .build()
        val request = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(body)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                tokenVault.clear()
                return@withContext null
            }
            val json = JSONObject(response.body?.string().orEmpty())
            val updated = SpotifyToken(
                accessToken = json.getString("access_token"),
                refreshToken = json.optString("refresh_token").ifBlank { current.refreshToken },
                expiresAtMs = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000,
            )
            tokenVault.write(updated)
            updated.accessToken
        }
    }

    fun isSignedIn(): Boolean = tokenVault.read() != null

    fun signOut() {
        tokenVault.clear()
    }

    private fun randomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount).also(SecureRandom()::nextBytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private class TokenVault(context: Context) {
        private val prefs = context.getSharedPreferences("spotify_tokens", Context.MODE_PRIVATE)

        @Synchronized
        fun write(token: SpotifyToken) {
            val plain = JSONObject()
                .put("access", token.accessToken)
                .put("refresh", token.refreshToken)
                .put("expires", token.expiresAtMs)
                .toString()
                .toByteArray()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val ciphertext = cipher.doFinal(plain)
            val stored = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            prefs.edit().putString("token", stored).apply()
        }

        @Synchronized
        fun read(): SpotifyToken? {
            val stored = prefs.getString("token", null) ?: return null
            return try {
                val parts = stored.split(":", limit = 2)
                require(parts.size == 2)
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
                val json = JSONObject(String(cipher.doFinal(ciphertext)))
                SpotifyToken(
                    accessToken = json.getString("access"),
                    refreshToken = json.getString("refresh"),
                    expiresAtMs = json.getLong("expires"),
                )
            } catch (_: Exception) {
                clear()
                null
            }
        }

        @Synchronized
        fun clear() {
            prefs.edit().clear().apply()
        }

        private fun secretKey(): SecretKey {
            val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
            (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            return generator.generateKey()
        }

        private companion object {
            const val ANDROID_KEY_STORE = "AndroidKeyStore"
            const val KEY_ALIAS = "coverspotify.oauth"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
        }
    }

    private companion object {
        const val TOKEN_REFRESH_MARGIN_MS = 60_000L
        val SCOPES = listOf(
            "user-read-playback-state",
            "user-read-currently-playing",
            "user-modify-playback-state",
            "playlist-read-private",
            "playlist-read-collaborative",
            "playlist-modify-private",
            "playlist-modify-public",
            "user-library-read",
            "user-library-modify",
        )
    }
}
