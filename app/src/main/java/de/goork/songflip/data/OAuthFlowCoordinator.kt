package de.goork.songflip.data

import android.content.Context
import de.goork.songflip.BuildConfig
import de.goork.songflip.core.engine.oauth.LibraryWriteError
import de.goork.songflip.core.engine.oauth.LibraryWriteResult
import de.goork.songflip.core.engine.oauth.OAuthPkceHelper
import de.goork.songflip.core.engine.oauth.OAuthProviderToken
import de.goork.songflip.core.engine.oauth.PlaylistLibraryWriter
import de.goork.songflip.core.model.PlaylistTrackItem
import de.goork.songflip.core.util.SongFlipLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.atomic.AtomicReference

sealed class LibrarySaveUiOutcome {
    data class Saved(val openUrl: String, val addedTracks: Int) : LibrarySaveUiOutcome()
    data object Cancelled : LibrarySaveUiOutcome()
    data class Failed(val error: LibraryWriteError) : LibrarySaveUiOutcome()
}

/**
 * Coordinates local-only OAuth 2.0 PKCE (TIDAL) and Apple MusicKit JS v3 Custom-Tab flows (#310).
 * Tokens remain encrypted on-device inside ProManager.musicAuthStore.
 */
object OAuthFlowCoordinator {
    const val REDIRECT_URI = "songflip://oauth/callback"
    private const val CALLBACK_TIMEOUT_MS = 180_000L

    private data class PendingAuth(
        val expectedState: String,
        val deferred: CompletableDeferred<Map<String, String>>,
        @Volatile var hasLeftHostActivity: Boolean = false
    )

    internal sealed interface AuthorizeOutcome<out T> {
        data class Success<T>(val value: T) : AuthorizeOutcome<T>
        data object Cancelled : AuthorizeOutcome<Nothing>
        data object LaunchFailed : AuthorizeOutcome<Nothing>
    }

    private val pendingAuthRef = AtomicReference<PendingAuth?>(null)
    private val lifecycleScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    @Volatile
    internal var browserLauncher: (Context?, String) -> Boolean = { ctx, url ->
        ctx != null && PackageUtils.openOAuthBrowser(ctx, url)
    }

    @Volatile
    private var cachedAppleMusicDevToken: Pair<String, Long>? = null

    internal fun beginPendingAuth(expectedState: String): CompletableDeferred<Map<String, String>> {
        val deferred = CompletableDeferred<Map<String, String>>()
        val prev = pendingAuthRef.getAndSet(PendingAuth(expectedState, deferred))
        prev?.deferred?.cancel()
        return deferred
    }

    internal fun clearPendingAuth(expectedState: String) {
        val current = pendingAuthRef.get()
        if (current != null && current.expectedState == expectedState) {
            pendingAuthRef.compareAndSet(current, null)
        }
    }

    fun onHostActivityPaused() {
        pendingAuthRef.get()?.hasLeftHostActivity = true
    }

    internal fun cancelPendingAuthIfAbandonedNow(): Boolean {
        val current = pendingAuthRef.get() ?: return false
        if (!current.hasLeftHostActivity || current.deferred.isCompleted) return false
        pendingAuthRef.compareAndSet(current, null)
        current.deferred.complete(mapOf("error" to "cancelled"))
        return true
    }

    fun onHostActivityResumed() {
        val current = pendingAuthRef.get() ?: return
        if (!current.hasLeftHostActivity || current.deferred.isCompleted) return
        lifecycleScope.launch {
            delay(750L)
            cancelPendingAuthIfAbandonedNow()
        }
    }

    internal suspend fun awaitBrowserAuthCallback(
        context: Context?,
        authUrl: String,
        state: String
    ): AuthorizeOutcome<Map<String, String>> {
        val deferred = beginPendingAuth(state)
        try {
            val launched = browserLauncher(context, authUrl)
            if (!launched) {
                return AuthorizeOutcome.LaunchFailed
            }
            val callback = withTimeoutOrNull(CALLBACK_TIMEOUT_MS) { deferred.await() }
                ?: return AuthorizeOutcome.Cancelled
            if (!callback["error"].isNullOrBlank()) {
                return AuthorizeOutcome.Cancelled
            }
            return AuthorizeOutcome.Success(callback)
        } catch (e: CancellationException) {
            throw e
        } finally {
            clearPendingAuth(state)
        }
    }

