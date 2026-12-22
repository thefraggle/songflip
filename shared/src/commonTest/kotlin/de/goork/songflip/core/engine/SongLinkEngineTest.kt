package de.goork.songflip.core.engine

import de.goork.songflip.core.cache.LinkCache
import de.goork.songflip.core.model.ResolutionResult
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
import kotlin.test.assertTrue

class SongLinkEngineTest {

    @Test
    fun testInvalidUrlReturnsError() = runTest {
        val engine = SongLinkEngine(
            client = HttpClient(MockEngine { respond("") }),
            cache = LinkCache()
        )
        val result = engine.resolveTargetUrl("Kein Link hier", "youtubeMusic")
        assertTrue(result is ResolutionResult.Error)
        assertEquals("No valid URL found in input", (result as ResolutionResult.Error).message)
    }

    @Test
    fun testPlaylistUrlReturnsPlaylistResult() = runTest {
        val engine = SongLinkEngine(
            client = HttpClient(MockEngine { respond("") }),
            cache = LinkCache()
        )
        val result = engine.resolveTargetUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", "youtubeMusic")
        assertTrue(result is ResolutionResult.Playlist)
        val playlist = result as ResolutionResult.Playlist
        assertEquals("spotify", playlist.platform)
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", playlist.originalUrl)
    }

    @Test
    fun testCacheHitReturnsImmediatelyWithoutNetwork() = runTest {
        val cache = LinkCache()
        val engine = SongLinkEngine(
            client = HttpClient(MockEngine { error("Network should not be called on cache hit") }),
            cache = cache
        )

        // Pre-populate cache
        cache.put(
            canonicalUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            targetPlatformKey = "youtubeMusic",
            result = ResolutionResult.Success(
                targetUrl = "https://music.youtube.com/watch?v=fJ9rUzIMcZQ",
                platform = "youtubeMusic",
                title = "Bohemian Rhapsody",
                artist = "Queen"
            ),
            currentTimeMs = getCurrentTimeMillis()
        )

        val result = engine.resolveTargetUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv", "youtubeMusic")
        assertTrue(result is ResolutionResult.Success)
        val success = result as ResolutionResult.Success
        assertEquals("https://music.youtube.com/watch?v=fJ9rUzIMcZQ", success.targetUrl)
        assertEquals("Bohemian Rhapsody", success.title)
    }

    @Test
    fun testSearchUrlResolution() = runTest {
        val engine = SongLinkEngine(
            client = HttpClient(MockEngine { respond("") }),
            cache = LinkCache()
        )

        val result = engine.resolveTargetUrl("https://open.spotify.com/search/Queen%20Bohemian", "youtubeMusic")
        assertTrue(result is ResolutionResult.Success)
        val success = result as ResolutionResult.Success
        assertEquals("Queen Bohemian", success.title)
        assertTrue(success.targetUrl.contains("music.youtube.com/search?q="))
    }

