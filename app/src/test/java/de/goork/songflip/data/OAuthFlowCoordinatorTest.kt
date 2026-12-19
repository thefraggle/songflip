package de.goork.songflip.data

import android.content.Context
import android.content.SharedPreferences
import de.goork.songflip.core.engine.oauth.OAuthProviderToken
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
}
