package de.goork.songflip.core.engine

import de.goork.songflip.core.engine.resolvers.AppleMusicResolver
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppleMusicResolverTest {

    @Test
    fun `resolveTrack falls back to Apple Music web search and iTunes lookup when search returns empty`() = runTest {
        val mockEngine = MockEngine { request ->
            val u = request.url.toString()
            when {
                u.startsWith("https://itunes.apple.com/search") -> respond(
                    content = """{"resultCount":0,"results":[]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                u.startsWith("https://music.apple.com/de/search") -> respond(
                    content = """<html><body>{"kind":"song","identifiers":{"storeAdamID":"177001122"}}</body></html>""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
                u.startsWith("https://itunes.apple.com/lookup") && u.contains("177001122") -> respond(
                    content = """{"resultCount":1,"results":[{"artistId":9001,"artistName":"Indie Nova","trackName":"Hidden Gem","collectionName":"Hidden Gem","trackTimeMillis":210000,"trackViewUrl":"https://music.apple.com/de/album/hidden-gem/177001100?i=177001122"}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("", status = HttpStatusCode.NotFound)
            }
        }
        val resolver = AppleMusicResolver(HttpClient(mockEngine), countryCodeProvider = { "DE" })
        val resolved = resolver.resolveTrack("Indie Nova Hidden Gem")
        assertEquals("https://music.apple.com/de/album/hidden-gem/177001100?i=177001122", resolved)
    }

    @Test
    fun `resolveTrack prefers candidate matching expectedDurationMs in standard and audiophile modes`() = runTest {
        val searchPayload = """
            {
              "resultCount": 2,
              "results": [
                {
                  "artistId": 10,
                  "artistName": "Midnight Echo",
                  "trackName": "Starlight",
                  "collectionName": "Starlight",
                  "trackTimeMillis": 88000,
                  "trackViewUrl": "https://music.apple.com/us/album/starlight-snippet/1?i=101"
                },
                {
                  "artistId": 10,
                  "artistName": "Midnight Echo",
                  "trackName": "Starlight",
                  "collectionName": "Starlight LP",
                  "trackCount": 10,
                  "trackTimeMillis": 215000,
                  "trackViewUrl": "https://music.apple.com/us/album/starlight-lp/2?i=202"
                }
              ]
            }
        """.trimIndent()

        val mockEngine = MockEngine { request ->
            val u = request.url.toString()
            if (u.startsWith("https://itunes.apple.com/search")) {
                respond(
                    content = searchPayload,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            } else {
                respond("", status = HttpStatusCode.NotFound)
            }
        }
        val resolver = AppleMusicResolver(HttpClient(mockEngine), countryCodeProvider = { "US" })
        assertEquals(
            "https://music.apple.com/us/album/starlight-lp/2?i=202",
            resolver.resolveTrack("Midnight Echo Starlight", audiophileMode = false, expectedDurationMs = 214500L)
        )
        assertEquals(
            "https://music.apple.com/us/album/starlight-lp/2?i=202",
            resolver.resolveTrack("Midnight Echo Starlight", audiophileMode = true, expectedDurationMs = 214500L)
        )
    }

    @Test
    fun `resolveArtist disambiguates homonym artists using referenceTrackTitle`() = runTest {
        val mockEngine = MockEngine { request ->
            val u = request.url.toString()
            when {
                u.contains("entity=musicArtist") -> respond(
                    content = """
                        {
                          "resultCount": 2,
                          "results": [
                            {"artistId": 111, "artistName": "Nova", "artistLinkUrl": "https://music.apple.com/us/artist/nova/111"},
                            {"artistId": 222, "artistName": "Nova", "artistLinkUrl": "https://music.apple.com/us/artist/nova/222"}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                u.contains("entity=song") && u.contains("Solar") -> respond(
                    content = """
                        {
                          "resultCount": 1,
                          "results": [
                            {"artistId": 222, "artistName": "Nova", "trackName": "Solar Drift", "artistViewUrl": "https://music.apple.com/us/artist/nova/222"}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
                else -> respond("""{"resultCount":0,"results":[]}""", status = HttpStatusCode.OK)
            }
        }
        val resolver = AppleMusicResolver(HttpClient(mockEngine), countryCodeProvider = { "US" })
        val url = resolver.resolveArtist("Nova", referenceTrackTitle = "Solar Drift")
        assertEquals("https://music.apple.com/us/artist/nova/222", url)
    }
}
