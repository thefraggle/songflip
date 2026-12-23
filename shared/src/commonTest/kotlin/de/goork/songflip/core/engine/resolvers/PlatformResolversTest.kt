package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlatformResolversTest {

    // ---------------------------------------------------------
    // SpotifyResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testSpotifyResolverDirectUrlsAndOEmbed() = runTest {
        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath.contains("oembed")) {
                if (request.url.parameters["url"]?.contains("track/valid123") == true) {
                    respond(
                        content = """{"title": "Bohemian Rhapsody - Queen", "type": "rich"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else {
                    respond("Not Found", status = HttpStatusCode.NotFound)
                }
            } else {
                respond("Error", status = HttpStatusCode.InternalServerError)
            }
        }
        val resolver = SpotifyResolver(client = HttpClient(mockEngine))
        assertEquals(MusicPlatform.SPOTIFY, resolver.platform)

        // Track and Album search URLs
        assertEquals("https://open.spotify.com/search/Queen%20Bohemian", resolver.resolveTrack("Queen Bohemian"))
        assertEquals("https://open.spotify.com/search/Queen%20A%20Night%20at%20the%20Opera", resolver.resolveAlbum("Queen A Night at the Opera"))

        // Metadata extraction
        val title = resolver.extractMetadata("https://open.spotify.com/track/valid123")
        assertEquals("Bohemian Rhapsody - Queen", title)

        // Metadata extraction failure
        val missing = resolver.extractMetadata("https://open.spotify.com/track/invalid")
        assertNull(missing)
    }

    @Test
    fun testSpotifyResolverEmbedScraper() = runTest {
        val embedHtml = """
            <!DOCTYPE html><html><head><title>Spotify</title></head><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
                "props": {
                    "pageProps": {
                        "state": {
                            "data": {
                                "entity": {
                                    "type": "track",
                                    "name": "Midnight City",
                                    "artists": [{"name": "M83"}],
                                    "visualIdentity": {
                                        "image": [{"url": "https://i.scdn.co/image/abc12345"}]
                                    }
                                }
                            }
                        }
                    }
                }
            }
            </script>
            </body></html>
        """.trimIndent()

        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath.contains("/embed/track/555xyz")) {
                respond(
                    content = embedHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
            } else {
                respond("Not Found", status = HttpStatusCode.NotFound)
            }
        }

        val resolver = SpotifyResolver(client = HttpClient(mockEngine))
        val scraped = resolver.extractEmbedMetadata("https://open.spotify.com/track/555xyz")
        assertNotNull(scraped)
        assertEquals("Midnight City", scraped.title)
        assertEquals("M83", scraped.artist)
        assertFalse(scraped.isAlbum)
        assertEquals("https://i.scdn.co/image/abc12345", scraped.thumbnailUrl)

        val metadata = resolver.extractMetadata("https://open.spotify.com/track/555xyz")
        assertEquals("M83 Midnight City", metadata)
    }

    // ---------------------------------------------------------
    // AppleMusicResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testAppleMusicResolverSearchAndLookup() = runTest {
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            if (path.contains("/search")) {
                val term = request.url.parameters["term"] ?: ""
                val entity = request.url.parameters["entity"] ?: ""
                if (entity == "musicArtist") {
                    respond(
                        content = """
                        {
                            "resultCount": 1,
                            "results": [
                                {
                                    "artistName": "Korsakow",
                                    "primaryGenreName": "Punk Rock",
                                    "artistLinkUrl": "https://music.apple.com/de/artist/korsakow/123456"
                                }
                            ]
                        }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else if (entity == "album") {
                    if (term.contains("Deluxe", ignoreCase = true)) {
                        respond(
                            content = """{"resultCount": 0, "results": []}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """
                            {
                                "resultCount": 1,
                                "results": [
                                    { "artistName": "Queen", "collectionName": "A Night at the Opera", "collectionViewUrl": "https://music.apple.com/de/album/night-at-the-opera/1440650428" }
                                ]
                            }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                } else {
                    respond(
                        content = """
                        {
                            "resultCount": 1,
                            "results": [
                                { "trackViewUrl": "https://music.apple.com/de/album/bohemian-rhapsody/1440650428?i=1440650711" }
                            ]
                        }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
            } else if (path.contains("/lookup")) {
                respond(
                    content = """
                    {
                        "resultCount": 1,
                        "results": [
                            { "trackName": "Bohemian Rhapsody", "artistName": "Queen" }
                        ]
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("{}", status = HttpStatusCode.OK)
            }
        }

        val resolver = AppleMusicResolver(client = HttpClient(mockEngine))
        assertEquals(MusicPlatform.APPLE_MUSIC, resolver.platform)

        val trackUrl = resolver.resolveTrack("Queen Bohemian Rhapsody")
        assertNotNull(trackUrl)
        assertTrue(trackUrl.contains("1440650711"))

        val albumUrl = resolver.resolveAlbum("Queen A Night at the Opera")
        assertNotNull(albumUrl)
        assertTrue(albumUrl.contains("1440650428"))

        val deluxeAlbumUrl = resolver.resolveAlbum("Queen A Night at the Opera (Deluxe)")
        assertNotNull(deluxeAlbumUrl)
        assertTrue(deluxeAlbumUrl.contains("1440650428"))
        assertEquals("Joji Piss In The Wind", ResolverUtils.stripEditionSuffix("Joji Piss In The Wind (Deluxe)"))

        val artistUrl = resolver.resolveArtist("Korsakow")
        assertEquals("https://music.apple.com/de/artist/korsakow/123456", artistUrl)

        val metadata = resolver.extractMetadata("https://music.apple.com/de/album/night/1440650428?i=1440650711")
        assertEquals("Queen Bohemian Rhapsody", metadata)
    }

    @Test
    fun testAppleMusicResolverExtractsUrlSlugWhenLookupReturnsEmpty() = runTest {
        val url = "https://music.apple.com/us/song/%D8%B1%D9%8A%D9%85%D9%8A%DA%A9%D8%B3-%D8%A8%DB%8C%DA%AF/6803526254"
        assertEquals("ريميکس بیگ", UrlUtils.extractAppleMusicSlug(url))

        val mockEngine = MockEngine {
            respond(
                content = """{"resultCount": 0, "results": []}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val resolver = AppleMusicResolver(client = HttpClient(mockEngine))
        assertEquals("ريميکس بیگ", resolver.extractMetadata(url))
    }

    @Test
    fun testAppleMusicResolverPrioritizesStudioTrackOverRemix() = runTest {
        val mockEngine = MockEngine { request ->
            val term = request.url.parameters["term"] ?: ""
            respond(
                content = """
                {
                    "resultCount": 2,
                    "results": [
                        {
                            "artistName": "The Weeknd",
                            "trackName": "Blinding Lights (Major Lazer Remix)",
                            "trackViewUrl": "https://music.apple.com/album/blinding-lights-remix/123?i=123"
                        },
                        {
                            "artistName": "The Weeknd",
                            "trackName": "Blinding Lights",
                            "trackViewUrl": "https://music.apple.com/album/blinding-lights/456?i=456"
                        }
                    ]
                }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val resolver = AppleMusicResolver(client = HttpClient(mockEngine))

        // When user searches original title, it must prefer original studio version over remix
        val originalResult = resolver.resolveTrack("The Weeknd Blinding Lights")
        assertEquals("https://music.apple.com/album/blinding-lights/456?i=456", originalResult)

        // When user explicitly searches for remix, remix is allowed and preferred
        val remixResult = resolver.resolveTrack("The Weeknd Blinding Lights Remix")
        assertEquals("https://music.apple.com/album/blinding-lights-remix/123?i=123", remixResult)
    }

    // ---------------------------------------------------------
    // DeezerResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testDeezerResolverSearchAndArtistMatching() = runTest {
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            if (path.contains("/search/album")) {
                respond(
                    content = """
                    {
                        "data": [
                            { "link": "https://www.deezer.com/album/999111" }
                        ]
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (path.contains("/search/artist")) {
                respond(
                    content = """
                    {
                        "data": [
                            { "name": "Korsakow", "nb_fan": 120, "link": "https://www.deezer.com/artist/199943" },
                            { "name": "Nikolai Rimsky-Korsakov", "nb_fan": 50000, "link": "https://www.deezer.com/artist/9999" }
                        ]
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """
                    {
                        "data": [
                            { "link": "https://www.deezer.com/track/9997018" }
                        ]
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val resolver = DeezerResolver(client = HttpClient(mockEngine))
        assertEquals(MusicPlatform.DEEZER, resolver.platform)

        val track = resolver.resolveTrack("Queen Bohemian Rhapsody")
        assertEquals("https://www.deezer.com/track/9997018", track)

        val album = resolver.resolveAlbum("Queen A Night at the Opera")
        assertEquals("https://www.deezer.com/album/999111", album)

        val artist = resolver.resolveArtist("Korsakow")
        assertEquals("https://www.deezer.com/artist/199943", artist)
    }

    @Test
    fun testDeezerResolverMultiStageRetry() = runTest {
        val mockEngine = MockEngine { request ->
            val query = request.url.parameters["q"] ?: ""
            if (query.contains("(Original Mix)")) {
                respond(
                    content = """{"data": []}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (query == "Artist Track") {
                respond(
                    content = """
                    {
                        "data": [
                            { "link": "https://www.deezer.com/track/555123", "title": "Track", "artist": { "name": "Artist" } }
                        ]
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"data": []}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }
        val resolver = DeezerResolver(client = HttpClient(mockEngine))
        val result = resolver.resolveTrack("Artist Track (Original Mix)")
        assertEquals("https://www.deezer.com/track/555123", result)
    }

    // ---------------------------------------------------------
    // TidalResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testTidalResolverSearchAndArtist() = runTest {
        val mockEngine = MockEngine { request ->
            val query = request.url.parameters["query"] ?: ""
            if (query.contains("ArtistQuery")) {
                respond(
                    content = """
                    {
                        "artists": {
                            "items": [
                                { "id": "3529079", "name": "ArtistQuery", "popularity": 50 }
                            ]
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (query.contains("AlbumQuery")) {
                respond(
                    content = """
                    {
                        "albums": {
                            "items": [
                                { "id": "12345678" }
                            ]
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """
                    {
                        "tracks": {
                            "items": [
                                { "id": "87654321" }
                            ]
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val resolver = TidalResolver(client = HttpClient(mockEngine))
        assertEquals(MusicPlatform.TIDAL, resolver.platform)

        val track = resolver.resolveTrack("TrackQuery")
        assertEquals("https://tidal.com/browse/track/87654321", track)

        val album = resolver.resolveAlbum("AlbumQuery")
        assertEquals("https://tidal.com/browse/album/12345678", album)

        val artist = resolver.resolveArtist("ArtistQuery")
        assertEquals("https://tidal.com/artist/3529079", artist)
    }

    @Test
    fun testTidalResolverCustomCountryCode() = runTest {
        var requestedCountry: String? = null
        val mockEngine = MockEngine { request ->
            requestedCountry = request.url.parameters["countryCode"]
            respond(
                content = """{"tracks": {"items": [{"id": "111"}]}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }

        val resolverUs = TidalResolver(client = HttpClient(mockEngine), countryCodeProvider = { "US" })
        resolverUs.resolveTrack("Test Track")
        assertEquals("US", requestedCountry)

        val resolverInvalid = TidalResolver(client = HttpClient(mockEngine), countryCodeProvider = { "INVALID" })
        resolverInvalid.resolveTrack("Test Track")
        assertEquals("DE", requestedCountry)
    }

    @Test
    fun testTidalResolverMultiStageRetry() = runTest {
        val mockEngine = MockEngine { request ->
            val query = request.url.parameters["query"] ?: ""
            if (query.contains("(Club Edit)")) {
                respond(
                    content = """{"tracks": {"items": []}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (query == "Producer Song") {
                respond(
                    content = """
                    {
                        "tracks": {
                            "items": [
                                { "id": "998877", "title": "Song", "artist": { "name": "Producer" } }
                            ]
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """{"tracks": {"items": []}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }
        val resolver = TidalResolver(client = HttpClient(mockEngine))
        val result = resolver.resolveTrack("Producer Song (Club Edit)")
        assertEquals("https://tidal.com/browse/track/998877", result)
    }

    // ---------------------------------------------------------
    // YouTubeMusicResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testYouTubeMusicResolverInnertubeAndScraping() = runTest {
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            if (path.contains("youtubei/v1/search")) {
                respond(
                    content = """{"videoId":"dQw4w9WgXcQ","playlistId":"OLAK5uy_customPlaylist123"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else if (path.contains("results")) {
                val minifiedHtml = """{"contents":{"channelRenderer":{"channelId":"UC27AmlvyR6SrC3mHyV5lu-A","title":{"simpleText":"KORSAKOW - Topic"}}}}"""
                respond(minifiedHtml, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "text/html"))
            } else {
                respond("{}", status = HttpStatusCode.OK)
            }
        }

        val resolver = YouTubeMusicResolver(client = HttpClient(mockEngine))
        assertEquals(MusicPlatform.YOUTUBE_MUSIC, resolver.platform)

        val track = resolver.resolveTrack("Rick Astley")
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", track)

        val album = resolver.resolveAlbum("Rick Astley Album")
        assertEquals("https://music.youtube.com/playlist?list=OLAK5uy_customPlaylist123", album)

        val artist = resolver.resolveArtist("KORSAKOW")
        assertEquals("https://music.youtube.com/channel/UC27AmlvyR6SrC3mHyV5lu-A", artist)
    }

    @Test
    fun testYouTubeMusicResolverVideoDetailsScraper() = runTest {
        val playerJson = """
            {
                "videoDetails": {
                    "videoId": "dQw4w9WgXcQ",
                    "title": "Never Gonna Give You Up [Official Music Video]",
                    "author": "Rick Astley",
                    "lengthSeconds": "213"
                }
            }
        """.trimIndent()

        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath.contains("youtubei/v1/player")) {
                respond(
                    content = playerJson,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("{}", status = HttpStatusCode.NotFound)
            }
        }

        val resolver = YouTubeMusicResolver(client = HttpClient(mockEngine))
        val details = resolver.extractVideoDetails("https://music.youtube.com/watch?v=dQw4w9WgXcQ")
        assertNotNull(details)
        assertEquals("dQw4w9WgXcQ", details.videoId)
        assertEquals("Never Gonna Give You Up", details.title) // Verified cleaned video title
        assertEquals("Rick Astley", details.author)
        assertEquals(213L, details.lengthSeconds)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", details.thumbnailUrl)

        // Video ID extraction tests
        assertEquals("dQw4w9WgXcQ", resolver.extractVideoId("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", resolver.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", resolver.extractVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&feature=share"))
        assertEquals("dQw4w9WgXcQ", resolver.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertNull(resolver.extractVideoId("https://youtube.com/invalid/link"))
    }

    // ---------------------------------------------------------
    // SongLinkApiResolver Tests
    // ---------------------------------------------------------
    @Test
    fun testSongLinkApiResolverSuccessAndErrorCases() = runTest {
        val mockEngine = MockEngine { request ->
            val urlParam = request.url.parameters["url"] ?: ""
            if (urlParam.contains("404")) {
                respond("Not Found", status = HttpStatusCode.NotFound)
            } else if (urlParam.contains("noTarget")) {
                respond(
                    content = """
                    {
                        "linksByPlatform": {
                            "deezer": { "url": "https://deezer.com/track/123", "entityUniqueId": "DEEZER::123" }
                        },
                        "entitiesByUniqueId": {
                            "DEEZER::123": { "title": "Song", "artistName": "Artist" }
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond(
                    content = """
                    {
                        "linksByPlatform": {
                            "spotify": {
                                "url": "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
                                "entityUniqueId": "SPOTIFY::4u7EnebtmKWzUH433cf5Qv"
                            }
                        },
                        "entitiesByUniqueId": {
                            "SPOTIFY::4u7EnebtmKWzUH433cf5Qv": {
                                "title": "Bohemian Rhapsody",
                                "artistName": "Queen",
                                "isAlbum": false
                            }
                        }
                    }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        }

        val resolver = SongLinkApiResolver(client = HttpClient(mockEngine))

        // Success Case
        val success = resolver.resolve(
            canonicalUrl = "https://music.youtube.com/watch?v=123",
            targetPlatformKey = "spotify"
        )
        assertTrue(success is ResolutionResult.Success)
        val data = success as ResolutionResult.Success
        assertEquals("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv", data.targetUrl)
        assertEquals("Bohemian Rhapsody", data.title)
        assertEquals("Queen", data.artist)
        assertEquals("spotify:track:4u7EnebtmKWzUH433cf5Qv", data.nativeAppUri)

        // Missing Target in Response
        val missingTarget = resolver.resolve(
            canonicalUrl = "https://music.youtube.com/watch?v=noTarget",
            targetPlatformKey = "spotify"
        )
        assertTrue(missingTarget is ResolutionResult.Error)
        assertTrue((missingTarget as ResolutionResult.Error).message.contains("not found"))

        // HTTP 404 Error
        val httpError = resolver.resolve(
            canonicalUrl = "https://music.youtube.com/watch?v=404",
            targetPlatformKey = "spotify"
        )
        assertTrue(httpError is ResolutionResult.Error)
        assertTrue((httpError as ResolutionResult.Error).message.contains("404"))
    }

    @Test
    fun testResolversRejectUnrelatedFallbackMatchesIssue87() = runTest {
        // Apple Music Mock returning completely unrelated album (e.g. John Williams instead of April Art)
        val appleMock = MockEngine {
            respond(
                content = """
                {
                    "resultCount": 1,
                    "results": [
                        {
                            "artistName": "John Williams & London Symphony Orchestra",
                            "collectionName": "The Great Movie Soundtracks",
                            "collectionViewUrl": "https://music.apple.com/de/album/great-movie/999"
                        }
                    ]
                }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val appleResolver = AppleMusicResolver(client = HttpClient(appleMock))
        val appleResult = appleResolver.resolveAlbum("April Art RED")
        assertNull(appleResult, "AppleMusicResolver must reject completely unrelated album match")

        // Deezer Mock returning completely unrelated album
        val deezerMock = MockEngine {
            respond(
                content = """
                {
                    "data": [
                        {
                            "name": "The Great Movie Soundtracks",
                            "title": "The Great Movie Soundtracks",
                            "artist": { "name": "John Williams" },
                            "link": "https://www.deezer.com/album/999"
                        }
                    ]
                }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val deezerResolver = DeezerResolver(client = HttpClient(deezerMock))
        val deezerResult = deezerResolver.resolveAlbum("April Art RED")
        assertNull(deezerResult, "DeezerResolver must reject completely unrelated album match")

        // Tidal Mock returning completely unrelated track
        val tidalMock = MockEngine {
            respond(
                content = """
                {
                    "tracks": {
                        "items": [
                            {
                                "id": "999",
                                "title": "Star Wars Theme",
                                "artist": { "name": "John Williams" }
                            }
                        ]
                    }
                }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val tidalResolver = TidalResolver(client = HttpClient(tidalMock))
        val tidalResult = tidalResolver.resolveTrack("April Art RED")
        assertNull(tidalResult, "TidalResolver must reject completely unrelated track match")

        // Qobuz Mock returning unrelated first item and matching second item + slug metadata lookup
        val qobuzMock = MockEngine { request ->
            val path = request.url.encodedPath
            if (path.contains("/catalog/search")) {
                val type = request.url.parameters["type"]
                if (type == "artists") {
                    respond(
                        content = """{"artists":{"items":[{"id":111,"name":"Unrelated Artist"},{"id":222,"name":"Korsakow"}]}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else {
                    val query = request.url.parameters["query"] ?: ""
                    if (query.contains("Romare") || query.contains("Blues")) {
                        respond(
                            content = """{"tracks":{"items":[{"id":96104243,"title":"The Blues","version":"It Began in Africa","performer":{"name":"Romare"}}]}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond(
                            content = """{"tracks":{"items":[{"id":999,"title":"Star Wars Theme","performer":{"name":"John Williams"}}]}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    }
                }
            } else if (path.contains("/track/get")) {
                val trackId = request.url.parameters["track_id"]
                respond(
                    content = """{"id":$trackId,"title":"Bohemian Rhapsody","performer":{"name":"Queen"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("{}", status = HttpStatusCode.OK)
            }
        }
        val qobuzResolver = QobuzResolver(client = HttpClient(qobuzMock))
        assertNull(qobuzResolver.resolveTrack("April Art RED"), "QobuzResolver must reject unrelated track match")
        assertEquals("https://open.qobuz.com/track/96104243", qobuzResolver.resolveTrack("Romare - The Blues (It Began In Africa)"))
        assertEquals("https://open.qobuz.com/artist/222", qobuzResolver.resolveArtist("Korsakow"))
        assertEquals("Queen Bohemian Rhapsody", qobuzResolver.extractMetadata("https://www.qobuz.com/de-de/track/bohemian-rhapsody/123456"))
        assertEquals("Queen Bohemian Rhapsody", qobuzResolver.extractMetadata("https://play.qobuz.com/album/aidvdgb4vd4u9?track=123456"))
    }

    @Test
    fun testSoundCloudResolverRejectsArtistOnlyMatchAndAcceptsExactTrack() = runTest {
        val mockEngine = MockEngine { request ->
            val q = request.url.parameters["q"] ?: ""
            val html = if (!q.contains("-")) {
                """
                <html><body><noscript>
                <ul>
                  <li><a href="/seifsharaf/26-farin-urlaub-niemals">26 Farin Urlaub - Niemals</a></li>
                </ul>
                </noscript></body></html>
                """.trimIndent()
            } else {
                """
                <html><body><noscript>
                <ul>
                  <li><a href="/seifsharaf/26-farin-urlaub-niemals">26 Farin Urlaub - Niemals</a></li>
                  <li><a href="/farin-urlaub/999">Farin Urlaub - 999</a></li>
                </ul>
                </noscript></body></html>
                """.trimIndent()
            }
            respond(
                content = html,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/html")
            )
        }

        val resolver = SoundCloudResolver(client = HttpClient(mockEngine))
        assertNull(
            resolver.resolveTrack("Farin Urlaub 999"),
            "SoundCloudResolver must reject artist-only match when title token '999' is missing"
        )
        assertEquals(
            "https://soundcloud.com/farin-urlaub/999",
            resolver.resolveTrack("Farin Urlaub - 999")
        )
    }

    @Test
    fun testResolverUtilsMatchingAndNormalization() {
        // #194: Reject wrong track from same artist
        assertFalse(ResolverUtils.isMatch("Queen Bohemian Rhapsody", "Queen", "Radio Ga Ga"))
        assertTrue(ResolverUtils.isMatch("Queen Bohemian Rhapsody", "Queen", "Bohemian Rhapsody"))

        // #195: Diacritics and Unicode normalization
        assertTrue(ResolverUtils.isMatch("Beyonce Halo", "Beyoncé", "Halo"))
        assertTrue(ResolverUtils.isMatch("Mötley Crüe Home Sweet Home", "Motley Crue", "Home Sweet Home"))
        assertTrue(ResolverUtils.isMatch("Sigur Ros Hoppipolla", "Sigur Rós", "Hoppípolla"))

        // Stylized artist names
        assertTrue(ResolverUtils.isMatch("Pink So What", "P!nk", "So What"))
        assertTrue(ResolverUtils.isMatch("Kesha Tik Tok", "Ke\$ha", "Tik Tok"))
    }

    @Test
    fun testDeezerResolverFallsBackToWebSearchAppStateWhenPublicApiReturns403() = runTest {
        val searchHtml = """
            <html><body>
            <script>window.__DZR_APP_STATE__ = {
              "TRACK": {"data": [{"SNG_ID": "3135553", "SNG_TITLE": "One More Time", "VERSION": "", "ART_NAME": "Daft Punk", "ALB_TITLE": "Discovery"}]},
              "ALBUM": {"data": [{"ALB_ID": "302127", "ALB_TITLE": "Discovery", "ART_NAME": "Daft Punk"}]},
              "ARTIST": {"data": [{"ART_ID": "27", "ART_NAME": "Daft Punk", "NB_FAN": 900000}]}
            };</script>
            </body></html>
        """.trimIndent()

        val mockEngine = MockEngine { request ->
            val host = request.url.host
            when {
                host == "api.deezer.com" -> respond(
                    content = """{"error":{"type":"Forbidden","message":"Public API disabled"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                host == "www.deezer.com" && request.url.encodedPath.startsWith("/search/") -> respond(
                    content = searchHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond(content = "", status = HttpStatusCode.NotFound)
            }
        }

        val resolver = DeezerResolver(client = HttpClient(mockEngine))
        assertEquals("https://www.deezer.com/track/3135553", resolver.resolveTrack("Daft Punk One More Time"))
        assertEquals("https://www.deezer.com/album/302127", resolver.resolveAlbum("Daft Punk Discovery"))
        assertEquals("https://www.deezer.com/artist/27", resolver.resolveArtist("Daft Punk"))
    }

    @Test
    fun testScoreAudiophileCandidateKeepsRemixPenaltyOnFlipTitlesAndExactDisambiguationMatch() {
        val originalScore = ResolverUtils.scoreAudiophileCandidate(
            query = "Artist Flip Song",
            candidateTitle = "Flip Song",
            candidateArtist = "Artist",
            isHiRes = false
        )
        val remixScore = ResolverUtils.scoreAudiophileCandidate(
            query = "Artist Flip Song",
            candidateTitle = "Flip Song (Sped Up Remix)",
            candidateArtist = "Artist",
            isHiRes = false
        )
        assertTrue(originalScore > remixScore + 50, "Expected remix/sped up penalty even when query contains 'Flip'")

        assertFalse(
            de.goork.songflip.core.engine.DisambiguationEngine.isCandidateCurrentMatch(
                candidateUrl = "https://www.deezer.com/track/123",
                currentMatchedUrl = "https://www.deezer.com/track/1234"
            )
        )
        assertTrue(
            de.goork.songflip.core.engine.DisambiguationEngine.isCandidateCurrentMatch(
                candidateUrl = "https://www.deezer.com/track/1234/",
                currentMatchedUrl = "https://www.deezer.com/track/1234"
            )
        )
    }
}
