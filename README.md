# Cover Spotify

A personal Android cover-screen companion for the Galaxy Z Flip series. Spotify handles audio playback; this app supplies a compact player UI, album-art backdrop, local playback progress, Spotify search, playlist actions, and queue controls.

## What is implemented

- Spotify App Remote connection for play/pause, previous/next, seeking, track state, and cover art.
- Spotify OAuth Authorization Code with PKCE for Web API access.
- Multi-type search for tracks, artists, albums, and playlists, with artist/album/playlist detail browsing.
- Playlist browsing, playlist item browsing, and adding search results to a playlist.
- Full-bleed album-art background and a cover-screen-oriented player/search/library interface.

The Spotify app must be installed and signed in on the phone for App Remote playback. Available Web API features depend on Spotify's developer access tier, endpoint access, and account permissions.

## Configure Spotify

1. Create a Spotify app in the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) and enable Android and Web API access if prompted.
2. Set the Spotify redirect URI to `coverspotify://callback`.
3. Add the Android package name `com.mattyfegan.coverspotify` and the debug signing-certificate fingerprint to the app configuration, following Spotify's [Android fingerprint guide](https://developer.spotify.com/documentation/android/tutorials/application-fingerprints). `.\gradlew.bat signingReport` prints the local debug SHA-1.
4. Copy `local.properties.example` to `local.properties` in the repository root and fill in your SDK path and Spotify client ID:

   ```properties
   sdk.dir=C:/Users/YOUR_NAME/AppData/Local/Android/Sdk
   spotifyClientId=YOUR_SPOTIFY_CLIENT_ID
   spotifyRedirectUri=coverspotify://callback
   spotifyRedirectScheme=coverspotify
   spotifyRedirectHost=callback
   ```

Never commit `local.properties`, OAuth tokens, or signing keys. OAuth tokens are encrypted with an Android Keystore key on the device.

## Build and run

Open the repository in a recent Android Studio with JDK 17 and Android SDK 36 installed, sync Gradle, then run the `app` configuration on the Galaxy Z Flip 7. Standard Android app launch/cover-screen availability depends on the One UI version and device settings; this project does not use Samsung-private APIs.

On Windows, after configuring the SDK and Spotify client ID:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleDebug
```

The unit test suite can be run with the command above.

## Notes

- Playback progress advances locally every 180 ms and is corrected from App Remote player-state updates; the app does not poll Spotify every second.
- Spotify platform policies and API availability can change. This prototype is not a full Spotify client and does not stream audio itself.
