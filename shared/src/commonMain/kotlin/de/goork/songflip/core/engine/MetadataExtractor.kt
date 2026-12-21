package de.goork.songflip.core.engine

import de.goork.songflip.core.engine.resilience.PlatformCircuitBreaker
import de.goork.songflip.core.engine.resolvers.AppleMusicResolver
import de.goork.songflip.core.engine.resolvers.DeezerResolver
import de.goork.songflip.core.engine.resolvers.QobuzResolver
import de.goork.songflip.core.engine.resolvers.SpotifyResolver
import de.goork.songflip.core.engine.resolvers.YouTubeMusicResolver
import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class CommonOEmbedDto(
    val title: String? = null,
    @SerialName("author_name")
    val authorName: String? = null,
    @SerialName("thumbnail_url")
    val thumbnailUrl: String? = null
)

private data class OgMetadataRule(
    val acceptLanguage: String,
    val titleFirst: Boolean = false,
    val stripSuffixes: List<String>,
    val rejectedTitles: Set<String>,
    val slugRegex: Regex,
    val rejectNumericSlug: Boolean = false,
    val formatSlug: (MatchResult) -> String = { match ->
        match.groupValues[1].replace("-", " ").replace("_", " ").trim()
    },
    val postProcessTitle: (String) -> String = { it }
)

private val OG_TITLE_REGEX = Regex("<meta\\s+property=[\"']og:title[\"']\\s+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
private val OG_TITLE_ALT_REGEX = Regex("<meta\\s+content=[\"']([^\"']+)[\"']\\s+property=[\"']og:title[\"']", RegexOption.IGNORE_CASE)
private val HTML_TITLE_REGEX = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)

private val OG_METADATA_RULES: Map<MusicPlatform, OgMetadataRule> = mapOf(
    MusicPlatform.BEATPORT to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9",
        stripSuffixes = listOf(" | Music & Downloads on Beatport", " | Beatport", " on Beatport"),
        rejectedTitles = setOf("play", "beatport"),
        slugRegex = Regex("beatport\\.com(?:/[a-z]{2})?/(?:track|release)/([a-zA-Z0-9_-]+)/\\d+"),
        postProcessTitle = { it.replace(Regex("\\[[^\\]]+\\]$"), "").trim() }
    ),
    MusicPlatform.AUDIOMACK to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9",
        titleFirst = true,
        stripSuffixes = listOf(": Listen on Audiomack", " | Audiomack", " on Audiomack"),
        rejectedTitles = setOf("audiomack"),
        slugRegex = Regex("audiomack\\.com/([a-zA-Z0-9_-]+)/(?:song|album)/([a-zA-Z0-9_-]+)"),
        formatSlug = { match ->
            val artist = match.groupValues[1].replace("-", " ").replace("_", " ").trim()
            val title = match.groupValues[2].replace("-", " ").replace("_", " ").trim()
            "$artist $title".trim()
        },
        postProcessTitle = { cleaned ->
            if (cleaned.contains(" by ")) {
                val titlePart = cleaned.substringBefore(" by ").trim()
                val artistPart = cleaned.substringAfter(" by ").trim()
                if (titlePart.isNotBlank() && artistPart.isNotBlank()) "$artistPart - $titlePart" else cleaned
            } else {
                cleaned
            }
        }
    ),
    MusicPlatform.IDAGIO to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9",
        stripSuffixes = listOf(" on IDAGIO", " | IDAGIO", " - IDAGIO"),
        rejectedTitles = setOf("idagio"),
        slugRegex = Regex("idagio\\.com/(?:[a-z]{2}/)?(?:recordings|albums|tracks|profiles)/([a-zA-Z0-9_-]+)"),
        rejectNumericSlug = true
    ),
    MusicPlatform.ANGHAMI to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9,ar;q=0.8",
        stripSuffixes = listOf(" on Anghami", " | Anghami", " - Anghami"),
        rejectedTitles = setOf("anghami"),
        slugRegex = Regex("anghami\\.com/(?:song|album|playlist)/([a-zA-Z0-9_-]+)"),
        rejectNumericSlug = true
    ),
    MusicPlatform.TIDAL to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9",
        stripSuffixes = listOf(" on TIDAL", " - TIDAL", " | TIDAL"),
        rejectedTitles = setOf("tidal", "not found", "not found - tidal", "listen on tidal"),
        slugRegex = Regex("(^$)"),
        postProcessTitle = { cleaned ->
            val byIdx = cleaned.lastIndexOf(" by ")
            if (byIdx > 0 && !cleaned.contains(" - ")) {
                val titlePart = cleaned.substring(0, byIdx).trim()
                val artistPart = cleaned.substring(byIdx + 4).trim()
                if (titlePart.isNotBlank() && artistPart.isNotBlank()) "$artistPart - $titlePart" else cleaned
            } else {
                cleaned
            }
        }
    ),
    MusicPlatform.BANDCAMP to OgMetadataRule(
        acceptLanguage = "en-US,en;q=0.9",
        stripSuffixes = listOf(" | Bandcamp"),
        rejectedTitles = setOf("bandcamp", "music", "merch"),
        slugRegex = Regex("(?:https?://)?([a-zA-Z0-9_-]+)\\.bandcamp\\.com/(?:track|album)/([a-zA-Z0-9_-]+)"),
        formatSlug = { match ->
            val subdomain = match.groupValues[1]
            val trackSlug = match.groupValues[2].replace("-", " ").replace("_", " ").trim()
            if (trackSlug.length <= 2 || trackSlug.all { it.isDigit() }) {
                ""
            } else {
                val artistSlug = subdomain.replace("-", " ").replace("_", " ").trim()
                if (artistSlug.isNotBlank() && artistSlug.lowercase() !in setOf("www", "daily", "bandcamp")) {
                    "$artistSlug $trackSlug".trim()
                } else {
                    trackSlug
                }
            }
        },
        postProcessTitle = { cleaned ->
            val byIdx = cleaned.lastIndexOf(", by ")
            when {
                byIdx > 0 -> {
                    val titlePart = cleaned.substring(0, byIdx).trim()
                    val artistPart = cleaned.substring(byIdx + 5).trim()
                    if (titlePart.isNotBlank() && artistPart.isNotBlank()) "$artistPart - $titlePart" else cleaned
                }
                cleaned.contains(" | ") -> {
                    val titlePart = cleaned.substringBefore(" | ").trim()
                    val artistPart = cleaned.substringAfter(" | ").trim()
                    if (titlePart.isNotBlank() && artistPart.isNotBlank()) "$artistPart - $titlePart" else cleaned
                }
                else -> cleaned
            }
        }
    )
)

