package de.goork.songflip.core.engine.oauth

import de.goork.songflip.core.engine.SecureKeyValuePort
import de.goork.songflip.core.engine.getCurrentTimeMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class OAuthProviderToken(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtMs: Long? = null,
    val scope: String? = null
)

/**
 * Local-only encrypted token store backed by Android Keystore / iOS Keychain via SecureKeyValuePort (#310).
 * User OAuth tokens never leave the device.
 */
class ConnectedMusicAuthStore(
    private val storage: SecureKeyValuePort,
    private val clockMs: () -> Long = { getCurrentTimeMillis() }
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun storageKey(providerKey: String): String =
        "oauth_token_${providerKey.trim().lowercase()}"

    fun saveToken(providerKey: String, token: OAuthProviderToken) {
        storage.putString(storageKey(providerKey), json.encodeToString(token))
    }

    fun getToken(providerKey: String): OAuthProviderToken? {
        val raw = storage.getString(storageKey(providerKey)) ?: return null
        return try {
            json.decodeFromString<OAuthProviderToken>(raw)
        } catch (_: Throwable) {
            null
        }
    }

    fun isConnected(providerKey: String): Boolean {
        return getToken(providerKey)?.accessToken?.isNotBlank() == true
    }

    fun isAccessTokenFresh(providerKey: String, safetyMarginMs: Long = 60_000L): Boolean {
        val token = getToken(providerKey) ?: return false
        if (token.accessToken.isBlank()) return false
        val exp = token.expiresAtMs ?: return true
        return (exp - safetyMarginMs) > clockMs()
    }

    fun disconnect(providerKey: String) {
        storage.remove(storageKey(providerKey))
    }
}
