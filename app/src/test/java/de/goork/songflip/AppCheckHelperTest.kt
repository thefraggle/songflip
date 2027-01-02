package de.goork.songflip

import de.goork.songflip.data.AppCheckFetchResult
import de.goork.songflip.data.AppCheckHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckHelperTest {

    @Test
    fun `isConfigured requires all three Firebase identifiers to be non-blank`() {
        assertFalse(AppCheckHelper.isConfigured("", "", ""))
        assertFalse(AppCheckHelper.isConfigured("songflip-web", "", "key"))
        assertFalse(AppCheckHelper.isConfigured("songflip-web", "1:123:android:abc", "   "))
        assertFalse(AppCheckHelper.isConfigured("songflip-web", "malformed-app-id", "AIzaTestKey"))
        assertFalse(AppCheckHelper.isConfigured("songflip-web", "1:notdigits:android:abc", "AIzaTestKey"))
        assertTrue(AppCheckHelper.isConfigured("songflip-web", "1:123:android:abc", "AIzaTestKey"))
    }

    @Test
    fun `extractProjectNumber parses numeric sender ID from Firebase Android App ID`() {
        assertEquals(
            "151071606141",
            AppCheckHelper.extractProjectNumber("1:151071606141:android:9b08903d9a09107343b814")
        )
        assertEquals(
            "123456",
            AppCheckHelper.extractProjectNumber("  1:123456:android:abcdef  ")
        )
        assertNull(AppCheckHelper.extractProjectNumber(""))
        assertNull(AppCheckHelper.extractProjectNumber("1::android:abcdef"))
        assertNull(AppCheckHelper.extractProjectNumber("1:12a45:android:abcdef"))
    }

    @Test
    fun `initIfConfigured wires gcmSenderId into FirebaseOptions for PlayIntegrity`() {
        val helperFile = java.io.File("src/main/java/de/goork/songflip/data/AppCheckHelper.kt")
        val resolved = if (helperFile.exists()) helperFile else java.io.File("app/src/main/java/de/goork/songflip/data/AppCheckHelper.kt")
        val content = resolved.readText()
        assertTrue(
            "AppCheckHelper must pass gcmSenderId into FirebaseOptions.Builder for PlayIntegrityAppCheckProvider",
            content.contains(".setGcmSenderId(projectNumber)")
        )
    }

    @Test
    fun `buildShazamTokenRequest attaches X-Firebase-AppCheck only when token is non-blank`() {
        val withToken = AppCheckHelper.buildShazamTokenRequest(
            endpointUrl = "https://example.invalid/getShazamToken",
            appVersion = "1.15.9",
            appCheckToken = "appcheck-jwt-123"
        )
        assertEquals("songflip-app", withToken.header("x-web-client"))
        assertEquals("1.15.9", withToken.header("x-app-version"))
        assertEquals("android", withToken.header("x-client-platform"))
        assertEquals("appcheck-jwt-123", withToken.header("X-Firebase-AppCheck"))

        val withoutToken = AppCheckHelper.buildShazamTokenRequest(
            endpointUrl = "https://example.invalid/getShazamToken",
            appVersion = "1.15.9",
            appCheckToken = null
        )
        assertEquals("songflip-app", withoutToken.header("x-web-client"))
        assertNull(withoutToken.header("X-Firebase-AppCheck"))

        val withBlankToken = AppCheckHelper.buildShazamTokenRequest(
            endpointUrl = "https://example.invalid/getShazamToken",
            appVersion = "1.15.9",
            appCheckToken = "   "
        )
        assertNull(withBlankToken.header("X-Firebase-AppCheck"))
    }

    @Test
    fun `default timeout accommodates Play Integrity cold handshake`() {
        assertTrue(AppCheckHelper.DEFAULT_TOKEN_TIMEOUT_MS >= 4000L)
    }

    @Test
    fun `buildShazamTokenRequest attaches x-appcheck-diag header and classifies exceptions`() {
        val reqWithDiag = AppCheckHelper.buildShazamTokenRequest(
            endpointUrl = "https://example.invalid/getShazamToken",
            appVersion = "1.16.19",
            appCheckToken = null,
            diagStatus = "timeout"
        )
        assertEquals("timeout", reqWithDiag.header("x-appcheck-diag"))
        assertNull(reqWithDiag.header("X-Firebase-AppCheck"))

        val okResult = AppCheckFetchResult(token = "jwt-123", diagStatus = "ok")
        assertEquals("jwt-123", okResult.token)
        assertEquals("ok", okResult.diagStatus)
        assertEquals("timeout", AppCheckHelper.classifyException(java.util.concurrent.TimeoutException("timed out")))
        assertEquals("attestation_failed", AppCheckHelper.classifyException(IllegalStateException("PlayIntegrity failed")))
        assertEquals("error", AppCheckHelper.classifyException(RuntimeException("unexpected")))
    }
}