private val BANDCAMP_ARTIST_RULE = OgMetadataRule(
    acceptLanguage = "en-US,en;q=0.9",
    stripSuffixes = listOf(" | Bandcamp"),
    rejectedTitles = setOf("bandcamp", "music", "merch"),
    slugRegex = Regex("(?:https?://)?([a-zA-Z0-9_-]+)\\.bandcamp\\.com"),
    formatSlug = { match ->
        val subdomain = match.groupValues[1].replace("-", " ").replace("_", " ").trim()
        if (subdomain.lowercase() in setOf("www", "daily", "bandcamp")) "" else subdomain
    },
    postProcessTitle = { cleaned ->
        cleaned.removePrefix("Music | ").removePrefix("Merch | ").trim()
    }
)

/**
 * Extracts music metadata (track title, artist, playlist name) directly from streaming links.
 */
class MetadataExtractor(
    private val client: HttpClient,
    private val json: Json,
    private val appleMusicResolver: AppleMusicResolver,
    private val deezerResolver: DeezerResolver,
    private val youTubeMusicResolver: YouTubeMusicResolver,
    private val spotifyResolver: SpotifyResolver,
    private val qobuzResolver: QobuzResolver,
    private val circuitBreaker: PlatformCircuitBreaker = PlatformCircuitBreaker.shared
) {
    suspend fun extractTrackInfo(url: String): String? {
        return try {
            when (UrlUtils.detectPlatform(url)) {
                MusicPlatform.SPOTIFY -> {
                    val scraped = spotifyResolver.extractEmbedMetadata(url)
                    if (scraped != null && scraped.title.isNotBlank()) {
                        val author = scraped.artist
                        if (!author.isNullOrBlank() && !scraped.title.contains(author, ignoreCase = true)) {
                            "$author ${scraped.title}"
                        } else {
                            scraped.title
                        }
                    } else {
                        spotifyResolver.extractMetadata(url)
                    }
                }
                MusicPlatform.APPLE_MUSIC -> appleMusicResolver.extractMetadata(url)
                MusicPlatform.YOUTUBE_MUSIC -> {
                    val details = youTubeMusicResolver.extractVideoDetails(url)
                    if (details != null && details.title.isNotBlank()) {
                        val author = details.author
                        if (!author.isNullOrBlank() && !details.title.contains(author, ignoreCase = true)) {
                            "$author ${details.title}"
                        } else {
                            details.title
                        }
                    } else {
                        val encoded = url.encodeURLParameter()
                        val resp = client.get("https://www.youtube.com/oembed?url=$encoded&format=json")
                        if (resp.status.isSuccess()) {
                            val oembed = json.decodeFromString<CommonOEmbedDto>(resp.bodyAsText())
                            val rawTitle = oembed.title ?: ""
                            val author = oembed.authorName ?: ""
                            val title = UrlUtils.cleanVideoTitle(rawTitle)
                            val cleanAuthor = author.replace(Regex("(?i)\\s*[-–—]?\\s*vevo$"), "").replace(Regex("(?i)\\s*[-–—]?\\s*topic$"), "").trim()
                            if (title.isNotEmpty()) {
                                if (cleanAuthor.isNotEmpty() && !title.contains(cleanAuthor, ignoreCase = true)) "$cleanAuthor $title" else title
                            } else null
                        } else null
                    }
                }
                MusicPlatform.DEEZER -> {
                    val encoded = url.encodeURLParameter()
                    val apiTitle = runCatching {
                        val resp = client.get("https://api.deezer.com/oembed?url=$encoded")
                        if (resp.status.isSuccess()) {
                            json.decodeFromString<CommonOEmbedDto>(resp.bodyAsText()).title?.takeIf { it.isNotEmpty() }
                        } else null
                    }.getOrNull()
                    if (!apiTitle.isNullOrEmpty()) return apiTitle

                    val data = fetchDeezerWebDataObject(url) ?: return null
                    val trackTitle = data["SNG_TITLE"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
                        ?: data["ALB_TITLE"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return null
                    val artistName = data["ART_NAME"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
                    if (artistName != null) "$artistName - $trackTitle" else trackTitle
                }
                MusicPlatform.TIDAL -> {
                    val lower = url.lowercase()
                    if (lower.contains("/artist/") || lower.contains("/playlist/")) {
                        null
                    } else {
                        OG_METADATA_RULES[MusicPlatform.TIDAL]?.let { extractOgMetadata(url, it) }
                    }
                }
                MusicPlatform.SOUNDCLOUD -> {
                    val host = "soundcloud.com"
                    if (circuitBreaker.canExecute(host)) {
                        val encoded = url.encodeURLParameter()
                        val resp = client.get("https://soundcloud.com/oembed?url=$encoded&format=json") {
                            header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                        }
                        if (resp.status.value in setOf(403, 406, 429)) {
                            circuitBreaker.recordRateLimit(host, retryAfterSeconds = 900L)
                        } else if (resp.status.isSuccess()) {
                            circuitBreaker.recordSuccess(host)
                            val oembed = json.decodeFromString<CommonOEmbedDto>(resp.bodyAsText())
                            val author = oembed.authorName
                            var rawTitle = oembed.title
                            if (!rawTitle.isNullOrEmpty() && !author.isNullOrBlank() && rawTitle.lowercase().endsWith(" by ${author.lowercase()}")) {
                                rawTitle = rawTitle.dropLast(" by $author".length).trim()
                            }
                            if (!rawTitle.isNullOrEmpty()) {
                                val title = UrlUtils.cleanVideoTitle(rawTitle)
                                return if (!author.isNullOrEmpty() && !title.contains(author, ignoreCase = true)) "$author $title" else title
                            }
                        }
                    }
                    extractSoundCloudSlugFallback(url)
                }
                MusicPlatform.AMAZON_MUSIC -> {
                    val clean = url.substringBefore("?").trimEnd('/')
                    val slug = clean.substringAfterLast("/")
                        .replace("-", " ")
                        .replace("_", " ")
                        .trim()
                    if (slug.isNotBlank() && slug.length > 2 && !slug.all { it.isDigit() }) slug else null
                }
                MusicPlatform.BANDCAMP -> {
                    val clean = url.substringBefore("?").trimEnd('/')
                    if (clean.contains("/track/") || clean.contains("/album/")) {
                        OG_METADATA_RULES[MusicPlatform.BANDCAMP]?.let { extractOgMetadata(clean, it) }
                    } else null
                }
                MusicPlatform.QOBUZ -> qobuzResolver.extractMetadata(url)
                MusicPlatform.BEATPORT,
                MusicPlatform.AUDIOMACK,
                MusicPlatform.IDAGIO,
                MusicPlatform.ANGHAMI -> OG_METADATA_RULES[UrlUtils.detectPlatform(url)]?.let { extractOgMetadata(url, it) }
                else -> {
                    if (UrlUtils.isLastFmUrl(url)) {
                        UrlUtils.parseLastFmUrl(url)?.let { return "${it.artist} ${it.title}" }
                        return extractOgMetadata(
                            url,
                            OgMetadataRule(
                                acceptLanguage = "en-US,en;q=0.9",
                                stripSuffixes = listOf(" | Last.fm", " — Last.fm", " - Last.fm"),
                                rejectedTitles = setOf("last.fm"),
                                slugRegex = Regex("""/music/([^/?#]+)""")
                            )
                        )
                    }
                    if (url.contains("shazam.com")) {
                        val trackMatch = Regex("shazam\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?track/([0-9]+)", RegexOption.IGNORE_CASE).find(url)
                        val trackId = trackMatch?.groupValues?.get(1) ?: url.substringAfter("/track/", "").substringBefore("/").substringBefore("?").trim().takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
                        if (!trackId.isNullOrEmpty()) {
                            val resp = client.get("https://amp.shazam.com/discovery/v5/en-US/US/web/-/track/$trackId") {
                                header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1")
                            }
                            if (resp.status.isSuccess()) {
                                val body = resp.bodyAsText()
                                val root = json.parseToJsonElement(body).jsonObject
                                val title = root["title"]?.jsonPrimitive?.content?.trim()
                                val artist = root["subtitle"]?.jsonPrimitive?.content?.trim()
                                if (!title.isNullOrEmpty() && !artist.isNullOrEmpty()) {
                                    return "$artist $title"
                                }
                            }
                        }
                        val songMatch = Regex("shazam\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?song/([0-9]+)(?:/([a-zA-Z0-9_-]+))?", RegexOption.IGNORE_CASE).find(url)
                        val songId = songMatch?.groupValues?.get(1) ?: trackId
                        val songSlug = songMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() }
                        if (!songId.isNullOrEmpty()) {
                            val html = try {
                                val ssrResp = client.get(url) {
                                    header("User-Agent", "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)")
                                    header("Accept", "text/html,application/xhtml+xml")
                                }
                                if (ssrResp.status.isSuccess()) ssrResp.bodyAsText() else ""
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                ""
                            }
                            val parsed = parseShazamHtmlMetadata(html, songId, songSlug)
                            if (parsed != null && parsed.title.isNotBlank()) {
                                return listOf(parsed.artist, parsed.title).filter { it.isNotBlank() }.joinToString(" ")
                            }
                        }
                        null
                    } else {
                        null
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private suspend fun extractOgMetadata(url: String, rule: OgMetadataRule): String? {
        val host = url.substringAfter("://", "").substringBefore("/").substringBefore("?").lowercase()
        if (host.isNotEmpty() && !circuitBreaker.canExecute(host)) {
            return extractSlugFallback(url, rule)
        }
        return try {
            val resp = client.get(url) {
                header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                header("Accept-Language", rule.acceptLanguage)
            }
            if (host.isNotEmpty() && resp.status.value in setOf(403, 406, 429)) {
                circuitBreaker.recordRateLimit(host, retryAfterSeconds = 900L)
                return extractSlugFallback(url, rule)
            }
            if (resp.status.isSuccess()) {
                if (host.isNotEmpty()) circuitBreaker.recordSuccess(host)
                val html = resp.bodyAsText()
                val titleMatch = if (rule.titleFirst) {
                    HTML_TITLE_REGEX.find(html) ?: OG_TITLE_REGEX.find(html) ?: OG_TITLE_ALT_REGEX.find(html)
                } else {
                    OG_TITLE_REGEX.find(html) ?: OG_TITLE_ALT_REGEX.find(html) ?: HTML_TITLE_REGEX.find(html)
                }
                if (titleMatch != null) {
                    var cleaned = titleMatch.groupValues[1]
                        .replace("&amp;", "&")
                        .replace("&#39;", "'")
                        .replace("&quot;", "\"")
                    for (suffix in rule.stripSuffixes) {
                        cleaned = cleaned.substringBefore(suffix)
                    }
                    cleaned = rule.postProcessTitle(cleaned.trim())
                    if (cleaned.isNotBlank() && cleaned.lowercase() !in rule.rejectedTitles) {
                        return cleaned
                    }
                }
            }
            extractSlugFallback(url, rule)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            extractSlugFallback(url, rule)
        }
    }

    private fun extractSoundCloudSlugFallback(url: String): String? {
        val match = Regex("""soundcloud\.com/([a-zA-Z0-9_-]+)/([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)
            ?: return null
        val uploader = match.groupValues[1]
        val trackSlug = match.groupValues[2]
        val reserved = setOf(
            "search", "discover", "upload", "you", "stream", "settings", "sets",
            "charts", "popular", "pages", "terms", "imprint", "tags", "jobs", "mobile", "contact"
        )
        if (uploader.lowercase() in reserved || trackSlug.equals("sets", ignoreCase = true)) return null
        val cleanTrack = trackSlug.replace("-", " ").replace("_", " ").trim()
        if (cleanTrack.isBlank()) return null
        val isGenericUser = Regex("""^user[-_]?\d+$""", RegexOption.IGNORE_CASE).matches(uploader)
        return if (isGenericUser) {
            cleanTrack
        } else {
            val cleanArtist = uploader.replace("-", " ").replace("_", " ").trim()
            "$cleanArtist $cleanTrack".trim()
        }
    }

    private fun extractSlugFallback(url: String, rule: OgMetadataRule): String? {
        val match = rule.slugRegex.find(url) ?: return null
        val slug = rule.formatSlug(match)
        if (slug.isBlank()) return null
        if (rule.rejectNumericSlug && slug.all { it.isDigit() }) return null
        return slug
    }

    suspend fun extractArtistInfo(url: String): String? {
        return try {
            if (url.contains("deezer.com") && url.contains("/artist/")) {
                val artistId = url.substringAfter("/artist/").substringBefore("?").substringBefore("/").trim()
                if (artistId.isNotEmpty()) {
                    val apiName = runCatching {
                        val resp = client.get("https://api.deezer.com/artist/$artistId")
                        if (resp.status.isSuccess()) {
                            val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                            root["name"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }
                        } else null
                    }.getOrNull()
                    if (!apiName.isNullOrEmpty()) return apiName

                    val data = fetchDeezerWebDataObject(url)
                    val ssrName = data?.get("ART_NAME")?.jsonPrimitive?.content?.trim()
                    if (!ssrName.isNullOrEmpty()) return ssrName
                }
            }
            val platform = UrlUtils.detectPlatform(url)
            val lower = url.lowercase()
            if (platform == MusicPlatform.SPOTIFY && lower.contains("/artist/")) {
                val encoded = url.encodeURLParameter()
                val resp = client.get("https://open.spotify.com/oembed?url=$encoded")
                if (resp.status.isSuccess()) {
                    val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                    val title = root["title"]?.jsonPrimitive?.content
                    if (!title.isNullOrEmpty()) return title
                }
            } else if (platform == MusicPlatform.APPLE_MUSIC && lower.contains("/artist/")) {
                val artistId = url.substringAfterLast("/").substringBefore("?").substringBefore("&").trim()
                if (artistId.isNotEmpty() && artistId.all { it.isDigit() }) {
                    val resp = client.get("https://itunes.apple.com/lookup?id=$artistId")
                    if (resp.status.isSuccess()) {
                        val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                        val results = root["results"]?.jsonArray
                        if (results != null && results.isNotEmpty()) {
                            val artistObj = results[0].jsonObject
                            val artistName = artistObj["artistName"]?.jsonPrimitive?.content
                            if (!artistName.isNullOrEmpty()) return artistName
                        }
                    }
                }
            } else if (platform == MusicPlatform.QOBUZ && (lower.contains("/artist/") || lower.contains("/interpreter/"))) {
                return qobuzResolver.extractArtistName(url)
            } else if (platform == MusicPlatform.TIDAL && lower.contains("/artist/")) {
                return OG_METADATA_RULES[MusicPlatform.TIDAL]?.let { extractOgMetadata(url, it) }
            } else if (platform == MusicPlatform.BANDCAMP && !lower.contains("/track/") && !lower.contains("/album/")) {
                return extractOgMetadata(url.substringBefore("?").trimEnd('/'), BANDCAMP_ARTIST_RULE)
            }
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    suspend fun extractPlaylistInfo(url: String): String? {
        return try {
            val platform = UrlUtils.detectPlatform(url)
            val lower = url.lowercase()
            if (platform == MusicPlatform.DEEZER && lower.contains("/playlist/")) {
                val playlistId = url.substringAfter("/playlist/").substringBefore("?").substringBefore("/").trim()
                if (playlistId.isNotEmpty()) {
                    val apiTitle = runCatching {
                        val resp = client.get("https://api.deezer.com/playlist/$playlistId")
                        if (resp.status.isSuccess()) {
                            val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                            root["title"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }
                        } else null
                    }.getOrNull()
                    if (!apiTitle.isNullOrEmpty()) return apiTitle

                    val data = fetchDeezerWebDataObject(url)
                    val ssrTitle = data?.get("TITLE")?.jsonPrimitive?.content?.trim()
                    if (!ssrTitle.isNullOrEmpty()) return ssrTitle
                }
            } else if (platform == MusicPlatform.SPOTIFY && lower.contains("/playlist/")) {
                val encoded = url.encodeURLParameter()
                val resp = client.get("https://open.spotify.com/oembed?url=$encoded")
                if (resp.status.isSuccess()) {
                    val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                    val title = root["title"]?.jsonPrimitive?.content
                    if (!title.isNullOrEmpty()) return title
                }
            }
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    suspend fun resolveShazamToAppleMusic(url: String): String? {
        return try {
            val trackMatch = Regex("shazam\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?track/([0-9]+)", RegexOption.IGNORE_CASE).find(url)
            val trackId = trackMatch?.groupValues?.get(1) ?: url.substringAfter("/track/", "").substringBefore("/").substringBefore("?").trim().takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
            if (!trackId.isNullOrEmpty()) {
                val resp = client.get("https://amp.shazam.com/discovery/v5/en-US/US/web/-/track/$trackId") {
                    header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1")
                }
                if (resp.status.isSuccess()) {
                    val body = resp.bodyAsText()
                    val root = json.parseToJsonElement(body).jsonObject
                    val hub = root["hub"]?.jsonObject
                    val actions = hub?.get("actions")?.jsonArray
                    if (actions != null) {
                        for (actEl in actions) {
                            val act = actEl.jsonObject
                            if (act["name"]?.jsonPrimitive?.content == "apple" && act["type"]?.jsonPrimitive?.content == "applemusicplay") {
                                val appleId = act["id"]?.jsonPrimitive?.content
                                if (!appleId.isNullOrBlank()) {
                                    return "https://music.apple.com/song/$appleId"
                                }
                            }
                        }
                    }
                    val fallbackId = root["trackadamid"]?.jsonPrimitive?.content
                    if (!fallbackId.isNullOrBlank()) {
                        return "https://music.apple.com/song/$fallbackId"
                    }
                }
            }

            val songMatch = Regex("shazam\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?song/([0-9]+)(?:/([a-zA-Z0-9_-]+))?", RegexOption.IGNORE_CASE).find(url)
            val songId = songMatch?.groupValues?.get(1) ?: trackId
            val songSlug = songMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() }
            if (!songId.isNullOrEmpty()) {
                val ssrResp = client.get(url) {
                    header("User-Agent", "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)")
                    header("Accept", "text/html,application/xhtml+xml")
                }
                if (ssrResp.status.isSuccess()) {
                    val parsed = parseShazamHtmlMetadata(ssrResp.bodyAsText(), songId, songSlug)
                    if (!parsed?.verifiedAppleId.isNullOrBlank()) {
                        return "https://music.apple.com/song/${parsed!!.verifiedAppleId}"
                    }
                }
            }
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private data class ShazamParsedMeta(
        val title: String,
        val artist: String,
        val verifiedAppleId: String? = null
    )

    private fun decodeShazamEntities(raw: String): String =
        raw.replace("&amp;", "&", ignoreCase = true)
            .replace("&#x27;", "'", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)

    private fun parseShazamHtmlMetadata(html: String, urlId: String?, slug: String?): ShazamParsedMeta? {
        var title = ""
        var artist = ""
        var verifiedAppleId: String? = null

        if (html.isNotBlank()) {
            val ldRegex = Regex("<script[^>]+type=[\"']application/ld\\+json[\"'][^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
            for (match in ldRegex.findAll(html)) {
                val rawJson = match.groupValues[1].trim()
                if (rawJson.isEmpty()) continue
                try {
                    val elem = json.parseToJsonElement(rawJson)
                    val obj = (elem as? JsonObject) ?: continue
                    val typeStr = obj["@type"]?.jsonPrimitive?.content ?: ""
                    if (typeStr == "MusicRecording") {
                        title = decodeShazamEntities(obj["name"]?.jsonPrimitive?.content.orEmpty()).trim()
                        val byArtistEl = obj["byArtist"]
                        artist = when (byArtistEl) {
                            is JsonObject -> decodeShazamEntities(byArtistEl["name"]?.jsonPrimitive?.content.orEmpty()).trim()
                            else -> decodeShazamEntities(byArtistEl?.jsonPrimitive?.content.orEmpty()).trim()
                        }
                        val targetUrl = obj["potentialAction"]?.jsonObject?.get("target")?.jsonObject?.get("url")?.jsonPrimitive?.content
                            ?: obj["url"]?.jsonPrimitive?.content
                            ?: ""
                        if (!urlId.isNullOrBlank() &&
                            !targetUrl.contains("/song/undefined") &&
                            targetUrl.contains("/song/$urlId")
                        ) {
                            verifiedAppleId = urlId
                        }
                        break
                    }
                } catch (_: Exception) {
                    // Ignore malformed JSON-LD block
                }
            }

            if (title.isEmpty() || artist.isEmpty()) {
                val ogTitle = Regex("<meta\\s+(?:property|name)=[\"']og:title[\"']\\s+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.get(1)
                    ?: Regex("<meta\\s+content=[\"']([^\"']+)[\"']\\s+(?:property|name)=[\"']og:title[\"']", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.get(1)
                if (!ogTitle.isNullOrBlank()) {
                    val cleaned = decodeShazamEntities(ogTitle)
                        .replace(Regex(":\\s*Song Lyrics.*$", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("\\s*\\|\\s*Shazam.*$", RegexOption.IGNORE_CASE), "")
                        .trim()
                    val sepIdx = cleaned.lastIndexOf(" - ")
                    if (sepIdx > 0) {
                        if (title.isEmpty()) title = cleaned.substring(0, sepIdx).trim()
                        if (artist.isEmpty()) artist = cleaned.substring(sepIdx + 3).trim()
                    } else if (title.isEmpty() && cleaned.isNotEmpty() && !cleaned.equals("Shazam", ignoreCase = true)) {
                        title = cleaned
                    }
                }
            }
        }

        if (title.isEmpty() && !slug.isNullOrBlank()) {
            title = slug.replace('-', ' ').replace('_', ' ').trim()
        }

        if (title.isEmpty()) return null
        return ShazamParsedMeta(title = title, artist = artist, verifiedAppleId = verifiedAppleId)
    }

    /**
     * Fetches the Deezer web page and extracts `window.__DZR_APP_STATE__.DATA` as a fallback
     * when `api.deezer.com` is unavailable or returns HTTP 403.
     */
    private suspend fun fetchDeezerWebDataObject(url: String): JsonObject? {
        return try {
            val resp = client.get(url) {
                header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                header("Accept-Language", "en-US,en;q=0.9")
            }
            if (!resp.status.isSuccess()) return null
            val html = resp.bodyAsText()
            val markerIdx = html.indexOf("window.__DZR_APP_STATE__")
            if (markerIdx < 0) return null
            val jsonStart = html.indexOf('{', markerIdx)
            if (jsonStart < 0) return null

            var depth = 0
            var inString = false
            var escaped = false
            var jsonEnd = -1
            for (i in jsonStart until html.length) {
                val ch = html[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (ch == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (ch == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) {
                            jsonEnd = i
                            break
                        }
                    }
                }
            }
            if (jsonEnd <= jsonStart) return null
            val stateObj = json.parseToJsonElement(html.substring(jsonStart, jsonEnd + 1)).jsonObject
            stateObj["DATA"]?.jsonObject
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            null
        }
    }
}