    /**
     * Strict RFC 3986 percent-decoding (UTF-8) without `application/x-www-form-urlencoded` `+` -> `' '`
     * conversion so unencoded `+` characters (e.g. Base64 / Apple Music user tokens) are preserved.
     * Throws [IllegalArgumentException] on truncated/non-hex `%` escapes or invalid UTF-8 sequences.
     */
    internal fun decodeRfc3986Component(encoded: String): String {
        if ('%' !in encoded) return encoded
        val out = ByteArrayOutputStream(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val c = encoded[i]
            if (c == '%') {
                if (i + 2 >= encoded.length) {
                    throw IllegalArgumentException("Truncated percent-encoding at index $i")
                }
                val hi = encoded[i + 1].digitToIntOrNull(16)
                    ?: throw IllegalArgumentException("Invalid hex digit in percent-encoding at index $i")
                val lo = encoded[i + 2].digitToIntOrNull(16)
                    ?: throw IllegalArgumentException("Invalid hex digit in percent-encoding at index $i")
                out.write((hi shl 4) or lo)
                i += 3
            } else if (c.code < 0x80) {
                out.write(c.code)
                i++
            } else {
                val cp = Character.codePointAt(encoded, i)
                val charCount = Character.charCount(cp)
                val utf8 = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)
                out.write(utf8)
                i += charCount
            }
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching {
            decoder.decode(ByteBuffer.wrap(out.toByteArray())).toString()
        }.getOrElse { err ->
            throw IllegalArgumentException("Invalid UTF-8 byte sequence in OAuth callback", err)
        }
    }

    /**
     * Parses both `?query` and `#fragment` parameters from `songflip://oauth/callback` without android.net.Uri.
     * Never throws on malformed external intent URIs; returns `emptyMap()` with a warning log instead.
     */
    internal fun parseOAuthCallbackUri(rawUri: String?): Map<String, String> {
        val raw = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyMap()
        if (!raw.startsWith(REDIRECT_URI)) return emptyMap()

        val afterPrefix = raw.removePrefix(REDIRECT_URI).let {
            if (it.startsWith("/")) it.substring(1) else it
        }
        if (afterPrefix.isNotEmpty() && afterPrefix[0] != '?' && afterPrefix[0] != '#') {
            return emptyMap()
        }

        return runCatching {
            val result = LinkedHashMap<String, String>()
            val hashIdx = afterPrefix.indexOf('#')
            val queryPart = (if (hashIdx >= 0) afterPrefix.substring(0, hashIdx) else afterPrefix)
                .removePrefix("?")
            val fragmentPart = if (hashIdx >= 0) afterPrefix.substring(hashIdx + 1) else ""

            fun parseSegment(segment: String) {
                if (segment.isBlank()) return
                for (pair in segment.split('&')) {
                    if (pair.isBlank()) continue
                    val eqIdx = pair.indexOf('=')
                    val rawKey = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
                    val rawVal = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
                    val key = decodeRfc3986Component(rawKey).trim()
                    val value = decodeRfc3986Component(rawVal)
                    if (key.isNotEmpty()) {
                        result[key] = value
                    }
                }
            }

            parseSegment(queryPart)
            parseSegment(fragmentPart)
            result
        }.getOrElse { err ->
            SongFlipLogger.w("OAuthFlowCoordinator", "Rejected malformed OAuth callback URI (${err::class.simpleName})")
            emptyMap()
        }
    }

    /**
     * Delivers an incoming callback URI to the awaiting flow only if the CSRF `state` matches.
     */
    fun onCallbackReceived(rawUri: String?): Boolean {
        val params = parseOAuthCallbackUri(rawUri)
        val current = pendingAuthRef.get() ?: return false
        val receivedState = params["state"]?.trim().orEmpty()
        if (receivedState.isEmpty() || receivedState != current.expectedState) {
            return false
        }
        pendingAuthRef.compareAndSet(current, null)
        current.deferred.complete(params)
        return true
    }

    suspend fun savePlaylistToConnectedLibrary(
        context: Context,
        targetPlatformKey: String,
        title: String,
        tracks: List<PlaylistTrackItem>,
        appLangCode: String
    ): LibrarySaveUiOutcome {
        val trackIds = PlaylistLibraryWriter.shared.extractMatchedTrackIds(targetPlatformKey, tracks)
        if (trackIds.isEmpty()) {
            return LibrarySaveUiOutcome.Failed(LibraryWriteError.INVALID_INPUT)
        }

        return when (targetPlatformKey) {
            "tidal" -> saveTidalPlaylist(context, title, trackIds)
            "appleMusic" -> saveAppleMusicPlaylist(context, title, trackIds, appLangCode)
            else -> LibrarySaveUiOutcome.Failed(LibraryWriteError.INVALID_INPUT)
        }
    }

