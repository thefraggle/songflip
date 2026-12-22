package de.goork.songflip.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import de.goork.songflip.core.engine.oauth.OAuthProviderToken
import de.goork.songflip.core.util.SongFlipLogger
import de.goork.songflip.ui.OAuthCallbackActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySharedPreferences : SharedPreferences {
    val data = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = data
    override fun getString(key: String?, defValue: String?): String? = (data[key] as? String) ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private val removals = linkedSetOf<String>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
            if (key != null) { pending[key] = value; removals.remove(key) }
        }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun remove(key: String?): SharedPreferences.Editor = apply {
            if (key != null) { removals.add(key); pending.remove(key) }
        }
        override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) data.clear()
            for (r in removals) data.remove(r)
            for ((k, v) in pending) {
                if (v == null) data.remove(k) else data[k] = v
            }
        }
    }
}

class OAuthFlowCoordinatorTest {

    @Test
    fun parseOAuthCallbackUriHandlesQueryAndFragment() {
        val tidalParams = OAuthFlowCoordinator.parseOAuthCallbackUri(
            "songflip://oauth/callback?code=auth_code_123&state=nonce_abc"
        )
        assertEquals("auth_code_123", tidalParams["code"])
        assertEquals("nonce_abc", tidalParams["state"])

        val appleParams = OAuthFlowCoordinator.parseOAuthCallbackUri(
            "songflip://oauth/callback#provider=appleMusic&music_user_token=tok%2B1%2F2&state=nonce_xyz"
        )
        assertEquals("appleMusic", appleParams["provider"])
        assertEquals("tok+1/2", appleParams["music_user_token"])
        assertEquals("nonce_xyz", appleParams["state"])

        val invalid = OAuthFlowCoordinator.parseOAuthCallbackUri("https://evil.example/?code=1&state=2")
        assertTrue(invalid.isEmpty())
    }

    @Test
    fun onCallbackReceivedRejectsMismatchedStateAndCompletesMatchingState() {
        val deferred = OAuthFlowCoordinator.beginPendingAuth("expected_state_1")
        try {
            assertFalse(
                OAuthFlowCoordinator.onCallbackReceived(
                    "songflip://oauth/callback?code=hijack&state=wrong_state"
                )
            )
            assertFalse(deferred.isCompleted)

            assertTrue(
                OAuthFlowCoordinator.onCallbackReceived(
                    "songflip://oauth/callback?code=good_code&state=expected_state_1"
                )
            )
            assertTrue(deferred.isCompleted)
            assertEquals("good_code", deferred.getCompleted()["code"])
        } finally {
            OAuthFlowCoordinator.clearPendingAuth("expected_state_1")
        }
    }

    @Test
    fun proManagerEncryptsOAuthTokensAndNeverStoresPlaintext() {
        val fakePrefs = InMemorySharedPreferences()
        val method = ProManager::class.java.declaredMethods.firstOrNull {
            it.name.contains("configureForTesting")
        }
        // Fallback: use reflection on ProManager fields if configureForTesting has different signature
        ProManager.resetProForTesting()
        val prefsField = ProManager::class.java.getDeclaredField("prefs").apply { isAccessible = true }
        val cipherField = ProManager::class.java.getDeclaredField("storageCipher").apply { isAccessible = true }
        val testCipherClass = Class.forName("de.goork.songflip.data.ProManager\$JvmTestStorageCipher")
        val testCipherInstance = testCipherClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)

        prefsField.set(ProManager, fakePrefs)
        cipherField.set(ProManager, testCipherInstance)

        ProManager.saveConnectedMusicToken(
            "tidal",
            OAuthProviderToken(
                accessToken = "secret_tidal_access_xyz",
                refreshToken = "secret_tidal_refresh_abc",
                expiresAtMs = 1_900_000_000_000L,
                scope = "playlists.read playlists.write"
            )
        )

        val rawStored = fakePrefs.data["oauth_token_tidal"] as? String
        assertNotNull(rawStored)
        assertTrue(rawStored!!.startsWith("enc_v1:"))
        assertFalse(rawStored.contains("secret_tidal_access_xyz"))

        val decrypted = ProManager.musicAuthStore.getToken("tidal")
        assertEquals("secret_tidal_access_xyz", decrypted?.accessToken)
        assertEquals("secret_tidal_refresh_abc", decrypted?.refreshToken)
        assertTrue(ProManager.connectedMusicProviders.value.contains("tidal"))

        ProManager.disconnectMusicProvider("tidal")
        assertFalse(ProManager.connectedMusicProviders.value.contains("tidal"))
        assertFalse(fakePrefs.data.containsKey("oauth_token_tidal"))

