package de.goork.songflip.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import de.goork.songflip.data.OAuthFlowCoordinator

/**
 * Transparent deep-link trampoline for `songflip://oauth/callback` (#310).
 * Delivers OAuth/MusicKit callback parameters to OAuthFlowCoordinator and surfaces MainActivity.
 */
class OAuthCallbackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OAuthFlowCoordinator.onCallbackReceived(intent?.dataString)

        val bringToFront = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(bringToFront)
        finish()
    }
}
