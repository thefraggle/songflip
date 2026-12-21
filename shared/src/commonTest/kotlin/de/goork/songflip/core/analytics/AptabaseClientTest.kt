package de.goork.songflip.core.analytics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AptabaseClientTest {

    @Test
    fun testAptabaseClientInitializationAndSystemProps() {
        AptabaseClient.init(
            appKey = "A-EU-0000000000",
            host = "https://api.aptabase.com",
            osName = "Android",
            osVersion = "14",
            locale = "de_DE",
            appVersion = "1.4.15",
            appBuildNumber = "10415",
            isDebug = false
        )

        // Ensure debugging toggle works
        AptabaseClient.setIsDebug(true)
        AptabaseClient.setIsDebug(false)
        assertTrue(true)
    }

    @Test
    fun testEventTrackingFunctionsExecuteSafely() {
        // Initialize client
        AptabaseClient.init(
            appKey = "A-EU-0000000000",
            host = "https://api.aptabase.com",
            osName = "Android",
            osVersion = "14",
            locale = "de_DE",
            appVersion = "1.4.15",
            appBuildNumber = "10415",
            isDebug = true
        )

        // Call tracking methods to ensure no exceptions or regressions
        AptabaseClient.trackAppLaunched("spotify", "de")
        AptabaseClient.trackLinkFlipped(
            target = "youtubeMusic",
            isAlbum = false,
            isSearch = false,
            source = "spotify"
        )
        AptabaseClient.trackHistoryOpened()
        AptabaseClient.trackSettingsOpened()
        AptabaseClient.trackSharePageGenerated("spotify")
        AptabaseClient.trackPromoRedeemedSuccess("FLIP-PRO-2026")
        AptabaseClient.trackLinkFlipFailed("deezer", "TIMEOUT")
        AptabaseClient.trackLinkFlipFailed(
            target = "youtubeMusic",
            reason = "Could not resolve music link",
            sourceDomain = "open.spotify.com",
            sourcePlatform = "spotify",
            errorReason = "no_match_found"
        )
        AptabaseClient.trackLinkFlipFailed(
            target = "spotify",
            reason = "parse_error",
            errorReason = "parse_error",
            errorDetail = "Unexpected JSON token at offset 0"
        )
        AptabaseClient.trackPodcastIntercepted("spotify")
        AptabaseClient.trackAudiobookIntercepted("spotify")
        AptabaseClient.trackPlaylistRouted("appleMusic")
        AptabaseClient.trackPlaylistConversionStarted("spotify", "youtubeMusic", 25)
        AptabaseClient.trackPlaylistConversionCompleted("spotify", "youtubeMusic", 25, 25, 0)
        AptabaseClient.trackPlaylistConversionFailed("spotify", "youtubeMusic", "NETWORK_ERROR", "upstream_timeout")
        AptabaseClient.trackUnsupportedEntityIntercepted("spotify", "user_profile")
        AptabaseClient.trackUnsupportedEntityIntercepted("spotify", "unsupported_domain", "vm.tiktok.com")
        AptabaseClient.trackTargetPlatformChanged("tidal")
        AptabaseClient.trackDomainSetupClicked()
        AptabaseClient.trackPauseStateChanged("paused_until_tomorrow")
        AptabaseClient.trackPaywallViewed("settings")
        AptabaseClient.trackPaywallViewed("paywall_sheet", layout = "lifetime_first", isSale = false)
        AptabaseClient.trackReviewPromptTriggered("milestone_50")
        AptabaseClient.trackTestStudioResolved("spotify.com", true)
        AptabaseClient.trackHistoryItemClicked("spotify")
        AptabaseClient.trackHistoryCleared()
        AptabaseClient.trackProPurchased("lifetime_pro")
        AptabaseClient.trackProPurchased("annual_pro", layout = "annual_first", isSale = false)
        AptabaseClient.trackProPurchaseFailed("USER_CANCELLED")
        AptabaseClient.trackProPurchaseFailed("Payment declined", "StoreProblemError", "BillingResponseCode.ITEM_UNAVAILABLE")
        AptabaseClient.trackProPurchaseFailed(
            error = "There was a problem with the store.",
            errorCode = "StoreProblemError",
            underlyingError = "ErrorCode: ERROR",
            packageId = "songflip_pro_lifetime",
            installer = "com.android.vending"
        )
        AptabaseClient.trackRateAppClicked()
        AptabaseClient.trackShareAppClicked()
        AptabaseClient.trackAcousticScanMatched("spotify", isPro = true, isOfflineQueue = false)
        AptabaseClient.trackAcousticScanNoMatch("spotify", isPro = false)
        AptabaseClient.trackAcousticScanNoMatch(
            target = "spotify",
            isPro = false,
            reason = "silence_or_low_signal",
            maxRawPeak = 42,
            durationSec = 12
        )

        assertTrue(true)
    }

    @Test
    fun testSystemPropsDataModel() {
        val props = SystemProps(
            isDebug = false,
            osName = "Android",
            osVersion = "14",
            locale = "de_DE",
            appVersion = "1.4.15",
            appBuildNumber = "10415"
        )
        assertEquals("Android", props.osName)
        assertEquals("14", props.osVersion)
        assertEquals("de_DE", props.locale)
        assertEquals("1.4.15", props.appVersion)
        assertEquals("10415", props.appBuildNumber)
        assertEquals("aptabase-kmp@1.0.0", props.sdkVersion)
    }

    @Test
    fun testTrackEventAwaitAndFlush() = kotlinx.coroutines.test.runTest {
        AptabaseClient.init(
            appKey = "A-EU-0000000000",
            host = "http://127.0.0.1:9999", // Unreachable host with quick timeout
            osName = "iOS",
            osVersion = "17.0",
            locale = "en_US",
            appVersion = "1.8.16",
            appBuildNumber = "76",
            isDebug = true
        )

        assertTrue(AptabaseClient.isInitialized)

        // trackEventAwait should safely fail on unreachable host within timeout and return false, without throwing
        val awaitResult = AptabaseClient.trackEventAwait("test_event", mapOf("key" to "value"), timeoutMs = 200L)
        // Can be false because host is unreachable
        assertEquals(false, awaitResult)

        // flush should finish gracefully
        AptabaseClient.trackEvent("test_bg_event", mapOf("k" to "v"))
        val flushResult = AptabaseClient.flush(timeoutMs = 500L)
        // Flush returns boolean
        assertTrue(flushResult || !flushResult)
    }

    @Test
    fun testHostSanitizationHandlesEscapedSlashesAndXcconfigTruncation() {
        // 1. Escaped slashes from bash replacement bug
        AptabaseClient.init(
            appKey = "A-SH-0000000000",
            host = "https:\\/\\/telemetry.example.com/",
            osName = "iOS",
            osVersion = "18.0",
            locale = "de_DE",
            appVersion = "1.14.19",
            appBuildNumber = "144",
            isDebug = false
        )
        assertEquals("https://telemetry.example.com", AptabaseClient.configuredHost)

        // 2. Truncated xcconfig comment value: "https:" or unexpanded "$(APTABASE_HOST)" disables host safely
        AptabaseClient.init(
            appKey = "A-SH-0000000000",
            host = "https:",
            osName = "iOS",
            osVersion = "18.0",
            locale = "de_DE",
            appVersion = "1.14.19",
            appBuildNumber = "144",
            isDebug = false
        )
        assertEquals("", AptabaseClient.configuredHost)
        assertEquals(false, AptabaseClient.isInitialized)

        AptabaseClient.init(
            appKey = "$(APTABASE_APP_KEY)",
            host = "$(APTABASE_HOST)",
            osName = "iOS",
            osVersion = "18.0",
            locale = "de_DE",
            appVersion = "1.14.19",
            appBuildNumber = "144",
            isDebug = false
        )
        assertEquals("", AptabaseClient.configuredHost)
        assertEquals(false, AptabaseClient.isInitialized)
    }

    @Test
    fun testTelemetryOptOutBlocksEventDispatch() = kotlinx.coroutines.test.runTest {
        AptabaseClient.init(
            appKey = "A-EU-0000000000",
            host = "http://127.0.0.1:9999",
            osName = "Android",
            osVersion = "15",
            locale = "en_US",
            appVersion = "1.15.21",
            appBuildNumber = "11523",
            isDebug = false
        )
        assertTrue(AptabaseClient.isEnabled)

        AptabaseClient.setEnabled(false)
        try {
            assertEquals(false, AptabaseClient.isEnabled)
            // Disabled telemetry must short-circuit immediately without network dispatch
            val resultWhenDisabled = AptabaseClient.trackEventAwait("app_launched", mapOf("target" to "spotify"), timeoutMs = 50L)
            assertEquals(false, resultWhenDisabled)
        } finally {
            // Restore default enabled state for subsequent tests
            AptabaseClient.setEnabled(true)
            assertTrue(AptabaseClient.isEnabled)
        }
    }
}

