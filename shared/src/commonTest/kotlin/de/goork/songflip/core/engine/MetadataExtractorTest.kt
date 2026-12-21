package de.goork.songflip.core.engine

import de.goork.songflip.core.engine.resilience.PlatformCircuitBreaker
import de.goork.songflip.core.engine.resolvers.AppleMusicResolver
import de.goork.songflip.core.engine.resolvers.DeezerResolver
import de.goork.songflip.core.engine.resolvers.QobuzResolver
import de.goork.songflip.core.engine.resolvers.SpotifyResolver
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
import kotlin.test.assertNull

class MetadataExtractorTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun createExtractor(mockEngine: MockEngine): MetadataExtractor {
        val client = HttpClient(mockEngine)
        val breaker = PlatformCircuitBreaker()
        return MetadataExtractor(
            client = client,
            json = json,
            appleMusicResolver = AppleMusicResolver(client, json),
            deezerResolver = DeezerResolver(client, json, circuitBreaker = breaker),
            youTubeMusicResolver = YouTubeMusicResolver(client),
            spotifyResolver = SpotifyResolver(client, json),
            qobuzResolver = QobuzResolver(client, json, circuitBreaker = breaker),
            circuitBreaker = breaker
        )
    }

    @Test
    fun `extractTrackInfo extracts Tidal track from SSR og title instead of 403 oEmbed`() = runTest {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.contains("oembed.tidal.com") -> respond(
                    content = """{"message":"Missing Authentication Token"}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.contains("tidal.com/browse/track/251380837") -> respond(
                    content = """<html><head><title>I&#39;M THAT GIRL by Beyoncé on TIDAL</title><meta property="og:title" content="Beyoncé - I&#39;M THAT GIRL"></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("tidal.com/browse/track/77610756") -> respond(
                    content = """<html><head><title>Not Found - TIDAL</title><meta property="og:title" content="Not Found - TIDAL"></head></html>""",
                    status = HttpStatusCode.NotFound,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }
        val extractor = createExtractor(engine)

        assertEquals("Beyoncé - I'M THAT GIRL", extractor.extractTrackInfo("https://tidal.com/browse/track/251380837"))
        assertNull(extractor.extractTrackInfo("https://tidal.com/browse/track/77610756"))
    }

    @Test
    fun `extractArtistInfo extracts Tidal artist from SSR og title and extractTrackInfo skips artists`() = runTest {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            if (url.contains("tidal.com/browse/artist/3566416")) {
                respond(
                    content = """<html><head><title>Dj Assault on TIDAL</title><meta property="og:title" content="Dj Assault"></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
            } else {
                respond("", status = HttpStatusCode.NotFound)
            }
        }
        val extractor = createExtractor(engine)

        assertNull(extractor.extractTrackInfo("https://tidal.com/browse/artist/3566416"))
        assertEquals("Dj Assault", extractor.extractArtistInfo("https://tidal.com/browse/artist/3566416"))
    }

    @Test
    fun `extractTrackInfo and extractArtistInfo handle Bandcamp OG metadata and non-Latin slug fallback`() = runTest {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url == "https://naru09.bandcamp.com/album/--2" -> respond(
                    content = """<html><head><title>月がひとつ落ちる | Naru</title><meta property="og:title" content="月がひとつ落ちる, by Naru"></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url == "https://naru09.bandcamp.com" -> respond(
                    content = """<html><head><title>Music | Naru</title><meta property="og:title" content="Naru"></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("lunarclock.bandcamp.com") -> respond(
                    content = "Forbidden",
                    status = HttpStatusCode.Forbidden
                )
                url.contains("nonlatin.bandcamp.com/album/--2") -> respond(
                    content = "Forbidden",
                    status = HttpStatusCode.Forbidden
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }
        val extractor = createExtractor(engine)

        assertEquals("Naru - 月がひとつ落ちる", extractor.extractTrackInfo("https://naru09.bandcamp.com/album/--2"))
        assertEquals("lunarclock midnight sun", extractor.extractTrackInfo("https://lunarclock.bandcamp.com/track/midnight-sun"))
        assertNull(extractor.extractTrackInfo("https://nonlatin.bandcamp.com/album/--2"))
        assertNull(extractor.extractTrackInfo("https://naru09.bandcamp.com"))
        assertEquals("Naru", extractor.extractArtistInfo("https://naru09.bandcamp.com"))
    }

    @Test
    fun `extractTrackInfo extractArtistInfo and extractPlaylistInfo fall back to www deezer com __DZR_APP_STATE__ when api deezer com returns 403`() = runTest {
        val trackHtml = """
            <html><body>
            <script>window.__DZR_APP_STATE__ = {"DATA":{"SNG_ID":"3135556","SNG_TITLE":"Harder, Better, Faster, Stronger","ART_NAME":"Daft Punk","ISRC":"GBDUW0000059"}};</script>
            </body></html>
        """.trimIndent()
        val artistHtml = """
            <html><body>
            <script>window.__DZR_APP_STATE__ = {"DATA":{"ART_ID":"27","ART_NAME":"Daft Punk"}};</script>
            </body></html>
        """.trimIndent()
        val playlistHtml = """
            <html><body>
            <script>window.__DZR_APP_STATE__ = {"DATA":{"PLAYLIST_ID":"3155776842","TITLE":"Daft Punk Essentials","NB_SONG":25}};</script>
            </body></html>
        """.trimIndent()

        val engine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.startsWith("https://api.deezer.com/") -> respond(
                    content = """{"error":{"type":"Forbidden"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.contains("www.deezer.com/track/3135556") -> respond(
                    content = trackHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("www.deezer.com/artist/27") -> respond(
                    content = artistHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("www.deezer.com/playlist/3155776842") -> respond(
                    content = playlistHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond(content = "", status = HttpStatusCode.NotFound)
            }
        }
        val extractor = createExtractor(engine)

        assertEquals(
            "Daft Punk - Harder, Better, Faster, Stronger",
            extractor.extractTrackInfo("https://www.deezer.com/track/3135556")
        )
        assertEquals(
            "Daft Punk",
            extractor.extractArtistInfo("https://www.deezer.com/artist/27")
        )
        assertEquals(
            "Daft Punk Essentials",
            extractor.extractPlaylistInfo("https://www.deezer.com/playlist/3155776842")
        )
    }
}
