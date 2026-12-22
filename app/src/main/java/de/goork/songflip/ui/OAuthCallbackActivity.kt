package de.goork.songflip.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import de.goork.songflip.core.util.SongFlipLogger
import de.goork.songflip.data.OAuthFlowCoordinator

/**
 * Transparent deep-link trampoline for `songflip://oauth/callback` (#310).
 * Delivers OAuth/MusicKit callback parameters to OAuthFlowCoordinator and surfaces MainActivity.
 */
class OAuthCallbackActivity : ComponentActivity() {

    companion object {
        // FLAG_ACTIVITY_NEW_TASK is required because OAuthCallbackActivity uses taskAffinity=""
        // while MainActivity uses launchMode="singleTop" on the default task affinity.
        internal const val MAIN_ACTIVITY_BRING_TO_FRONT_FLAGS =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            OAuthFlowCoordinator.onCallbackReceived(intent?.dataString)
        }.onFailure { err ->
            SongFlipLogger.w("OAuthCallbackActivity", "Ignored malformed OAuth callback (${err::class.simpleName})")
        }

        val bringToFront = Intent(this, MainActivity::class.java).apply {
            addFlags(MAIN_ACTIVITY_BRING_TO_FRONT_FLAGS)
        }
        startActivity(bringToFront)
        finish()
    }
}
