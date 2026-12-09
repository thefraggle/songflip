package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.util.SongFlipLogger
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.put

data class YouTubeVideoDetails(
    val videoId: String,
    val title: String,
    val author: String?,
    val lengthSeconds: Long? = null,
    val thumbnailUrl: String? = null
)

class YouTubeMusicResolver(
    private val client: HttpClient
) : PlatformResolver {

    override val platform: MusicPlatform = MusicPlatform.YOUTUBE_MUSIC

    private val ytVideoRendererRegex = Regex("\"videoRenderer\":\\s*\\{\"videoId\":\\s*\"([a-zA-Z0-9_-]{11})\"")
    private val ytVideoIdJsonRegex = Regex("\"videoId\":\\s*\"([a-zA-Z0-9_-]{11})\"")
    private val ytVideoIdWithTitleRegex = Regex(
        "\"videoId\":\\s*\"([a-zA-Z0-9_-]{11})\"[^{]{0,300}\"title\":\\s*\\{[^}]{0,200}\"(?:text|simpleText)\":\\s*\"([^\"]{2,140})\""
    )
    private val ytWatchRegex = Regex("/watch\\?v=([a-zA-Z0-9_-]{11})")
    private val ytAlbumPlaylistRegex = Regex("\"playlistId\":\\s*\"(OLAK5uy_[a-zA-Z0-9_-]+)\"")
    private val ytAlbumBrowseRegex = Regex("\"browseId\":\\s*\"(MPREb_[a-zA-Z0-9_-]+)\"")

    override suspend fun resolveTrack(query: String, audiophileMode: Boolean): String? {
        // Strategy 1: YouTube Music Innertube Web Client Search (Primary)
        val innertubeVideoId = searchYouTubeMusicInnertube(query)
        if (innertubeVideoId != null) {
            return "https://music.youtube.com/watch?v=$innertubeVideoId"
        }

        // Strategy 2: HTML Scraping via Desktop Web Search (Fallback)
        val scrapedVideoId = searchYouTubeHtmlScraping(query)
        if (scrapedVideoId != null) {
            return "https://music.youtube.com/watch?v=$scrapedVideoId"
        }

        return null
    }

    override suspend fun resolveAlbum(query: String, audiophileMode: Boolean): String? {
        val primary = executeAlbumSearch(query)
        if (primary != null) return primary
        val stripped = ResolverUtils.stripEditionSuffix(query)
        if (stripped != query && stripped.isNotBlank()) {
            return executeAlbumSearch(stripped)
        }
        return null
    }

    private suspend fun executeAlbumSearch(query: String): String? {
        val innertubeAlbum = searchYouTubeMusicAlbumInnertube(query)
        if (innertubeAlbum != null) return innertubeAlbum

        val scrapedAlbum = searchYouTubeAlbumHtmlScraping(query)
        if (scrapedAlbum != null) return scrapedAlbum

        return null
    }

    private fun buildInnertubeSearchPayload(query: String, params: String? = null): String {
        return kotlinx.serialization.json.buildJsonObject {
            put("context", kotlinx.serialization.json.buildJsonObject {
                put("client", kotlinx.serialization.json.buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20240101.01.00")
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            put("query", query)
            if (params != null) {
                put("params", params)
            }
        }.toString()
    }

    private fun selectBestVideoIdFromBody(body: String, query: String): String? {
        val candidates = ytVideoIdWithTitleRegex.findAll(body)
            .take(8)
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()
        if (candidates.isNotEmpty()) {
            val best = ResolverUtils.findBestCandidate(
                candidates = candidates,
                query = query,
                getArtist = { "" },
                getTitle = { it.second }
            )
            if (best != null) return best.first
        }
        val rendererMatch = ytVideoRendererRegex.find(body)
        if (rendererMatch != null) return rendererMatch.groupValues[1]
        val jsonMatch = ytVideoIdJsonRegex.find(body)
        if (jsonMatch != null) return jsonMatch.groupValues[1]
        return ytWatchRegex.find(body)?.groupValues?.get(1)
    }

    private suspend fun searchYouTubeMusicInnertube(query: String): String? {
        return try {
            val payload = buildInnertubeSearchPayload(query, "Eg-KAQwIARAAGAAgACgAMABqChAMEAMQBBAFEAo%3D")

            val resp = client.post("https://music.youtube.com/youtubei/v1/search") {
                contentType(ContentType.Application.Json)
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                header("Origin", "https://music.youtube.com")
                header("Referer", "https://music.youtube.com/")
                setBody(payload)
            }

            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText()
                return selectBestVideoIdFromBody(body, query)
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            SongFlipLogger.d("YouTubeMusicResolver", "Innertube search failed for '$query': ${t.message}")
            null
        }
    }

    private suspend fun searchYouTubeHtmlScraping(query: String): String? {
        return try {
            val encoded = query.encodeURLParameter()
            val resp = client.get("https://www.youtube.com/results?search_query=$encoded") {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                header("Accept-Language", "en-US,en;q=0.9")
            }

            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText()
                return selectBestVideoIdFromBody(body, query)
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            SongFlipLogger.d("YouTubeMusicResolver", "YouTube HTML search failed for '$query': ${t.message}")
            null
        }
    }

    private suspend fun searchYouTubeMusicAlbumInnertube(query: String): String? {
        suspend fun executeSearch(params: String?): String? {
            val payload = buildInnertubeSearchPayload(query, params)

            val resp = client.post("https://music.youtube.com/youtubei/v1/search") {
                contentType(ContentType.Application.Json)
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                setBody(payload)
            }

            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText()
                val albumMatch = ytAlbumPlaylistRegex.find(body)
                if (albumMatch != null) {
                    return "https://music.youtube.com/playlist?list=${albumMatch.groupValues[1]}"
                }
                val browseMatch = ytAlbumBrowseRegex.find(body)
                if (browseMatch != null) {
                    return "https://music.youtube.com/browse/${browseMatch.groupValues[1]}"
                }
            }
            return null
        }

        return try {
            // First attempt with specific album filter param, fallback to unparameterized search
            executeSearch("Eg-KAQwIABAAGAAgACgAMABqChAMEAMQBBAFEAo%3D") ?: executeSearch(null)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    private suspend fun searchYouTubeAlbumHtmlScraping(query: String): String? {
        return try {
            val encoded = "$query album".encodeURLParameter()
            val resp = client.get("https://www.youtube.com/results?search_query=$encoded&sp=EgIQAw%253D%253D") {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            }

            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText()
                val albumMatch = ytAlbumPlaylistRegex.find(body)
                if (albumMatch != null) {
                    return "https://music.youtube.com/playlist?list=${albumMatch.groupValues[1]}"
                }
                val browseMatch = ytAlbumBrowseRegex.find(body)
                if (browseMatch != null) {
                    return "https://music.youtube.com/browse/${browseMatch.groupValues[1]}"
                }
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    override suspend fun resolveArtist(artistName: String): String? {
        return try {
            val encoded = "$artistName Topic".encodeURLParameter()
            val resp = client.get("https://www.youtube.com/results?search_query=$encoded&sp=EgIQAg%253D%253D") {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                header("Accept-Language", "de,en;q=0.9")
            }
            if (!resp.status.isSuccess()) return null
            val html = resp.bodyAsText()
            val channelRendererRegex = "\"channelRenderer\":\\{\"channelId\":\"(UC[a-zA-Z0-9_-]{22})\",.*?\"title\":\\{\"simpleText\":\"(.*?)\"\\}".toRegex()
            val match = channelRendererRegex.find(html)
            if (match != null) {
                val channelId = match.groupValues[1]
                val channelTitle = match.groupValues[2]
                if (channelId.isNotEmpty() && channelTitle.isNotEmpty() && ResolverUtils.isArtistNameMatch(channelTitle, artistName)) {
                    return "https://music.youtube.com/channel/$channelId"
                }
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    suspend fun extractVideoDetails(urlOrVideoId: String): YouTubeVideoDetails? {
        val videoId = extractVideoId(urlOrVideoId) ?: return null
        return try {
            val payload = """
                {
                    "context": {
                        "client": {
                            "clientName": "WEB_REMIX",
                            "clientVersion": "1.20240101.01.00",
                            "hl": "en",
                            "gl": "US"
                        }
                    },
                    "videoId": "$videoId"
                }
            """.trimIndent()

            val resp = client.post("https://music.youtube.com/youtubei/v1/player") {
                contentType(ContentType.Application.Json)
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                header("Origin", "https://music.youtube.com")
                header("Referer", "https://music.youtube.com/")
                setBody(payload)
            }

            if (resp.status.isSuccess()) {
                val body = resp.bodyAsText()
                val titleMatch = Regex(""""videoDetails"\s*:\s*\{[^}]*"title"\s*:\s*"([^"]+)"""").find(body)
                    ?: Regex(""""title"\s*:\s*"([^"]+)"""").find(body)
                val authorMatch = Regex(""""author"\s*:\s*"([^"]+)"""").find(body)
                val lengthMatch = Regex(""""lengthSeconds"\s*:\s*"([0-9]+)"""").find(body)

                if (titleMatch != null) {
                    val rawTitle = titleMatch.groupValues[1]
                    val cleanTitle = de.goork.songflip.core.util.UrlUtils.cleanVideoTitle(rawTitle)
                    val author = authorMatch?.groupValues?.get(1)?.trim()
                    val length = lengthMatch?.groupValues?.get(1)?.toLongOrNull()
                    return YouTubeVideoDetails(
                        videoId = videoId,
                        title = cleanTitle,
                        author = author?.ifBlank { null },
                        lengthSeconds = length,
                        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                    )
                }
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    fun extractVideoId(input: String): String? {
        if (input.length == 11 && !input.contains("/") && !input.contains("?")) {
            return input
        }
        val match = Regex("""(?:v=|/watch\?v=|youtu\.be/|/v/|/embed/|/shorts/|video:)([a-zA-Z0-9_-]{11})""").find(input)
        return match?.groupValues?.get(1)
    }
}
