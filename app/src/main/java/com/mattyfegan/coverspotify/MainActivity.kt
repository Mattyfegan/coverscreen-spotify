package com.mattyfegan.coverspotify

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import com.mattyfegan.coverspotify.ui.CoverPlayerApp
import com.mattyfegan.coverspotify.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        handleSpotifyRedirect(intent)
        setContent {
            CoverPlayerApp(
                viewModel = viewModel,
                onSpotifyLogin = {
                    viewModel.authorizationUri()?.let { uri ->
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    }
                },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.connectRemote()
    }

    override fun onStop() {
        viewModel.disconnectRemote()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSpotifyRedirect(intent)
    }

    private fun handleSpotifyRedirect(intent: Intent?) {
        intent?.data?.let(viewModel::handleAuthorizationRedirect)
    }
}
