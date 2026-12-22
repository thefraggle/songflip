package de.goork.songflip.core.engine.oauth

import de.goork.songflip.core.engine.SecureKeyValuePort
import de.goork.songflip.core.model.PlaylistTrackItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemorySecurePort : SecureKeyValuePort {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

class PlaylistLibraryWriterTest {

    @Test
    fun testPkceS256Rfc7636VectorAndAuthorizeUrls() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val challenge = OAuthPkceHelper.computeS256CodeChallenge(verifier)
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge)

        val tidalUrl = OAuthPkceHelper.buildTidalAuthorizeUrl(
            clientId = "tidal_client_123",
            redirectUri = "songflip://oauth/callback",
            codeChallenge = challenge,
            state = "nonce_xyz"
        )
        assertTrue(tidalUrl.startsWith("https://login.tidal.com/authorize?"))
        assertTrue(tidalUrl.contains("code_challenge_method=S256"))
        assertTrue(tidalUrl.contains("scope=playlists.read+playlists.write") || tidalUrl.contains("scope=playlists.read%20playlists.write"))
    }

    @Test
    fun testConnectedMusicAuthStoreRoundtripAndDisconnect() {
        var now = 1_700_000_000_000L
        val store = ConnectedMusicAuthStore(InMemorySecurePort(), clockMs = { now })

        assertFalse(store.isConnected("tidal"))
        assertNull(store.getToken("tidal"))

        store.saveToken(
            providerKey = "tidal",
            token = OAuthProviderToken(
                accessToken = "acc_123",
                refreshToken = "ref_456",
                expiresAtMs = now + 3_600_000L,
                scope = "playlists.write"
            )
        )
        assertTrue(store.isConnected("tidal"))
        assertTrue(store.isAccessTokenFresh("tidal"))
        assertEquals("acc_123", store.getToken("tidal")?.accessToken)

        now += 3_600_000L
        assertFalse(store.isAccessTokenFresh("tidal"))

        store.disconnect("tidal")
        assertFalse(store.isConnected("tidal"))
        assertNull(store.getToken("tidal"))
    }

    @Test
    fun testCreateAppleMusicPlaylistSuccessAndErrors() = runTest {
        var capturedAuth: String? = null
        var capturedUserToken: String? = null
        var capturedBody = ""

        val mockEngine = MockEngine { request ->
            capturedAuth = request.headers[HttpHeaders.Authorization]
            capturedUserToken = request.headers["Music-User-Token"]
            capturedBody = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
            when (capturedUserToken) {
                "valid_user_token" -> respond(
                    content = """{"data":[{"id":"p.abc123","type":"library-playlists"}]}""",
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                "expired_token" -> respond(
                    content = """{"errors":[{"status":"401"}]}""",
                    status = HttpStatusCode.Unauthorized
                )
                else -> respond(
                    content = """{"errors":[{"status":"403"}]}""",
                    status = HttpStatusCode.Forbidden
                )
            }
        }

        val writer = PlaylistLibraryWriter(HttpClient(mockEngine))
        val success = writer.createAppleMusicPlaylist(
            title = "Roadtrip",
            description = "Converted by SongFlip",
            trackIds = listOf("1559885421", "1499378607"),
            developerToken = "dev_jwt_token",
            musicUserToken = "valid_user_token"
        )
        assertTrue(success is LibraryWriteResult.Success)
        assertEquals("p.abc123", success.playlistId)
        assertEquals("https://music.apple.com/library/playlist/p.abc123", success.openUrl)
        assertEquals(2, success.addedTracks)
        assertEquals("Bearer dev_jwt_token", capturedAuth)
        assertEquals("valid_user_token", capturedUserToken)
        assertTrue(capturedBody.contains("\"type\":\"songs\""))
        assertTrue(capturedBody.contains("1559885421"))

        val expired = writer.createAppleMusicPlaylist(
            title = "Roadtrip",
            description = null,
            trackIds = listOf("1559885421"),
            developerToken = "dev_jwt_token",
            musicUserToken = "expired_token"
        )
        assertTrue(expired is LibraryWriteResult.Failure)
        assertEquals(LibraryWriteError.AUTH_EXPIRED, expired.error)

        val noSub = writer.createAppleMusicPlaylist(
            title = "Roadtrip",
            description = null,
            trackIds = listOf("1559885421"),
            developerToken = "dev_jwt_token",
            musicUserToken = "no_sub_token"
        )
        assertTrue(noSub is LibraryWriteResult.Failure)
        assertEquals(LibraryWriteError.SUBSCRIPTION_REQUIRED, noSub.error)
    }

    @Test
    fun testCreateAppleMusicPlaylistUsesGlobalCatalogUrlWhenAvailable() = runTest {
        var mode = "globalId"
        val mockEngine = MockEngine {
            val payload = when (mode) {
                "globalId" -> """{"data":[{"id":"p.abc123","type":"library-playlists","attributes":{"playParams":{"id":"p.abc123","isLibrary":true,"globalId":"pl.u-KVXBD71"}}}]}"""
                else -> """{"data":[{"id":"p.abc123","type":"library-playlists","attributes":{"url":"https://music.apple.com/de/playlist/roadtrip/pl.u-KVXBD71","playParams":{"id":"p.abc123","isLibrary":true,"globalId":"pl.u-KVXBD71"}}}]}"""
            }
            respond(
                content = payload,
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }

        val writer = PlaylistLibraryWriter(HttpClient(mockEngine))
        val globalIdRes = writer.createAppleMusicPlaylist(
            title = "Roadtrip",
            description = null,
            trackIds = listOf("1559885421"),
            developerToken = "dev_jwt_token",
            musicUserToken = "valid_user_token"
        )
        assertTrue(globalIdRes is LibraryWriteResult.Success)
        assertEquals("https://music.apple.com/playlist/pl.u-KVXBD71", globalIdRes.openUrl)

        mode = "attrUrl"
        val attrUrlRes = writer.createAppleMusicPlaylist(
            title = "Roadtrip",
            description = null,
            trackIds = listOf("1559885421"),
            developerToken = "dev_jwt_token",
            musicUserToken = "valid_user_token"
        )
        assertTrue(attrUrlRes is LibraryWriteResult.Success)
        assertEquals("https://music.apple.com/de/playlist/roadtrip/pl.u-KVXBD71", attrUrlRes.openUrl)
    }

    @Test
    fun testCreateTidalPlaylistWithItemBatching() = runTest {
        val itemBatches = mutableListOf<Int>()
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            if (request.method == HttpMethod.Post && path == "/v2/playlists") {
                respond(
                    content = """{"data":{"id":"tidal-pl-999","type":"playlists"}}""",
                    status = HttpStatusCode.Created,
                    headers = headersOf(HttpHeaders.ContentType, "application/vnd.api+json")
                )
            } else if (request.method == HttpMethod.Post && path == "/v2/playlists/tidal-pl-999/relationships/items") {
                val bodyStr = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
                val count = Regex("\"type\"\\s*:\\s*\"tracks\"").findAll(bodyStr).count()
                itemBatches.add(count)
                respond(
                    content = "",
                    status = HttpStatusCode.NoContent
                )
            } else {
                respond(content = "", status = HttpStatusCode.NotFound)
            }
        }

        val writer = PlaylistLibraryWriter(HttpClient(mockEngine))
        val trackIds = (1..25).map { "1000$it" }
        val res = writer.createTidalPlaylist(
            title = "Hi-Res Mix",
            description = "SongFlip",
            trackIds = trackIds,
            accessToken = "tidal_access_xyz"
        )
        assertTrue(res is LibraryWriteResult.Success)
        assertEquals("tidal-pl-999", res.playlistId)
        assertEquals("https://tidal.com/playlist/tidal-pl-999", res.openUrl)
        assertEquals(25, res.addedTracks)
        assertEquals(listOf(20, 5), itemBatches)
    }

    @Test
    fun testRefreshTidalAccessTokenPreservesAndRotatesRefreshToken() = runTest {
        val mockEngine = MockEngine { request ->
            val bodyStr = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/v1/oauth2/token", request.url.encodedPath)
            assertTrue(bodyStr.contains("grant_type=refresh_token"))
            assertTrue(bodyStr.contains("client_id=tidal_cid"))

            if (bodyStr.contains("refresh_token=ref_keep")) {
                respond(
                    content = """{"access_token":"acc_new_1","expires_in":3600,"scope":"playlists.read playlists.write"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else if (bodyStr.contains("refresh_token=ref_rotate")) {
                respond(
                    content = """{"access_token":"acc_new_2","refresh_token":"ref_new_2","expires_in":7200}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                respond(content = """{"error":"invalid_grant"}""", status = HttpStatusCode.BadRequest)
            }
        }

        val writer = PlaylistLibraryWriter(HttpClient(mockEngine))
        val kept = writer.refreshTidalAccessToken("tidal_cid", "ref_keep")
        assertNotNull(kept)
        assertEquals("acc_new_1", kept.accessToken)
        assertEquals("ref_keep", kept.refreshToken)

        val rotated = writer.refreshTidalAccessToken("tidal_cid", "ref_rotate")
        assertNotNull(rotated)
        assertEquals("acc_new_2", rotated.accessToken)
        assertEquals("ref_new_2", rotated.refreshToken)

        val failed = writer.refreshTidalAccessToken("tidal_cid", "ref_expired")
        assertNull(failed)
    }

    @Test
    fun testExtractMatchedTrackIdsFromIdAndUrlFallbacks() {
        val writer = PlaylistLibraryWriter(HttpClient(MockEngine { respond("", HttpStatusCode.OK) }))
        val appleTracks = listOf(
            PlaylistTrackItem(title = "T1", artist = "A1", matched = true, targetId = "111", targetUrl = "https://music.apple.com/de/song/foo/111"),
            PlaylistTrackItem(title = "T2", artist = "A2", matched = true, targetId = null, targetUrl = "https://music.apple.com/de/album/bar/999?i=222"),
            PlaylistTrackItem(title = "T3", artist = "A3", matched = true, targetId = "", targetUrl = "https://music.apple.com/us/song/baz/333"),
            PlaylistTrackItem(title = "T4", artist = "A4", matched = true, targetId = "111", targetUrl = null), // duplicate
            PlaylistTrackItem(title = "T5", artist = "A5", matched = false, targetId = "444", targetUrl = "https://music.apple.com/us/song/qux/444")
        )
        assertEquals(listOf("111", "222", "333"), writer.extractMatchedTrackIds("appleMusic", appleTracks))

        val tidalTracks = listOf(
            PlaylistTrackItem(title = "T1", artist = "A1", matched = true, targetId = null, targetUrl = "https://tidal.com/browse/track/555666"),
            PlaylistTrackItem(title = "T2", artist = "A2", matched = true, targetId = "", targetUrl = "https://listen.tidal.com/track/777888"),
            PlaylistTrackItem(title = "T3", artist = "A3", matched = true, targetId = "999000", targetUrl = null)
        )
        assertEquals(listOf("555666", "777888", "999000"), writer.extractMatchedTrackIds("tidal", tidalTracks))

        val manyTracks = (1..250).map {
            PlaylistTrackItem(title = "T$it", artist = "A", matched = true, targetId = "$it")
        }
        assertEquals(200, writer.extractMatchedTrackIds("appleMusic", manyTracks).size)
    }

    @Test
    fun testFetchAppleMusicDeveloperToken() = runTest {
        var capturedAuth: String? = null
        var capturedAppCheck: String? = null
        var capturedClient: String? = null

        val mockEngine = MockEngine { request ->
            capturedAuth = request.headers[HttpHeaders.Authorization]
            capturedAppCheck = request.headers["X-Firebase-AppCheck"]
            capturedClient = request.headers["x-web-client"]
            respond(
                content = """{"token":"jwt_dev_123","expiresAt":1800000000000}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }

        val writer = PlaylistLibraryWriter(HttpClient(mockEngine))
        val res = writer.fetchAppleMusicDeveloperToken(
            endpointUrl = "https://cache.songflip.link/getAppleMusicDeveloperToken",
            proAuthToken = "pro_tok_abc",
            appCheckToken = "app_chk_xyz"
        )
        assertNotNull(res)
        assertEquals("jwt_dev_123", res.token)
        assertEquals(1800000000000L, res.expiresAtMs)
        assertEquals("Bearer pro_tok_abc", capturedAuth)
        assertEquals("app_chk_xyz", capturedAppCheck)
        assertEquals("songflip-app", capturedClient)
    }

    @Test
    fun testPkceAndStateUsePlatformCsprngAndUnbiasedRejectionSampling() {
        val draw1 = secureRandomBytes(32)
        val draw2 = secureRandomBytes(32)
        assertEquals(32, draw1.size)
        assertEquals(32, draw2.size)
        assertFalse(draw1.contentEquals(draw2), "Two 32-byte CSPRNG draws must not be equal")

        val unreserved = Regex("^[A-Za-z0-9\\-._~]+$")
        val verifiers = (1..50).map { OAuthPkceHelper.generateCodeVerifier(64) }
        verifiers.forEach { v ->
            assertEquals(64, v.length)
            assertTrue(unreserved.matches(v), "Invalid PKCE verifier char in: $v")
        }
        assertEquals(50, verifiers.toSet().size, "Expected 50 unique CSPRNG PKCE verifiers")

        val stateRegex = Regex("^[A-Za-z0-9]+$")
        val states = (1..50).map { OAuthPkceHelper.generateStateNonce(24) }
        states.forEach { s ->
            assertEquals(24, s.length)
            assertTrue(stateRegex.matches(s), "Invalid OAuth state char in: $s")
        }
        assertEquals(50, states.toSet().size, "Expected 50 unique CSPRNG OAuth states")

        // Rejection sampling check: for alphabet length 66, acceptLimit = 256 - (256 % 66) = 198.
        // Bytes 198, 255 must be rejected; 0 -> 'A', 65 -> '~'.
        var callCount = 0
        val sampled = OAuthPkceHelper.generateSecureRandomString(
            length = 2,
            alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        ) { _ ->
            callCount++
            if (callCount == 1) {
                byteArrayOf(198.toByte(), 255.toByte(), 0.toByte(), 65.toByte())
            } else {
                byteArrayOf(0.toByte())
            }
        }
        assertEquals("A~", sampled)
    }
}
