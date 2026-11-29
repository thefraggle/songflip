package de.goork.songflip

import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.data.SettingsRepository
import de.goork.songflip.ui.viewmodel.RedirectViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetPlatformDetectionTest {

    @Test
    fun testDetectDefaultTargetPlatform_OnlySpotifyInstalled() {
        val installed = setOf("spotify")
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("spotify", result)
    }

    @Test
    fun testDetectDefaultTargetPlatform_SpotifyAndYouTubeMusicInstalled() {
        // User-installed Spotify is prioritized over pre-installed YouTube Music
        val installed = setOf("youtubeMusic", "spotify")
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("spotify", result)
    }

    @Test
    fun testDetectDefaultTargetPlatform_AppleMusicAndYouTubeMusicInstalled() {
        val installed = setOf("youtubeMusic", "appleMusic")
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("appleMusic", result)
    }

    @Test
    fun testDetectDefaultTargetPlatform_TidalOnly() {
        val installed = setOf("tidal")
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("tidal", result)
    }

    @Test
    fun testDetectDefaultTargetPlatform_OnlyYouTubeMusicInstalled() {
        val installed = setOf("youtubeMusic")
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("youtubeMusic", result)
    }

    @Test
    fun testDetectDefaultTargetPlatform_NoAppInstalled_FallsBackToYouTubeMusicWeb() {
        val installed = emptySet<String>()
        val result = SettingsRepository.detectDefaultTargetPlatform { installed.contains(it) }
        assertEquals("youtubeMusic", result)
    }

    @Test
    fun testShouldOpenQuickPickerForSamePlatformFreeShare_Issue297() {
        val spotifyUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"
        // Free user actively sharing from their own default player -> open QuickPicker
        assertTrue(
            RedirectViewModel.shouldOpenQuickPickerForIncoming(
                incomingUrl = spotifyUrl,
                targetPlatform = "spotify",
                askEveryTime = false,
                isShare = true,
                isPro = false,
                fromQuickPicker = false
            )
        )
        // Pro user sharing from default player -> keeps DirectShareUniversal flow
        assertFalse(
            RedirectViewModel.shouldOpenQuickPickerForIncoming(
                incomingUrl = spotifyUrl,
                targetPlatform = "spotify",
                askEveryTime = false,
                isShare = true,
                isPro = true,
                fromQuickPicker = false
            )
        )
        // Direct tap (not share) -> opens target player without QuickPicker
        assertFalse(
            RedirectViewModel.shouldOpenQuickPickerForIncoming(
                incomingUrl = spotifyUrl,
                targetPlatform = "spotify",
                askEveryTime = false,
                isShare = false,
                isPro = false,
                fromQuickPicker = false
            )
        )
        // Explicit selection inside QuickPicker -> proceeds directly without reopening
        assertFalse(
            RedirectViewModel.shouldOpenQuickPickerForIncoming(
                incomingUrl = spotifyUrl,
                targetPlatform = "spotify",
                askEveryTime = false,
                isShare = true,
                isPro = false,
                fromQuickPicker = true
            )
        )
    }

    @Test
    fun testFormatLaunchFeedbackText_SearchFallbackVsDirectMatch_Issue296() {
        val searchFallback = ResolutionResult.Success(
            targetUrl = "https://open.spotify.com/search/Dark%20Light",
            platform = "spotify_search",
            title = "Dark Light",
            artist = "VCL432"
        )
        assertEquals(
            "🔍 ➔ Spotify",
            RedirectViewModel.formatLaunchFeedbackText(searchFallback, "Spotify")
        )

        val directMatch = ResolutionResult.Success(
            targetUrl = "https://open.spotify.com/track/10uO3xyz",
            platform = "spotify",
            title = "Dark Light",
            artist = "VCL432"
        )
        assertEquals(
            "🎵 VCL432 – Dark Light ➔ Spotify",
            RedirectViewModel.formatLaunchFeedbackText(directMatch, "Spotify")
        )
    }
}
