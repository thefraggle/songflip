package de.goork.songflip.core.engine

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortLinkResolverTest {

    @Test
    fun testSuccessfulShortLinkResolutionCachesResult() = runTest {
        val mockEngine = MockEngine { request ->
            if (request.url.toString().contains("spotify.link")) {
                respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf("Location", listOf("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"))
                )
            } else {
                respond(
                    content = "OK",
                    status = HttpStatusCode.OK
                )
            }
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val shortUrl = "https://spotify.link/AbCdEf"
        val resolved = resolver.resolveCanonicalUrl(shortUrl)

        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", resolved)
        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", resolver.getCachedUrl(shortUrl))
    }

    @Test
    fun testFailedResolutionDoesNotPoisonCache() = runTest {
        val mockEngine = MockEngine { _ ->
            throw RuntimeException("Network connection failed / offline")
        }
        val client = HttpClient(mockEngine)
        val resolver = ShortLinkResolver(client) { null }

        val shortUrl = "https://spotify.link/FailedNetwork123"
        val fallback = resolver.resolveCanonicalUrl(shortUrl)

        // Must normalize and return the URL, but must NOT poison cache (#D8)
        assertEquals("https://spotify.link/FailedNetwork123", fallback)
        assertNull(resolver.getCachedUrl(shortUrl), "Unresolved shortlink must not be stored in cache")
    }

    @Test
    fun testShortLinkToShortLinkLoopDoesNotCacheUnresolvedDomain() = runTest {
        val mockEngine = MockEngine { request ->
            // Simulates redirecting to another short domain without reaching a real target
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf("Location", listOf("https://spoti.fi/AnotherShortLink"))
            )
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val initial = "https://spotify.link/StartShortLink"
        val result = resolver.resolveCanonicalUrl(initial)

        assertEquals("https://spoti.fi/AnotherShortLink", result)
        assertNull(resolver.getCachedUrl(initial), "Shortlink destination should not be cached as final target")
    }

    @Test
    fun testUnsafeHttpOrLocalRedirectIsRejectedAndNotCached() = runTest {
        val mockEngine = MockEngine {
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf("Location", listOf("http://127.0.0.1:8080/internal"))
            )
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val initial = "https://spotify.link/EvilRedirect"
        val result = resolver.resolveCanonicalUrl(initial)

        assertEquals(initial, result)
        assertNull(resolver.getCachedUrl(initial), "Unsafe redirect target must not be cached")
    }

    @Test
    fun testOnSoundCloudHeadFailureFallsBackToGetLocationHeader() = runTest {
        val mockEngine = MockEngine { request ->
            val reqUrl = request.url.toString()
            if (reqUrl.contains("on.soundcloud.com")) {
                if (request.method == HttpMethod.Head) {
                    respond(content = "", status = HttpStatusCode.MethodNotAllowed)
                } else {
                    respond(
                        content = "",
                        status = HttpStatusCode.Found,
                        headers = headersOf(
                            "Location",
                            listOf("https://m.soundcloud.com/vcl432/dark-light?ref=clipboard&p=a&c=0")
                        )
                    )
                }
            } else {
                respond(content = "OK", status = HttpStatusCode.OK)
            }
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val shortUrl = "https://on.soundcloud.com/abc123"
        val resolved = resolver.resolveCanonicalUrl(shortUrl)

        assertEquals("https://soundcloud.com/vcl432/dark-light", resolved)
        assertEquals("https://soundcloud.com/vcl432/dark-light", resolver.getCachedUrl(shortUrl))
    }

    @Test
    fun testOnSoundCloudHtmlCanonicalFallback() = runTest {
        val mockEngine = MockEngine { request ->
            if (request.method == HttpMethod.Head) {
                respond(content = "", status = HttpStatusCode.NotFound)
            } else {
                respond(
                    content = """<html><head><meta property="og:url" content="https://soundcloud.com/forss/flickermood" /></head></html>""",
                    status = HttpStatusCode.OK
                )
            }
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val shortUrl = "https://on.soundcloud.com/htmlHop"
        val resolved = resolver.resolveCanonicalUrl(shortUrl)

        assertEquals("https://soundcloud.com/forss/flickermood", resolved)
        assertEquals("https://soundcloud.com/forss/flickermood", resolver.getCachedUrl(shortUrl))
    }

    @Test
    fun testUnexpandedShortLinkOnHttp404DoesNotPoisonCache() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(content = "Not Found", status = HttpStatusCode.NotFound)
        }
        val client = HttpClient(mockEngine) {
            followRedirects = false
        }
        val resolver = ShortLinkResolver(client) { null }

        val shortUrl = "https://on.soundcloud.com/DeadLink"
        val result = resolver.resolveCanonicalUrl(shortUrl)

        assertEquals(shortUrl, result)
        assertNull(resolver.getCachedUrl(shortUrl), "Unresolved shortlink after HTTP 404 must not poison cache")
    }
}