        ProManager.resetProForTesting()
    }

    @Test
    fun proManagerPlaylistWebShareUrl_matchesBackend16CharHash() {
        val url = "https://open.spotify.com/playlist/0ZadDIUj0EIEnuHeo35Rz9?si=test"
        assertEquals(
            "https://songflip.link/p/81cc6d51c646a20e",
            ProManager.getPlaylistWebShareUrl(url, "appleMusic_playlist")
        )
        assertEquals(
            "https://songflip.link/p/52d0ebc5bd3b3905",
            ProManager.getPlaylistWebShareUrl(url, "youtubeMusic")
        )
    }

    @Test
    fun cancelPendingAuthIfAbandonedNow_onlyCancelsAfterHostActivityPause() {
        val deferred = OAuthFlowCoordinator.beginPendingAuth("state_cancel")
        try {
            // Before host activity pauses (browser not yet left), do not cancel
            assertFalse(OAuthFlowCoordinator.cancelPendingAuthIfAbandonedNow())
            assertFalse(deferred.isCompleted)

            // After host activity pauses (user was in Custom Tab) and returns without callback
            OAuthFlowCoordinator.onHostActivityPaused()
            assertTrue(OAuthFlowCoordinator.cancelPendingAuthIfAbandonedNow())
            assertTrue(deferred.isCompleted)
            assertEquals("cancelled", deferred.getCompleted()["error"])
        } finally {
            OAuthFlowCoordinator.clearPendingAuth("state_cancel")
        }
    }

    @Test
    fun runAppleMusicWebBridgeAuthorize_failsImmediatelyWhenBrowserLaunchFails() = kotlinx.coroutines.runBlocking {
        val originalLauncher = OAuthFlowCoordinator.browserLauncher
        OAuthFlowCoordinator.browserLauncher = { _, _ -> false }
        try {
            val outcome = OAuthFlowCoordinator.awaitBrowserAuthCallback(
                context = null,
                authUrl = "https://cache.songflip.link/auth/apple-music.html?lang=de#dev_token=tok&state=st",
                state = "st"
            )
            assertTrue(outcome is OAuthFlowCoordinator.AuthorizeOutcome.LaunchFailed)
        } finally {
            OAuthFlowCoordinator.browserLauncher = originalLauncher
        }
    }

    @Test
    fun parseOAuthCallbackUri_doesNotCrashOnMalformedPercentEncodingAndLogsWarning() {
        val originalHandler = SongFlipLogger.handler
        val warnings = mutableListOf<String>()
        SongFlipLogger.handler = { level, tag, message, _ ->
            if (level == SongFlipLogger.Level.WARN) {
                warnings.add("$tag:$message")
            }
        }
        val deferred = OAuthFlowCoordinator.beginPendingAuth("expected_state_safe")
        try {
            val malformedPercentUris = listOf(
                "songflip://oauth/callback?state=%ZZ&code=secret_abc",
                "songflip://oauth/callback?state=abc%",
                "songflip://oauth/callback?state=%2",
                "songflip://oauth/callback#music_user_token=%GG&state=st",
                "songflip://oauth/callback?state=%FF"
            )
            for (uri in malformedPercentUris) {
                warnings.clear()
                val parsed = OAuthFlowCoordinator.parseOAuthCallbackUri(uri)
                assertTrue("Expected emptyMap for malformed URI: $uri", parsed.isEmpty())
                assertTrue("Expected WARN log for malformed URI: $uri", warnings.isNotEmpty())
                assertFalse("Warning must not leak raw secret/token", warnings.any { it.contains("secret_abc") })
                assertFalse(OAuthFlowCoordinator.onCallbackReceived(uri))
            }

            val evilPrefix = OAuthFlowCoordinator.parseOAuthCallbackUri("songflip://oauth/callback_evil?code=1&state=2")
            assertTrue("Must reject path-prefix bypass", evilPrefix.isEmpty())
            assertFalse(deferred.isCompleted)
        } finally {
            SongFlipLogger.handler = originalHandler
            OAuthFlowCoordinator.clearPendingAuth("expected_state_safe")
        }
    }

    @Test
    fun parseOAuthCallbackUri_preservesLiteralPlusWhileDecodingPercent2B() {
        val params = OAuthFlowCoordinator.parseOAuthCallbackUri(
            "songflip://oauth/callback#provider=appleMusic&music_user_token=abc+def%2Bghi%20jkl%2F1==&state=nonce+1"
        )
        assertEquals("appleMusic", params["provider"])
        assertEquals("abc+def+ghi jkl/1==", params["music_user_token"])
        assertEquals("nonce+1", params["state"])
    }

    @Test
    fun oauthCallbackActivity_bringToFrontFlagsIncludeNewTaskClearTopSingleTop() {
        val flags = OAuthCallbackActivity.MAIN_ACTIVITY_BRING_TO_FRONT_FLAGS
        assertTrue((flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((flags and Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
        assertTrue((flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
    }
}