    private suspend fun saveTidalPlaylist(
        context: Context,
        title: String,
        trackIds: List<String>
    ): LibrarySaveUiOutcome {
        val clientId = BuildConfig.TIDAL_CLIENT_ID.trim()
        if (clientId.isEmpty()) {
            return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)
        }

        val store = ProManager.musicAuthStore
        var token = store.getToken("tidal")
        if (token != null && !store.isAccessTokenFresh("tidal")) {
            val refreshed = withContext(Dispatchers.IO) {
                token?.refreshToken?.let {
                    PlaylistLibraryWriter.shared.refreshTidalAccessToken(clientId, it)
                }
            }
            if (refreshed != null) {
                ProManager.saveConnectedMusicToken("tidal", refreshed)
                token = refreshed
            } else {
                ProManager.disconnectMusicProvider("tidal")
                token = null
            }
        }

        if (token == null) {
            when (val authOutcome = runTidalPkceAuthorize(context, clientId)) {
                is AuthorizeOutcome.Success -> token = authOutcome.value
                AuthorizeOutcome.Cancelled -> return LibrarySaveUiOutcome.Cancelled
                AuthorizeOutcome.LaunchFailed -> return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)
            }
        }

        var result = withContext(Dispatchers.IO) {
            PlaylistLibraryWriter.shared.createTidalPlaylist(
                title = title,
                description = "Converted with SongFlip",
                trackIds = trackIds,
                accessToken = token.accessToken
            )
        }

        if (result is LibraryWriteResult.Failure && result.error == LibraryWriteError.AUTH_EXPIRED) {
            ProManager.disconnectMusicProvider("tidal")
            val reauthToken = when (val authOutcome = runTidalPkceAuthorize(context, clientId)) {
                is AuthorizeOutcome.Success -> authOutcome.value
                AuthorizeOutcome.Cancelled -> return LibrarySaveUiOutcome.Cancelled
                AuthorizeOutcome.LaunchFailed -> return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)
            }
            result = withContext(Dispatchers.IO) {
                PlaylistLibraryWriter.shared.createTidalPlaylist(
                    title = title,
                    description = "Converted with SongFlip",
                    trackIds = trackIds,
                    accessToken = reauthToken.accessToken
                )
            }
        }

        return when (result) {
            is LibraryWriteResult.Success -> LibrarySaveUiOutcome.Saved(result.openUrl, result.addedTracks)
            is LibraryWriteResult.Failure -> LibrarySaveUiOutcome.Failed(result.error)
        }
    }

    private suspend fun runTidalPkceAuthorize(context: Context, clientId: String): AuthorizeOutcome<OAuthProviderToken> {
        val codeVerifier = OAuthPkceHelper.generateCodeVerifier()
        val codeChallenge = OAuthPkceHelper.computeS256CodeChallenge(codeVerifier)
        val state = OAuthPkceHelper.generateStateNonce()
        val authorizeUrl = OAuthPkceHelper.buildTidalAuthorizeUrl(
            clientId = clientId,
            redirectUri = REDIRECT_URI,
            codeChallenge = codeChallenge,
            state = state
        )

        val callback = when (val outcome = awaitBrowserAuthCallback(context, authorizeUrl, state)) {
            is AuthorizeOutcome.Success -> outcome.value
            AuthorizeOutcome.Cancelled -> return AuthorizeOutcome.Cancelled
            AuthorizeOutcome.LaunchFailed -> return AuthorizeOutcome.LaunchFailed
        }
        val code = callback["code"]?.trim()?.takeIf { it.isNotEmpty() } ?: return AuthorizeOutcome.Cancelled

        val exchanged = withContext(Dispatchers.IO) {
            PlaylistLibraryWriter.shared.exchangeTidalCodeForToken(
                clientId = clientId,
                code = code,
                redirectUri = REDIRECT_URI,
                codeVerifier = codeVerifier
            )
        } ?: return AuthorizeOutcome.LaunchFailed

        ProManager.saveConnectedMusicToken("tidal", exchanged)
        return AuthorizeOutcome.Success(exchanged)
    }

    private suspend fun saveAppleMusicPlaylist(
        context: Context,
        title: String,
        trackIds: List<String>,
        appLangCode: String
    ): LibrarySaveUiOutcome {
        val devToken = fetchOrReuseAppleMusicDeveloperToken(context)
            ?: return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)

        val store = ProManager.musicAuthStore
        var userToken = store.getToken("appleMusic")?.accessToken?.takeIf { it.isNotBlank() }
        if (userToken == null) {
            when (val authOutcome = runAppleMusicWebBridgeAuthorize(context, devToken, appLangCode)) {
                is AuthorizeOutcome.Success -> userToken = authOutcome.value
                AuthorizeOutcome.Cancelled -> return LibrarySaveUiOutcome.Cancelled
                AuthorizeOutcome.LaunchFailed -> return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)
            }
        }

        var result = withContext(Dispatchers.IO) {
            PlaylistLibraryWriter.shared.createAppleMusicPlaylist(
                title = title,
                description = "Converted with SongFlip",
                trackIds = trackIds,
                developerToken = devToken,
                musicUserToken = userToken
            )
        }

        if (result is LibraryWriteResult.Failure && result.error == LibraryWriteError.AUTH_EXPIRED) {
            ProManager.disconnectMusicProvider("appleMusic")
            val reauthUserToken = when (val authOutcome = runAppleMusicWebBridgeAuthorize(context, devToken, appLangCode)) {
                is AuthorizeOutcome.Success -> authOutcome.value
                AuthorizeOutcome.Cancelled -> return LibrarySaveUiOutcome.Cancelled
                AuthorizeOutcome.LaunchFailed -> return LibrarySaveUiOutcome.Failed(LibraryWriteError.API_ERROR)
            }
            result = withContext(Dispatchers.IO) {
                PlaylistLibraryWriter.shared.createAppleMusicPlaylist(
                    title = title,
                    description = "Converted with SongFlip",
                    trackIds = trackIds,
                    developerToken = devToken,
                    musicUserToken = reauthUserToken
                )
            }
        }

        return when (result) {
            is LibraryWriteResult.Success -> LibrarySaveUiOutcome.Saved(result.openUrl, result.addedTracks)
            is LibraryWriteResult.Failure -> LibrarySaveUiOutcome.Failed(result.error)
        }
    }

    private suspend fun fetchOrReuseAppleMusicDeveloperToken(context: Context): String? {
        val now = System.currentTimeMillis()
        val cached = cachedAppleMusicDevToken
        if (cached != null && cached.second - 60_000L > now) {
            return cached.first
        }

        val cacheBase = BuildConfig.BACKEND_CACHE_URL.trim().trimEnd('/')
        if (cacheBase.isEmpty()) return null
        val proToken = ProManager.getAuthToken()
        if (proToken.isBlank()) return null

        val fetched = withContext(Dispatchers.IO) {
            val appCheck = AppCheckHelper.getAppCheckTokenOrNull(context)
            PlaylistLibraryWriter.shared.fetchAppleMusicDeveloperToken(
                endpointUrl = "$cacheBase/getAppleMusicDeveloperToken",
                proAuthToken = proToken,
                appCheckToken = appCheck
            )
        } ?: return null

        cachedAppleMusicDevToken = fetched.token to fetched.expiresAtMs
        return fetched.token
    }

    private suspend fun runAppleMusicWebBridgeAuthorize(
        context: Context,
        developerToken: String,
        appLangCode: String
    ): AuthorizeOutcome<String> {
        val cacheBase = BuildConfig.BACKEND_CACHE_URL.trim().trimEnd('/')
        if (cacheBase.isEmpty()) return AuthorizeOutcome.LaunchFailed

        val state = OAuthPkceHelper.generateStateNonce()
        val lang = if (appLangCode.lowercase().startsWith("de")) "de" else "en"
        val bridgeUrl = "$cacheBase/auth/apple-music.html?lang=$lang" +
            "#dev_token=${URLEncoder.encode(developerToken, "UTF-8")}" +
            "&state=${URLEncoder.encode(state, "UTF-8")}"

        val callback = when (val outcome = awaitBrowserAuthCallback(context, bridgeUrl, state)) {
            is AuthorizeOutcome.Success -> outcome.value
            AuthorizeOutcome.Cancelled -> return AuthorizeOutcome.Cancelled
            AuthorizeOutcome.LaunchFailed -> return AuthorizeOutcome.LaunchFailed
        }
        val musicUserToken = callback["music_user_token"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: return AuthorizeOutcome.Cancelled

        ProManager.saveConnectedMusicToken(
            "appleMusic",
            OAuthProviderToken(
                accessToken = musicUserToken,
                refreshToken = null,
                expiresAtMs = null,
                scope = "musickit"
            )
        )
        return AuthorizeOutcome.Success(musicUserToken)
    }
}
