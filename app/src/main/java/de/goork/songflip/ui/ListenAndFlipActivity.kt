package de.goork.songflip.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.goork.songflip.core.cache.AndroidSharedPreferencesCacheStorage
import de.goork.songflip.data.AppCheckHelper
import de.goork.songflip.data.ProManager
import de.goork.songflip.data.SettingsRepository
import de.goork.songflip.ui.components.ListenAndFlipBottomSheet
import de.goork.songflip.ui.components.ProPaywallBottomSheet
import de.goork.songflip.ui.theme.SongFlipTheme

/**
 * Transparent overlay activity that displays the Listen & Flip bottom sheet directly
 * on top of the current app or home screen when triggered from the Quick Settings Tile
 * or App Icon Long-Press Shortcut.
 */
class ListenAndFlipActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidSharedPreferencesCacheStorage.init(this)
        AppCheckHelper.initIfConfigured(this)
        ProManager.init(this)

        val settingsRepo = SettingsRepository(this)
        val savedLang = settingsRepo.appLanguage
        val currentLocales = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
        val targetLocales = androidx.core.os.LocaleListCompat.forLanguageTags(savedLang)
        if (currentLocales.toLanguageTags() != targetLocales.toLanguageTags()) {
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(targetLocales)
        }

        setContent {
            val darkTheme = when (settingsRepo.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            val proState by ProManager.proState.collectAsState()
            var showPaywall by remember { mutableStateOf(false) }
            var paywallShownThisSession by remember { mutableStateOf(false) }
            var paywallSource by remember { mutableStateOf("listen_quick_tile") }

            SongFlipTheme(darkTheme = darkTheme) {
                if (showPaywall) {
                    ProPaywallBottomSheet(
                        onDismissRequest = {
                            // Return to the Listen & Flip sheet instead of closing the whole overlay:
                            // after a purchase / promo redemption the user expects to scan right away.
                            // The sheet is recomposed with the fresh proState.isPro, so the quota badge
                            // disappears and the auto-scan LaunchedEffect starts for new Pro users.
                            showPaywall = false
                        },
                        source = paywallSource
                    )
                } else {
                    ListenAndFlipBottomSheet(
                        targetPlatformKey = settingsRepo.targetPlatform,
                        isPro = proState.isPro,
                        canRequestReview = de.goork.songflip.data.ReviewHelper.canAutoRequestReviewInSession(
                            showProPaywall = showPaywall,
                            paywallShownThisSession = paywallShownThisSession
                        ),
                        onDismissRequest = {
                            finishQuietly()
                        },
                        onOpenProPaywall = { source ->
                            paywallSource = source
                            paywallShownThisSession = true
                            showPaywall = true
                        },
                        onOpenSearch = {
                            startActivity(
                                android.content.Intent(this@ListenAndFlipActivity, MainActivity::class.java).apply {
                                    putExtra("open_search", true)
                                    addFlags(
                                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                                }
                            )
                            finishQuietly()
                        }
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        de.goork.songflip.data.AcousticRecognizer.stopListening()
    }

    private fun finishQuietly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // API 34+: overrideActivityTransition must be registered before finish() so the close
            // animation of this transparent overlay is suppressed (overridePendingTransition is deprecated).
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            finish()
        } else {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
