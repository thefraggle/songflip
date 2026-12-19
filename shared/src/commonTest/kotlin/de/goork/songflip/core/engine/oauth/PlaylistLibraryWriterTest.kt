package de.goork.songflip.core.engine.oauth

import de.goork.songflip.core.engine.SecureKeyValuePort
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
        assertTrue(tidalUrl.contains("scope=playlists.write"))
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
}
