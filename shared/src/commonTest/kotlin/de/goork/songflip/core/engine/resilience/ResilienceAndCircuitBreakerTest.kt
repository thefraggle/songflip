package de.goork.songflip.core.engine.resilience

import de.goork.songflip.core.engine.MetadataExtractor
import de.goork.songflip.core.engine.resolvers.AppleMusicResolver
import de.goork.songflip.core.engine.resolvers.DeezerResolver
import de.goork.songflip.core.engine.resolvers.QobuzResolver
import de.goork.songflip.core.engine.resolvers.SoundCloudResolver
import de.goork.songflip.core.engine.resolvers.SpotifyResolver
import de.goork.songflip.core.engine.resolvers.TidalResolver
import de.goork.songflip.core.engine.resolvers.YouTubeMusicResolver
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResilienceAndCircuitBreakerTest {

    @Test
    fun testPlatformCircuitBreakerLifecycle() {
        var currentTime = 1000000L
        val cb = PlatformCircuitBreaker(clock = { currentTime }, defaultCooldownMs = 300_000L)

        // 1. Initial state: host is allowed
        assertTrue(cb.canExecute("api.deezer.com"))
        assertFalse(cb.isHostOpen("api.deezer.com"))
        assertEquals(0L, cb.getCooldownRemainingSeconds("api.deezer.com"))

        // 2. Record rate limit (e.g. 60 seconds)
        cb.recordRateLimit("api.deezer.com", retryAfterSeconds = 60L)
        assertFalse(cb.canExecute("api.deezer.com"))
        assertTrue(cb.isHostOpen("api.deezer.com"))
        assertEquals(60L, cb.getCooldownRemainingSeconds("api.deezer.com"))

        // 3. Advance time by 30 seconds -> still open
        currentTime += 30_000L
        assertFalse(cb.canExecute("api.deezer.com"))
        assertEquals(30L, cb.getCooldownRemainingSeconds("api.deezer.com"))

        // 4. Advance time past cooldown (e.g. +31 seconds -> total 61s elapsed) -> half-open probe allowed
        currentTime += 31_000L
        assertTrue(cb.canExecute("api.deezer.com"))

        // 5. Successful response closes the circuit
        cb.recordSuccess("api.deezer.com")
        assertTrue(cb.canExecute("api.deezer.com"))
        assertFalse(cb.isHostOpen("api.deezer.com"))
    }

    @Test
    fun testDynamicTokenRegistry() {
        DynamicTokenRegistry.reset()
        assertEquals("CzET4vdadNUFQ5JU", DynamicTokenRegistry.getTidalToken())
        assertEquals("712109809", DynamicTokenRegistry.getQobuzAppId())
        assertTrue(DynamicTokenRegistry.DEFAULT_QOBUZ_APP_ID.isNotBlank(), "DEFAULT_QOBUZ_APP_ID must never be blank (causes Qobuz HTTP 500)")
        assertTrue(DynamicTokenRegistry.DEFAULT_TIDAL_TOKEN.isNotBlank(), "DEFAULT_TIDAL_TOKEN must never be blank (causes Tidal HTTP 400/401)")

        DynamicTokenRegistry.setToken(DynamicTokenRegistry.KEY_TIDAL_TOKEN, "new-tidal-token-123")
        DynamicTokenRegistry.setToken(DynamicTokenRegistry.KEY_QOBUZ_APP_ID, "new-qobuz-app-456")
        assertEquals("new-tidal-token-123", DynamicTokenRegistry.getTidalToken())
        assertEquals("new-qobuz-app-456", DynamicTokenRegistry.getQobuzAppId())

        DynamicTokenRegistry.reset()
        assertEquals("CzET4vdadNUFQ5JU", DynamicTokenRegistry.getTidalToken())
        assertEquals("712109809", DynamicTokenRegistry.getQobuzAppId())
    }

    @Test
    fun testDeezerResolverAbortsVariantCascadeOnQuotaError() = runTest {
        var callCount = 0
        val cb = PlatformCircuitBreaker(clock = { 1000000L }, defaultCooldownMs = 300_000L)
        val mockEngine = MockEngine { request ->
            callCount++
            respond(
                content = """{"error":{"type":"OAuthException","message":"Quota limit exceeded","code":4}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val resolver = DeezerResolver(client = HttpClient(mockEngine), circuitBreaker = cb)

        val outcome = resolver.resolveTrackDetailed("Daft Punk - Get Lucky (Radio Edit) feat. Pharrell Williams")
        assertTrue(outcome.isRateLimited)
        assertTrue(outcome is ResolutionOutcome.RateLimited)
        // CRITICAL INVARIANT (#198): Only 1 network request must be dispatched.
        // Stripped, noParens, and collaboration query variations must NOT be attempted!
        assertEquals(1, callCount)
        assertTrue(cb.isHostOpen("api.deezer.com"))
    }

    @Test
    fun testDeezerResolverAbortsVariantCascadeOnHttp429() = runTest {
        var callCount = 0
        val cb = PlatformCircuitBreaker(clock = { 1000000L }, defaultCooldownMs = 300_000L)
        val mockEngine = MockEngine { request ->
            callCount++
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf("Retry-After", "120")
            )
        }
        val resolver = DeezerResolver(client = HttpClient(mockEngine), circuitBreaker = cb)

        val outcome = resolver.resolveTrackDetailed("Queen - Bohemian Rhapsody (2011 Remaster)")
        assertTrue(outcome.isRateLimited)
        assertEquals(1, callCount)
        assertTrue(cb.isHostOpen("api.deezer.com"))
        assertEquals(120L, cb.getCooldownRemainingSeconds("api.deezer.com"))
    }

    @Test
    fun testTidalResolverAbortsVariantCascadeOnHttp429() = runTest {
        var callCount = 0
        val cb = PlatformCircuitBreaker(clock = { 1000000L }, defaultCooldownMs = 300_000L)
        val mockEngine = MockEngine { request ->
            callCount++
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf("Retry-After", "90")
            )
        }
        val resolver = TidalResolver(client = HttpClient(mockEngine), circuitBreaker = cb)

        val outcome = resolver.resolveTrackDetailed("Radiohead - Creep (Remastered)")
        assertTrue(outcome.isRateLimited)
        // Both api.tidal.com and listen.tidal.com get tried once on the primary variant, but
        // variant 2 (stripped), variant 3 (noParens), variant 4 (collaboration) MUST NOT run!
        assertTrue(callCount <= 2, "Expected at most 2 calls across baseUrls, got $callCount")
    }

    @Test
    fun testTidalResolverUsesOpenApiV2WhenBearerTokenIsProvided() = runTest {
        var capturedUrl = ""
        var capturedAuth = ""
        val cb = PlatformCircuitBreaker(clock = { 1000000L }, defaultCooldownMs = 300_000L)
        val mockEngine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedAuth = request.headers["Authorization"] ?: ""
            respond(
                content = """
                    {
                      "data": [{
                        "id": "Daft Punk - Around the World",
                        "type": "searchResults",
                        "relationships": {
                          "tracks": { "data": [{ "id": "998877", "type": "tracks" }] }
                        }
                      }],
                      "included": [
                        {
                          "id": "998877",
                          "type": "tracks",
                          "attributes": { "title": "Around the World", "popularity": 0.9 },
                          "relationships": {
                            "artists": { "data": [{ "id": "42", "type": "artists" }] }
                          }
                        },
                        {
                          "id": "42",
                          "type": "artists",
                          "attributes": { "name": "Daft Punk", "popularity": 0.95 }
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Type", "application/vnd.tidal.v1+json")
            )
        }
        val resolver = TidalResolver(
            client = HttpClient(mockEngine),
            circuitBreaker = cb,
            bearerTokenProvider = { "oauth-bearer-123" }
        )

        val outcome = resolver.resolveTrackDetailed("Daft Punk - Around the World")
        assertTrue(outcome is ResolutionOutcome.Success)
        assertEquals("https://tidal.com/browse/track/998877", outcome.getOrNull())
        assertTrue(capturedUrl.startsWith("https://openapi.tidal.com/v2/searchResults?filter%5Bquery%5D="))
        assertTrue(capturedUrl.contains("include=tracks%2Cartists"))
        assertEquals("Bearer oauth-bearer-123", capturedAuth)
    }

    @Test
    fun testTidalResolverSkipsRetiredV1EndpointsWhenLegacyDisabledAndNoBearer() = runTest {
        var callCount = 0
        val mockEngine = MockEngine {
            callCount++
            respond(
                content = "Unauthorized",
                status = HttpStatusCode.Unauthorized
            )
        }
        val resolver = TidalResolver(
            client = HttpClient(mockEngine),
            bearerTokenProvider = { null },
            enableLegacyV1Search = false
        )

        val trackOutcome = resolver.resolveTrackDetailed("Daft Punk - Around the World")
        val albumOutcome = resolver.resolveAlbumDetailed("Daft Punk - Discovery")
        val artistResult = resolver.resolveArtist("Daft Punk")

        assertTrue(trackOutcome is ResolutionOutcome.NotFound)
        assertTrue(albumOutcome is ResolutionOutcome.NotFound)
        assertNull(artistResult)
        assertEquals(0, callCount)
    }

    @Test
    fun testTidalResolverArtistCachesUnauthorizedHosts() = runTest {
        var callCount = 0
        val mockEngine = MockEngine {
            callCount++
            respond(
                content = "Unauthorized",
                status = HttpStatusCode.Unauthorized
            )
        }
        val resolver = TidalResolver(
            client = HttpClient(mockEngine),
            bearerTokenProvider = { null },
            enableLegacyV1Search = true
        )

        assertNull(resolver.resolveArtist("Daft Punk"))
        assertEquals(1, callCount)

        // Second call must skip cached unauthorized v1 host
        assertNull(resolver.resolveArtist("Justice"))
        assertEquals(1, callCount)
    }

    @Test
    fun testSoundCloudResolverAndMetadataExtractorTripCircuitBreakerOnHttp403() = runTest {
        var callCount = 0
        val cb = PlatformCircuitBreaker(clock = { 1000000L }, defaultCooldownMs = 900_000L)
        val mockEngine = MockEngine {
            callCount++
            respond(
                content = "Forbidden",
                status = HttpStatusCode.Forbidden
            )
        }
        val client = HttpClient(mockEngine)
        val json = Json { ignoreUnknownKeys = true }

        val scResolver = SoundCloudResolver(client = client, circuitBreaker = cb)
        assertNull(scResolver.resolveTrack("Daft Punk - One More Time"))
        assertEquals(1, callCount)
        assertTrue(cb.isHostOpen("soundcloud.com"))

        // Second call during cooldown skips network
        assertNull(scResolver.resolveTrack("Justice - Genesis"))
        assertEquals(1, callCount)

        // MetadataExtractor uses circuit breaker + slug fallback
        val extractor = MetadataExtractor(
            client = client,
            json = json,
            appleMusicResolver = AppleMusicResolver(client, json),
            deezerResolver = DeezerResolver(client, json, cb),
            youTubeMusicResolver = YouTubeMusicResolver(client),
            spotifyResolver = SpotifyResolver(client, json),
            qobuzResolver = QobuzResolver(client, json),
            circuitBreaker = cb
        )
        val extracted = extractor.extractTrackInfo("https://soundcloud.com/user-560156833/cypress-hill-horrorcore-we-are")
        assertEquals("cypress hill horrorcore we are", extracted)
        assertEquals(1, callCount)

        // Idagio OG metadata trips host circuit breaker on 403 and falls back to slug
        val idagio1 = extractor.extractTrackInfo("https://app.idagio.com/recordings/beethoven-symphony-no-5")
        assertEquals("beethoven symphony no 5", idagio1)
        assertEquals(2, callCount)
        assertTrue(cb.isHostOpen("app.idagio.com"))

        val idagio2 = extractor.extractTrackInfo("https://app.idagio.com/recordings/bach-toccata")
        assertEquals("bach toccata", idagio2)
        assertEquals(2, callCount)
    }
}