    @Test
    fun testCustomApiSuccess() = runTest {
        val mockEngine = MockEngine { request ->
            respond(
                content = """{"url": "https://music.youtube.com/watch?v=custom123"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())

        val result = engine.resolveTargetUrl(
            inputUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            targetPlatformKey = "youtubeMusic",
            customApiUrl = "https://api.example.com/resolve",
            customApiToken = "secret"
        )
        assertTrue(result is ResolutionResult.Success)
        val success = result as ResolutionResult.Success
        assertEquals("https://music.youtube.com/watch?v=custom123", success.targetUrl)
        assertEquals("custom_api", success.platform)
    }

    @Test
    fun testL2ServerCacheResolution() = runTest {
        EngineConfig.configureBackend("https://mock.songflip.link", "")
        try {
            val mockEngine = MockEngine { request ->
                if (request.url.encodedPath.contains("/resolve")) {
                    val auth = request.headers["Authorization"]
                    if (auth == "Bearer valid-token") {
                        respond(
                            content = """
                            {
                                "status": "success",
                                "item": {
                                    "title": "Server Song",
                                    "artist": "Server Artist",
                                    "isAlbum": false,
                                    "links": {
                                        "youtubeMusic": "https://music.youtube.com/watch?v=server123"
                                    }
                                }
                            }
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json")
                        )
                    } else {
                        respond("", status = HttpStatusCode.Unauthorized)
                    }
                } else {
                    respond("", status = HttpStatusCode.NotFound)
                }
            }

            val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
            val result = engine.resolveTargetUrl(
                inputUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
                targetPlatformKey = "youtubeMusic",
                isPro = true,
                authToken = "valid-token"
            )

            assertTrue(result is ResolutionResult.Success)
            val success = result as ResolutionResult.Success
            assertEquals("https://music.youtube.com/watch?v=server123", success.targetUrl)
            assertEquals("Server Song", success.title)
            assertEquals("Server Artist", success.artist)
        } finally {
            EngineConfig.configureBackend("", "")
        }
    }

    @Test
    fun testPrefetchPopulatesCacheSilently() = runTest {
        val mockEngine = MockEngine { _ ->
            val html = """
            <!DOCTYPE html>
            <html>
            <body>
              <script id="__NEXT_DATA__" type="application/json">
              {
                "props": {
                  "pageProps": {
                    "pageData": {
                      "pageId": "s/4u7EnebtmKWzUH433cf5Qv",
                      "entityUniqueId": "SPOTIFY_SONG::4u7EnebtmKWzUH433cf5Qv",
                      "entityData": { "title": "Prefetch Song", "artistName": "Artist", "type": "song" },
                      "sections": [
                        {
                          "links": [
                            { "platform": "youtubeMusic", "url": "https://music.youtube.com/watch?v=prefetch123" }
                          ]
                        }
                      ]
                    }
                  }
                }
              }
              </script>
            </body>
            </html>
            """.trimIndent()
            respond(
                content = html,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/html")
            )
        }
        val cache = LinkCache()
        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = cache)

        val inputUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"
        engine.prefetch(inputUrl = inputUrl, targetPlatformKey = "youtubeMusic")

        // Cache should be populated now
        val cached = cache.get(inputUrl, "youtubeMusic", getCurrentTimeMillis())
        assertNotNull(cached)
        assertEquals("https://music.youtube.com/watch?v=prefetch123", cached.targetUrl)
    }

    @Test
    fun testForeignUnsupportedDomainFastFailsWithoutNetworkCall() = runTest {
        val engine = SongLinkEngine(
            client = HttpClient(MockEngine { error("Upstream network must not be called for foreign domains (#132)") }),
            cache = LinkCache()
        )

        val tiktokResult = engine.resolveTargetUrl("https://vm.tiktok.com/ZGe12345/", "spotify")
        assertTrue(tiktokResult is ResolutionResult.UnsupportedEntity)
        val unsupported = tiktokResult as ResolutionResult.UnsupportedEntity
        assertEquals("unsupported_domain", unsupported.entityType)
        assertEquals("https://vm.tiktok.com/ZGe12345/", unsupported.originalUrl)

        val instaResult = engine.resolveTargetUrl("https://www.instagram.com/reel/C123456/?igsh=abc", "appleMusic")
        assertTrue(instaResult is ResolutionResult.UnsupportedEntity)
        assertEquals("unsupported_domain", (instaResult as ResolutionResult.UnsupportedEntity).entityType)
    }

    @Test
    fun testAudiophileCandidateScoringPrioritizesHiResMasterOverRadioEditAndCovers() {
        val query = "Daft Punk Get Lucky"

        val studioHiResScore = de.goork.songflip.core.engine.resolvers.ResolverUtils.scoreAudiophileCandidate(
            query = query,
            candidateArtist = "Daft Punk",
            candidateTitle = "Get Lucky",
            candidateVersion = null,
            albumTitle = "Random Access Memories",
            albumArtist = "Daft Punk",
            isHiRes = true,
            isLossless = true,
            isSpatialOrAtmos = true,
            bitDepth = 24,
            samplingRate = 88.2,
            albumTrackCount = 13
        )

        val radioEditScore = de.goork.songflip.core.engine.resolvers.ResolverUtils.scoreAudiophileCandidate(
            query = query,
            candidateArtist = "Daft Punk",
            candidateTitle = "Get Lucky",
            candidateVersion = "Radio Edit",
            albumTitle = "Get Lucky (Radio Edit)",
            albumArtist = "Daft Punk",
            isHiRes = false,
            isLossless = true,
            bitDepth = 16,
            samplingRate = 44.1,
            albumTrackCount = 1
        )

        val compilationScore = de.goork.songflip.core.engine.resolvers.ResolverUtils.scoreAudiophileCandidate(
            query = query,
            candidateArtist = "Daft Punk",
            candidateTitle = "Get Lucky",
            candidateVersion = null,
            albumTitle = "Summer Hits Top 100",
            albumArtist = "Various Artists",
            isHiRes = false,
            isLossless = true
        )

        val coverBandScore = de.goork.songflip.core.engine.resolvers.ResolverUtils.scoreAudiophileCandidate(
            query = query,
            candidateArtist = "Chiptune Radio",
            candidateTitle = "Get Lucky (Originally performed by Daft Punk)",
            albumTitle = "2014 Smash Bits",
            isHiRes = false
        )

        assertTrue(studioHiResScore > radioEditScore, "Studio Hi-Res Master ($studioHiResScore) must score higher than Radio Edit ($radioEditScore)")
        assertTrue(radioEditScore > compilationScore, "Artist single ($radioEditScore) must score higher than Various Artists compilation ($compilationScore)")
        assertTrue(compilationScore > coverBandScore, "Real artist track ($compilationScore) must score higher than tribute/cover ($coverBandScore)")
    }

    @Test
    fun testAudiophileModeUpgradesToHiResMasterOnTidal() = runTest {
        val mockEngine = MockEngine { request ->
            val urlStr = request.url.toString()
            when {
                urlStr.contains("song.link") -> {
                    val html = """
                    <!DOCTYPE html>
                    <html><body>
                    <script id="__NEXT_DATA__" type="application/json">
                    {
                      "props": {
                        "pageProps": {
                          "pageData": {
                            "pageId": "s/getlucky",
                            "entityUniqueId": "SPOTIFY_SONG::getlucky",
                            "entityData": { "title": "Get Lucky (Radio Edit)", "artistName": "Daft Punk", "type": "song" },
                            "sections": [
                              {
                                "links": [
                                  { "platform": "tidal", "url": "https://tidal.com/browse/track/11111_radio_edit" }
                                ]
                              }
                            ]
                          }
                        }
                      }
                    }
                    </script>
                    </body></html>
                    """.trimIndent()
                    respond(html, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "text/html"))
                }
                urlStr.contains("tidal.com/v1/search") -> {
                    val tidalJson = """
                    {
                      "tracks": {
                        "items": [
                          {
                            "id": "11111_radio_edit",
                            "title": "Get Lucky",
                            "version": "Radio Edit",
                            "audioQuality": "LOSSLESS",
                            "audioModes": ["STEREO"],
                            "mediaMetadata": { "tags": ["LOSSLESS"] },
                            "album": { "title": "Get Lucky (Radio Edit)" },
                            "artist": { "name": "Daft Punk" },
                            "popularity": 85
                          },
                          {
                            "id": "99999_studio_hires",
                            "title": "Get Lucky",
                            "version": null,
                            "audioQuality": "HI_RES_LOSSLESS",
                            "audioModes": ["STEREO", "DOLBY_ATMOS"],
                            "mediaMetadata": { "tags": ["LOSSLESS", "HIRES_LOSSLESS", "DOLBY_ATMOS"] },
                            "album": { "title": "Random Access Memories" },
                            "artist": { "name": "Daft Punk" },
                            "popularity": 90
                          }
                        ]
                      }
                    }
                    """.trimIndent()
                    respond(tidalJson, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
                else -> respond("", status = HttpStatusCode.OK)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())

        // 1. Standard mode (audiophileMode = false): uses standard Odesli match (11111_radio_edit)
        val standardRes = engine.resolveTargetUrl(
            inputUrl = "https://open.spotify.com/track/2Foc5Q5nqNiosCNqttzHof",
            targetPlatformKey = "tidal",
            isPro = true,
            forceRefresh = true,
            audiophileMode = false
        )
        assertTrue(standardRes is ResolutionResult.Success)
        assertTrue((standardRes as ResolutionResult.Success).targetUrl.contains("11111_radio_edit"))

        // 2. Audiophile mode (isPro = true, audiophileMode = true): upgrades to Hi-Res / Atmos Studio Master (99999_studio_hires)
        val audiophileRes = engine.resolveTargetUrl(
            inputUrl = "https://open.spotify.com/track/2Foc5Q5nqNiosCNqttzHof",
            targetPlatformKey = "tidal",
            isPro = true,
            forceRefresh = true,
            audiophileMode = true
        )
        assertTrue(audiophileRes is ResolutionResult.Success)
        assertTrue((audiophileRes as ResolutionResult.Success).targetUrl.contains("99999_studio_hires"))
    }

    @Test
    fun testDeezerShortLinkMultiHopResolution() = runTest {
        val mockEngine = MockEngine { request ->
            when (request.url.toString()) {
                "https://link.deezer.com/s/319MrRotHC7J6de6Ziseq" -> {
                    respond(
                        content = "",
                        status = HttpStatusCode.MovedPermanently,
                        headers = headersOf(HttpHeaders.Location, "https://link.deezer.com/?awf=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0&dest=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0")
                    )
                }
                "https://link.deezer.com/?awf=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0&dest=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0" -> {
                    respond(
                        content = "",
                        status = HttpStatusCode.MovedPermanently,
                        headers = headersOf(HttpHeaders.Location, "https://www.deezer.com/track/590411542?host=0")
                    )
                }
                "https://www.deezer.com/track/590411542?host=0" -> {
                    respond(
                        content = "",
                        status = HttpStatusCode.OK
                    )
                }
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
        val resolved = engine.resolveCanonicalUrl("https://link.deezer.com/s/319MrRotHC7J6de6Ziseq")
        assertEquals("https://www.deezer.com/track/590411542", resolved)
    }

    @Test
    fun testExtractTrackInfoForMetadataScrapedPlatforms() = runTest {
        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.contains("anghami.com/song/123") -> respond(
                    content = """<html><head><meta property="og:title" content="Midnight City &amp; Friends on Anghami"/></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("idagio.com") -> respond(
                    content = """<html><head><meta property="og:title" content="Symphony No. 9 | IDAGIO"/></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("beatport.com") -> respond(
                    content = """<html><head><meta property="og:title" content="Strobe [Mau5trap] | Music &amp; Downloads on Beatport"/></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("audiomack.com/artist-one/song/cool-track") -> respond(
                    content = """<html><head><title>Cool Track by Artist One: Listen on Audiomack</title></head></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.contains("anghami.com/song/summer-breeze") -> respond(
                    content = "",
                    status = HttpStatusCode.InternalServerError
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
        assertEquals("Midnight City & Friends", engine.extractTrackInfo("https://play.anghami.com/song/123"))
        assertEquals("Symphony No. 9", engine.extractTrackInfo("https://app.idagio.com/recordings/123"))
        assertEquals("Strobe", engine.extractTrackInfo("https://www.beatport.com/track/strobe/12345"))
        assertEquals("Artist One - Cool Track", engine.extractTrackInfo("https://audiomack.com/artist-one/song/cool-track"))
        assertEquals("summer breeze", engine.extractTrackInfo("https://play.anghami.com/song/summer-breeze"))
    }

    @Test
    fun testSoundCloudToSpotifyUsesCrossPlatformBridgeWhenOdesliMissesSoundCloud() = runTest {
        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.startsWith("https://soundcloud.com/oembed") -> respond(
                    content = """{"title":"Cool Song","author_name":"Artist One"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.contains("song.link") && url.contains("soundcloud.com") -> respond(
                    content = "",
                    status = HttpStatusCode.NotFound
                )
                url.startsWith("https://itunes.apple.com/search") -> respond(
                    content = """
                        {
                          "resultCount": 1,
                          "results": [
                            {
                              "wrapperType": "track",
                              "kind": "song",
                              "artistName": "Artist One",
                              "trackName": "Cool Song",
                              "collectionName": "Cool Album",
                              "trackViewUrl": "https://music.apple.com/us/album/cool-song/111?i=222"
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url == "https://song.link/i/222" -> respond(
                    content = """
                        <!DOCTYPE html>
                        <html><body>
                        <script id="__NEXT_DATA__" type="application/json">
                        {
                          "props": {
                            "pageProps": {
                              "pageData": {
                                "pageId": "i/222",
                                "entityUniqueId": "ITUNES_SONG::222",
                                "entityData": { "title": "Cool Song", "artistName": "Artist One", "type": "song" },
                                "sections": [
                                  {
                                    "links": [
                                      { "platform": "spotify", "url": "https://open.spotify.com/track/777abc" },
                                      { "platform": "appleMusic", "url": "https://music.apple.com/us/album/cool-song/111?i=222" }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                        </script>
                        </body></html>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
        val result = engine.resolveTargetUrl("https://soundcloud.com/artist-one/cool-song", "spotify")

        assertTrue(result is ResolutionResult.Success)
        assertEquals("spotify", result.platform)
        assertEquals("https://open.spotify.com/track/777abc", result.targetUrl)
        assertEquals("spotify:track:777abc", result.nativeAppUri)
    }

    @Test
    fun testSoundCloudToSpotifyFallsBackToDeezerBridgeWhenAppleMusicMisses() = runTest {
        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.startsWith("https://soundcloud.com/oembed") -> respond(
                    content = """{"title":"Nenni","author_name":"BÖ"}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.contains("song.link") && url.contains("soundcloud.com") -> respond(
                    content = "",
                    status = HttpStatusCode.NotFound
                )
                url.startsWith("https://itunes.apple.com/search") -> respond(
                    content = """{"resultCount":0,"results":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.startsWith("https://api.deezer.com/search") -> respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 999111,
                              "title": "Nenni",
                              "link": "https://www.deezer.com/track/999111",
                              "artist": { "name": "BÖ" },
                              "album": { "title": "Nenni" }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url == "https://song.link/d/999111" -> respond(
                    content = """
                        <!DOCTYPE html>
                        <html><body>
                        <script id="__NEXT_DATA__" type="application/json">
                        {
                          "props": {
                            "pageProps": {
                              "pageData": {
                                "pageId": "d/999111",
                                "entityUniqueId": "DEEZER_SONG::999111",
                                "entityData": { "title": "Nenni", "artistName": "BÖ", "type": "song" },
                                "sections": [
                                  {
                                    "links": [
                                      { "platform": "spotify", "url": "https://open.spotify.com/track/888def" },
                                      { "platform": "deezer", "url": "https://www.deezer.com/track/999111" }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                        </script>
                        </body></html>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
        val result = engine.resolveTargetUrl("https://soundcloud.com/bo/nenni", "spotify")

        assertTrue(result is ResolutionResult.Success)
        assertEquals("spotify", result.platform)
        assertEquals("https://open.spotify.com/track/888def", result.targetUrl)
        assertEquals("spotify:track:888def", result.nativeAppUri)
    }

    @Test
    fun testTidalCrossPlatformBridgeResolvesDirectTrackWhenTidalV1Fails() = runTest {
        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.contains("tidal.com/v1/search") -> respond(
                    content = """{"status":401,"userMessage":"Invalid token"}""",
                    status = HttpStatusCode.Unauthorized
                )
                url.contains("song.link") && url.contains("shazam.com") -> respond(
                    content = """
                        <!DOCTYPE html>
                        <html><body>
                        <script id="__NEXT_DATA__" type="application/json">
                        {
                          "props": {
                            "pageProps": {
                              "pageData": {
                                "pageId": "shazam/998877",
                                "entityUniqueId": "SHAZAM_SONG::998877",
                                "entityData": { "title": "Małomiasteczkowy", "artistName": "Dawid Podsiadło", "type": "song" },
                                "sections": [
                                  {
                                    "links": [
                                      { "platform": "spotify", "url": "https://open.spotify.com/track/111abc" }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                        </script>
                        </body></html>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                url.startsWith("https://itunes.apple.com/search") -> respond(
                    content = """{"resultCount":0,"results":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url.startsWith("https://api.deezer.com/search") -> respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": 567890,
                              "title": "Małomiasteczkowy",
                              "link": "https://www.deezer.com/track/567890",
                              "artist": { "name": "Dawid Podsiadło" },
                              "album": { "title": "Małomiasteczkowy" }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                url == "https://song.link/d/567890" -> respond(
                    content = """
                        <!DOCTYPE html>
                        <html><body>
                        <script id="__NEXT_DATA__" type="application/json">
                        {
                          "props": {
                            "pageProps": {
                              "pageData": {
                                "pageId": "d/567890",
                                "entityUniqueId": "DEEZER_SONG::567890",
                                "entityData": { "title": "Małomiasteczkowy", "artistName": "Dawid Podsiadło", "type": "song" },
                                "sections": [
                                  {
                                    "links": [
                                      { "platform": "tidal", "url": "https://listen.tidal.com/track/96543210" },
                                      { "platform": "deezer", "url": "https://www.deezer.com/track/567890" }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                        </script>
                        </body></html>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
        val result = engine.resolveTargetUrl(
            inputUrl = "https://www.shazam.com/track/998877",
            targetPlatformKey = "tidal",
            isPro = true,
            forceRefresh = true,
            audiophileMode = true
        )

        assertTrue(result is ResolutionResult.Success)
        assertEquals("tidal", result.platform)
        assertEquals("https://listen.tidal.com/track/96543210", result.targetUrl)
        assertEquals("tidal://track/96543210", result.nativeAppUri)
    }

    @Test
    fun testL2SearchFallbackDoesNotShortCircuitDirectTidalResolution() = runTest {
        val prevBaseUrl = EngineConfig.backendCacheBaseUrl
        val prevWebUrl = EngineConfig.backendWebBaseUrl
        EngineConfig.configureBackend(cacheBaseUrl = "https://cache.songflip.link", webBaseUrl = prevWebUrl)
        try {
            val mockEngine = MockEngine { request ->
                val url = request.url.toString()
                when {
                    url.startsWith("https://cache.songflip.link/resolve") -> respond(
                        content = """{"status":"success","item":{"title":"Get Lucky","artist":"Daft Punk","isAlbum":false,"links":{"tidal":"https://listen.tidal.com/search?q=Daft+Punk+Get+Lucky"}}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    url.contains("tidal.com/v1/search") -> respond("", status = HttpStatusCode.Unauthorized)
                    url.contains("song.link") -> respond(
                        content = """
                            <!DOCTYPE html>
                            <html><body>
                            <script id="__NEXT_DATA__" type="application/json">
                            {
                              "props": {
                                "pageProps": {
                                  "pageData": {
                                    "pageId": "s/getlucky",
                                    "entityUniqueId": "SPOTIFY_SONG::getlucky",
                                    "entityData": { "title": "Get Lucky", "artistName": "Daft Punk", "type": "song" },
                                    "sections": [
                                      {
                                        "links": [
                                          { "platform": "tidal", "url": "https://tidal.com/browse/track/55667788" }
                                        ]
                                      }
                                    ]
                                  }
                                }
                              }
                            }
                            </script>
                            </body></html>
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "text/html")
                    )
                    else -> respond("", status = HttpStatusCode.NotFound)
                }
            }

            val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
            val result = engine.resolveTargetUrl(
                inputUrl = "https://open.spotify.com/track/2Foc5Q5nqNiosCNqttzHof",
                targetPlatformKey = "tidal",
                isPro = true,
                authToken = "pro-token",
                forceRefresh = true
            )

            assertTrue(result is ResolutionResult.Success)
            assertEquals("tidal", result.platform)
            assertEquals("https://tidal.com/browse/track/55667788", result.targetUrl)
            assertEquals("tidal://track/55667788", result.nativeAppUri)
        } finally {
            EngineConfig.configureBackend(cacheBaseUrl = prevBaseUrl, webBaseUrl = prevWebUrl)
        }
    }

    @Test
    fun testL2DirectTidalUsedInAudiophileModeWhenClientTidalV1Unauthorized() = runTest {
        val prevBaseUrl = EngineConfig.backendCacheBaseUrl
        val prevWebUrl = EngineConfig.backendWebBaseUrl
        EngineConfig.configureBackend(cacheBaseUrl = "https://cache.songflip.link", webBaseUrl = prevWebUrl)
        try {
            val mockEngine = MockEngine { request ->
                val url = request.url.toString()
                when {
                    url.startsWith("https://cache.songflip.link/resolve") -> respond(
                        content = """{"status":"success","item":{"title":"Sanah Song","artist":"sanah","isAlbum":false,"links":{"tidal":"https://tidal.com/track/44556677"}}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                    url.contains("tidal.com/v1/search") -> respond("", status = HttpStatusCode.Unauthorized)
                    url.contains("song.link") -> respond("", status = HttpStatusCode.InternalServerError)
                    else -> respond("", status = HttpStatusCode.NotFound)
                }
            }

            val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
            val result = engine.resolveTargetUrl(
                inputUrl = "https://www.shazam.com/track/112233",
                targetPlatformKey = "tidal",
                isPro = true,
                authToken = "pro-token",
                forceRefresh = true,
                audiophileMode = true
            )

            assertTrue(result is ResolutionResult.Success)
            assertEquals("tidal", result.platform)
            assertEquals("https://tidal.com/track/44556677", result.targetUrl)
            assertEquals("tidal://track/44556677", result.nativeAppUri)
        } finally {
            EngineConfig.configureBackend(cacheBaseUrl = prevBaseUrl, webBaseUrl = prevWebUrl)
        }
    }

    @Test
    fun testStaleTidalSearchInL1CacheSelfHealsToDirectTrack() = runTest {
        val cache = LinkCache()
        val sourceUrl = "https://open.spotify.com/track/2Foc5Q5nqNiosCNqttzHof"
        cache.put(
            canonicalUrl = sourceUrl,
            targetPlatformKey = "tidal",
            result = ResolutionResult.Success(
                targetUrl = "https://listen.tidal.com/search?q=Daft%20Punk",
                platform = "tidal_search",
                title = "Get Lucky",
                artist = "Daft Punk",
                isAlbum = false,
                nativeAppUri = null
            ),
            currentTimeMs = 1_000_000L
        )

        val mockEngine = MockEngine { request ->
            val url = request.url.toString()
            if (url.contains("song.link")) {
                respond(
                    content = """
                        <!DOCTYPE html>
                        <html><body>
                        <script id="__NEXT_DATA__" type="application/json">
                        {
                          "props": {
                            "pageProps": {
                              "pageData": {
                                "pageId": "s/getlucky",
                                "entityUniqueId": "SPOTIFY_SONG::getlucky",
                                "entityData": { "title": "Get Lucky", "artistName": "Daft Punk", "type": "song" },
                                "sections": [
                                  {
                                    "links": [
                                      { "platform": "tidal", "url": "https://tidal.com/browse/track/88990011" }
                                    ]
                                  }
                                ]
                              }
                            }
                          }
                        }
                        </script>
                        </body></html>
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
            } else {
                respond("", status = HttpStatusCode.NotFound)
            }
        }

        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = cache)
        val result = engine.resolveTargetUrl(
            inputUrl = sourceUrl,
            targetPlatformKey = "tidal",
            forceRefresh = false
        )

        assertTrue(result is ResolutionResult.Success)
        assertEquals("tidal", result.platform)
        assertEquals("https://tidal.com/browse/track/88990011", result.targetUrl)
    }

    @Test
    fun testL2ServerCacheForwardsPlatformAndCountryCode() = runTest {
        val prevBaseUrl = EngineConfig.backendCacheBaseUrl
        val prevWebUrl = EngineConfig.backendWebBaseUrl
        EngineConfig.configureBackend(cacheBaseUrl = "https://cache.songflip.link", webBaseUrl = prevWebUrl)
        try {
            var capturedPlatform: String? = null
            var capturedCountry: String? = null
            val mockEngine = MockEngine { request ->
                val url = request.url.toString()
                if (url.startsWith("https://cache.songflip.link/resolve")) {
                    capturedPlatform = request.url.parameters["platform"]
                    capturedCountry = request.url.parameters["country"]
                    respond(
                        content = """{"status":"success","item":{"title":"Bohemian Rhapsody","artist":"Queen","isAlbum":false,"links":{"tidal":"https://tidal.com/track/534050211"}}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json")
                    )
                } else {
                    respond("", status = HttpStatusCode.NotFound)
                }
            }

            val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())
            val result = engine.resolveTargetUrl(
                inputUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
                targetPlatformKey = "tidal",
                isPro = true,
                authToken = "pro-tok"
            )

            assertTrue(result is ResolutionResult.Success)
            assertEquals("tidal", capturedPlatform)
            assertTrue(!capturedCountry.isNullOrBlank(), "Expected non-blank country parameter on /resolve")
        } finally {
            EngineConfig.configureBackend(cacheBaseUrl = prevBaseUrl, webBaseUrl = prevWebUrl)
        }
    }

    @Test
    fun `resolveTargetUrl falls back to stale L1 cache when offline or upstream fails`() = runTest {
        val prevBaseUrl = EngineConfig.backendCacheBaseUrl
        val prevWebUrl = EngineConfig.backendWebBaseUrl
        EngineConfig.configureBackend(cacheBaseUrl = "", webBaseUrl = "")
        try {
            val cache = LinkCache()
            val canonical = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"
            cache.put(
                canonicalUrl = canonical,
                targetPlatformKey = "appleMusic",
                result = ResolutionResult.Success(
                    targetUrl = "https://music.apple.com/us/album/bohemian-rhapsody/1440806041?i=1440806768",
                    platform = "appleMusic",
                    title = "Bohemian Rhapsody",
                    artist = "Queen"
                ),
                currentTimeMs = 100L,
                isHistory = true
            )

            val failingClient = HttpClient(MockEngine { _ ->
                respond("", status = HttpStatusCode.InternalServerError)
            })
            val engine = SongLinkEngine(client = failingClient, cache = cache)
            val result = engine.resolveTargetUrl(
                inputUrl = canonical,
                targetPlatformKey = "appleMusic"
            )

            assertTrue(result is ResolutionResult.Success, "Expected stale L1 hit on upstream failure, got $result")
            assertEquals("https://music.apple.com/us/album/bohemian-rhapsody/1440806041?i=1440806768", result.targetUrl)
        } finally {
            EngineConfig.configureBackend(cacheBaseUrl = prevBaseUrl, webBaseUrl = prevWebUrl)
            de.goork.songflip.core.engine.resilience.PlatformCircuitBreaker.shared.reset()
        }
    }

    @Test
    fun `QobuzResolver falls back to URL slug when Qobuz album API returns 404`() = runTest {
        val client = HttpClient(MockEngine { _ ->
            respond("""{"status":"error","code":404}""", status = HttpStatusCode.NotFound)
        })
        val resolver = de.goork.songflip.core.engine.resolvers.QobuzResolver(
            client = client,
            circuitBreaker = de.goork.songflip.core.engine.resilience.PlatformCircuitBreaker()
        )
        val extracted = resolver.extractMetadata("https://www.qobuz.com/us-en/album/veronica-falls-veronica-falls/k12j4wl8biznb")
        assertEquals("veronica falls veronica falls", extracted)
        val extractedTrack = resolver.extractMetadata("https://www.qobuz.com/fr-fr/track/les-passantes/463624949")
        assertEquals("les passantes", extractedTrack)
    }

    @Test
    fun `PodcastResolver extractPodcastFallbackQuery skips trailing UUID segments`() {
        val resolver = PodcastResolver(
            client = HttpClient(MockEngine { respond("") }),
            json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true },
            cache = LinkCache()
        )
        assertEquals(
            "de ongelooflijke podcast",
            resolver.extractPodcastFallbackQuery(
                "https://pocketcasts.com/podcast/de-ongelooflijke-podcast/e0b54e30-3995-0137-f265-1d245fc5f9cf"
            )
        )
    }

    @Test
    fun `non-entity Spotify navigation URLs return UnsupportedEntity and Branch full_url unwraps`() = runTest {
        val mockEngine = MockEngine { request ->
            val u = request.url.toString()
            if (u.contains("song.link/s/4PTG3Z6ehGkBFwjybzWkR8")) {
                val html = """
                    <html><body><script id="__NEXT_DATA__" type="application/json">
                    {"props":{"pageProps":{"pageData":{"pageId":"s/4PTG3Z6ehGkBFwjybzWkR8","entityUniqueId":"SPOTIFY_SONG::4PTG3Z6ehGkBFwjybzWkR8","entityData":{"title":"Never Gonna Give You Up","artistName":"Rick Astley","type":"song"},"sections":[{"links":[{"platform":"tidal","url":"https://listen.tidal.com/track/105707768"}]}]}}}}
                    </script></body></html>
                """.trimIndent()
                respond(html, status = HttpStatusCode.OK)
            } else {
                respond("", status = HttpStatusCode.NotFound)
            }
        }
        val engine = SongLinkEngine(client = HttpClient(mockEngine), cache = LinkCache())

        val rootResult = engine.resolveTargetUrl("https://open.spotify.com/", "tidal")
        assertTrue(rootResult is ResolutionResult.UnsupportedEntity, "Expected UnsupportedEntity, got $rootResult")
        assertEquals("platform_navigation", (rootResult as ResolutionResult.UnsupportedEntity).entityType)

        val wrappedResult = engine.resolveTargetUrl("https://open.spotify.com/wrapped", "tidal")
        assertTrue(wrappedResult is ResolutionResult.UnsupportedEntity, "Expected UnsupportedEntity, got $wrappedResult")
        assertEquals("platform_navigation", (wrappedResult as ResolutionResult.UnsupportedEntity).entityType)

        val branchResult = engine.resolveTargetUrl(
            "https://spotify.app.link/?product=open&%24full_url=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F4PTG3Z6ehGkBFwjybzWkR8",
            "tidal"
        )
        assertTrue(branchResult is ResolutionResult.Success, "Expected Success, got $branchResult")
        assertEquals("https://listen.tidal.com/track/105707768", (branchResult as ResolutionResult.Success).targetUrl)
    }
}

