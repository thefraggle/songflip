package de.goork.songflip.core.util

import de.goork.songflip.core.model.MusicEntityType
import de.goork.songflip.core.model.MusicPlatform
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter

object UrlUtils {

    private val urlRegex = Regex("(https?://[^\\s<>'\"]+)")

    fun extractCleanUrl(rawInput: String): String? {
        val match = urlRegex.find(rawInput)
        var extracted = match?.value ?: if (rawInput.startsWith("http://") || rawInput.startsWith("https://")) {
            rawInput.trim()
        } else {
            null
        }

        if (extracted != null) {
            extracted = extracted.trimEnd('.', ',', '!', '?', ';', ':', '>', ']', '"', '\'', '»', '”', '“')
            val openCount = extracted.count { it == '(' }
            val closeCount = extracted.count { it == ')' }
            if (closeCount > openCount && extracted.endsWith(")")) {
                extracted = extracted.substring(0, extracted.length - (closeCount - openCount))
            }
        }

        return if (extracted != null) normalizeUrl(extracted) else null
    }

    /**
     * Unwraps known social redirect wrappers (YouTube comment redirects, Facebook/Instagram shims)
     * so normalization and platform detection inspect the real target music URL.
     */
    fun unwrapSocialRedirectUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return trimmed
        return try {
            val parsed = Url(trimmed)
            val host = parsed.host.trim().lowercase()
            val path = parsed.encodedPath.trim().lowercase()
            val candidate: String? = when {
                isHostOrSubdomain(host, "youtube.com") && path == "/redirect" -> parsed.parameters["q"]
                (host == "l.facebook.com" || host == "lm.facebook.com") && path == "/l.php" -> parsed.parameters["u"]
                host == "l.instagram.com" -> parsed.parameters["u"]
                host.endsWith(".app.goo.gl") || host.endsWith(".page.link") -> parsed.parameters["link"]
                host.endsWith(".app.link") || host == "spotify.link" -> unwrapBranchParameters(parsed)
                else -> null
            }?.trim()
            if (candidate != null && (candidate.startsWith("https://", ignoreCase = true) || candidate.startsWith("http://", ignoreCase = true))) {
                candidate
            } else {
                trimmed
            }
        } catch (_: Throwable) {
            trimmed
        }
    }

    private fun isAppStoreHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "play.google.com" ||
            h == "apps.apple.com" ||
            h == "itunes.apple.com" ||
            h == "microsoft.com" ||
            h.endsWith(".microsoft.com")
    }

    private fun unwrapBranchParameters(parsed: Url, depth: Int = 0): String? {
        val keys = listOf("\$full_url", "\$canonical_url", "\$desktop_url", "\$fallback_url", "\$android_url", "\$ios_url", "link")
        for (key in keys) {
            val raw = parsed.parameters[key]?.trim() ?: continue
            if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
                val targetHost = extractDomain(raw)
                if (targetHost == "unknown" || isAppStoreHost(targetHost)) continue
                if (targetHost.endsWith(".app.link") && depth < 1) {
                    val nested = try { unwrapBranchParameters(Url(raw), depth + 1) } catch (_: Throwable) { null }
                    if (nested != null) return nested
                    continue
                }
                return raw
            }
        }
        val deeplinkPath = parsed.parameters["\$deeplink_path"]?.trim()
        if (!deeplinkPath.isNullOrBlank()) {
            val mapped = mapSpotifyDeeplinkPath(deeplinkPath)
            if (mapped != null) return mapped
        }
        return null
    }

    private fun mapSpotifyDeeplinkPath(rawPath: String): String? {
        val clean = rawPath.trim()
        val uriMatch = Regex("""^spotify:(track|album|artist|playlist|show|episode|prerelease):([a-zA-Z0-9]+)$""", RegexOption.IGNORE_CASE).find(clean)
        if (uriMatch != null) {
            val type = uriMatch.groupValues[1].lowercase()
            val id = uriMatch.groupValues[2]
            return "https://open.spotify.com/$type/$id"
        }
        val pathMatch = Regex("""(?:^|/)?(track|album|artist|playlist|show|episode|prerelease)/([a-zA-Z0-9]+)(?:[/?#]|$)""", RegexOption.IGNORE_CASE).find(clean)
        if (pathMatch != null) {
            val type = pathMatch.groupValues[1].lowercase()
            val id = pathMatch.groupValues[2]
            return "https://open.spotify.com/$type/$id"
        }
        return null
    }

    private val branchEmbeddedParamRegex = Regex(
        """(?:%24|\$|%2524)(?:full_url|canonical_url|desktop_url|fallback_url)(?:=|%3D|%253D)([^&"'\s;<>]+)""",
        RegexOption.IGNORE_CASE
    )

    internal fun extractEmbeddedBranchTarget(raw: String): String? {
        if (raw.isBlank()) return null
        for (match in branchEmbeddedParamRegex.findAll(raw)) {
            var candidate = match.groupValues[1].trim()
            repeat(2) {
                if (candidate.contains("%")) {
                    candidate = candidate.decodeUrl()
                }
            }
            if (!candidate.startsWith("https://", ignoreCase = true) && !candidate.startsWith("http://", ignoreCase = true)) {
                continue
            }
            val host = extractDomain(candidate)
            if (host == "unknown" || isAppStoreHost(host) || isShortLinkDomain(candidate)) continue
            if (isSafeTargetUrl(candidate)) {
                return candidate
            }
        }
        return null
    }

    /**
     * Cleans tracking parameters, context query parameters, and regional prefixes
     * from streaming URLs across all supported platforms to guarantee maximum cache hit rates
     * and clean provider queries.
     */
    fun normalizeUrl(url: String): String {
        var clean = unwrapSocialRedirectUrl(url)
        if (clean.isBlank()) return clean

        // 1. Spotify: open.spotify.com/track/{id} or /intl-*/track/{id}
        val spotifyTrackMatch = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/track/([a-zA-Z0-9_-]+)").find(clean)
        if (spotifyTrackMatch != null) {
            val id = spotifyTrackMatch.groupValues[1]
            return "https://open.spotify.com/track/$id"
        }
        val spotifyAlbumMatch = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/album/([a-zA-Z0-9_-]+)").find(clean)
        if (spotifyAlbumMatch != null) {
            val id = spotifyAlbumMatch.groupValues[1]
            return "https://open.spotify.com/album/$id"
        }
        val spotifyArtistMatch = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/artist/([a-zA-Z0-9_-]+)").find(clean)
        if (spotifyArtistMatch != null) {
            val id = spotifyArtistMatch.groupValues[1]
            return "https://open.spotify.com/artist/$id"
        }
        val spotifyPlaylistMatch = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/playlist/([a-zA-Z0-9_-]+)").find(clean)
        if (spotifyPlaylistMatch != null) {
            val id = spotifyPlaylistMatch.groupValues[1]
            return "https://open.spotify.com/playlist/$id"
        }
        val spotifyPrereleaseMatch = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/prerelease/([a-zA-Z0-9_-]+)").find(clean)
        if (spotifyPrereleaseMatch != null) {
            val id = spotifyPrereleaseMatch.groupValues[1]
            return "https://open.spotify.com/prerelease/$id"
        }

        val host = extractDomain(clean)

        // 2. Apple Music: Preserve base URL + exact track id parameter (?i=...)
        val appleTrackId = extractAppleMusicTrackId(clean)
        if (appleTrackId != null) {
            val base = clean.substringBefore("?")
            return "$base?i=$appleTrackId"
        } else if (isHostOrSubdomain(host, "apple.com", "music.apple.com") && (clean.contains("/album/") || clean.contains("/song/"))) {
            clean = clean.substringBefore("?")
        }

        // 3. Deezer: deezer.com/track/{id}, album/{id}, artist/{id}, or link.deezer.com smartlinks
        if (clean.contains("deezer.com")) {
            val encodedMatch = Regex("""deezer\.com(?:%2F[a-zA-Z-]+)?%2F(track|album|artist|playlist)%2F(\d+)""", RegexOption.IGNORE_CASE).find(clean)
            if (encodedMatch != null) {
                val type = encodedMatch.groupValues[1].lowercase()
                val id = encodedMatch.groupValues[2]
                return "https://www.deezer.com/$type/$id"
            }
            val deezerMatch = Regex("""deezer\.com(?:/[a-zA-Z-]+)?/(track|album|artist|playlist)/(\d+)""", RegexOption.IGNORE_CASE).find(clean)
            if (deezerMatch != null) {
                val type = deezerMatch.groupValues[1].lowercase()
                val id = deezerMatch.groupValues[2]
                return "https://www.deezer.com/$type/$id"
            }
        }

        // 4. YouTube & YouTube Music: watch?v={id}, youtu.be/{id}, or /shorts/{id}
        if (host == "youtu.be") {
            val id = clean.substringAfter("youtu.be/").substringBefore("/").substringBefore("?").trim()
            if (id.isNotEmpty()) {
                return "https://youtu.be/$id"
            }
        }
        if (isHostOrSubdomain(host, "youtube.com") && clean.contains("/shorts/")) {
            val id = clean.substringAfter("/shorts/").substringBefore("/").substringBefore("?").trim()
            if (id.isNotEmpty()) {
                return "https://www.youtube.com/watch?v=$id"
            }
        }
        if (isHostOrSubdomain(host, "youtube.com") && clean.contains("watch") && clean.contains("v=")) {
            val isYtMusic = host == "music.youtube.com"
            val schemeHost = if (isYtMusic) "https://music.youtube.com" else "https://www.youtube.com"
            val id = clean.substringAfter("v=").substringBefore("&").substringBefore("?").trim()
            if (id.isNotEmpty()) {
                return "$schemeHost/watch?v=$id"
            }
        }

        // 5. Amazon Music: preserve trackAsin if present, otherwise strip tracking
        if ((host.startsWith("music.amazon.") || host.contains(".amazon.")) && clean.contains("trackAsin=")) {
            val base = clean.substringBefore("?")
            val asin = clean.substringAfter("trackAsin=").substringBefore("&").substringBefore("?").trim()
            if (asin.isNotEmpty()) {
                return "$base?trackAsin=$asin"
            }
        } else if (host.startsWith("music.amazon.") || host.contains(".amazon.")) {
            clean = clean.substringBefore("?")
        }

        // 6. Tidal: track/{id} or album/{id}
        val tidalMatch = Regex("(?:(?:www\\.|listen\\.)?tidal\\.com)/(?:browse/)?(track|album)/([0-9a-zA-Z-]+)").find(clean)
        if (tidalMatch != null) {
            val type = tidalMatch.groupValues[1]
            val id = tidalMatch.groupValues[2]
            return "https://tidal.com/browse/$type/$id"
        }

        // 6b. Shazam: shazam.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?track/{id} or song/{id}/{slug}
        if (isHostOrSubdomain(host, "shazam.com")) {
            val shazamTrackMatch = Regex("shazam\\.com(?:/[a-z]{2}(?:-[a-z]{2})?)?/track/([0-9]+)", RegexOption.IGNORE_CASE).find(clean)
            if (shazamTrackMatch != null) {
                return "https://www.shazam.com/track/${shazamTrackMatch.groupValues[1]}"
            }
            val shazamSongMatch = Regex("shazam\\.com(?:/[a-z]{2}(?:-[a-z]{2})?)?/song/([0-9]+)(?:/([a-zA-Z0-9_-]+))?", RegexOption.IGNORE_CASE).find(clean)
            if (shazamSongMatch != null) {
                val id = shazamSongMatch.groupValues[1]
                val slug = shazamSongMatch.groupValues[2]
                return if (slug.isNotEmpty()) "https://www.shazam.com/song/$id/$slug" else "https://www.shazam.com/song/$id"
            }
        }

        // 7. SoundCloud: soundcloud.com/{artist}/{track} or soundcloud.com/{artist}/sets/{set-slug}
        val soundCloudMatch = Regex("(?:https?://)?(?:www\\.|m\\.)?soundcloud\\.com/([a-zA-Z0-9_-]+)/(sets/[a-zA-Z0-9_-]+|[a-zA-Z0-9_-]+)").find(clean)
        if (soundCloudMatch != null &&
            !host.equals("on.soundcloud.com", ignoreCase = true) &&
            soundCloudMatch.groupValues[1].lowercase() !in listOf("search", "discover", "upload", "you", "stream", "settings")
        ) {
            val user = soundCloudMatch.groupValues[1]
            val pathOrTrack = soundCloudMatch.groupValues[2]
            return "https://soundcloud.com/$user/$pathOrTrack"
        }

        // 8. Bandcamp: {subdomain}.bandcamp.com/(track|album)/{slug}
        val bandcampMatch = Regex("(?:https?://)?([a-zA-Z0-9_-]+)\\.bandcamp\\.com/(track|album)/([a-zA-Z0-9_-]+)").find(clean)
        if (bandcampMatch != null) {
            val subdomain = bandcampMatch.groupValues[1]
            val type = bandcampMatch.groupValues[2]
            val slug = bandcampMatch.groupValues[3]
            return "https://$subdomain.bandcamp.com/$type/$slug"
        }

        // 9. Beatport: beatport.com/(?:[a-z]{2}/)?(track|release)/{slug}/{id}
        val beatportMatch = Regex("(?:https?://)?(?:www\\.)?beatport\\.com(?:/[a-z]{2})?/(track|release)/([a-zA-Z0-9_-]+)/(\\d+)").find(clean)
        if (beatportMatch != null) {
            val type = beatportMatch.groupValues[1]
            val slug = beatportMatch.groupValues[2]
            val id = beatportMatch.groupValues[3]
            return "https://www.beatport.com/$type/$slug/$id"
        }

        // 10. Qobuz: (open|play|www).qobuz.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?(track|album|artist|interpreter|playlist)/([a-zA-Z0-9_-]+/)?(\\d+) or ?track=
        extractQobuzTrackIdParam(clean)?.let { return "https://open.qobuz.com/track/$it" }
        val qobuzMatch = Regex("(?:https?://)?(?:open|play|www)\\.qobuz\\.com(?:/[a-z]{2}(?:-[a-z]{2})?)?/(track|album|artist|interpreter|playlist)/(?:[a-zA-Z0-9_-]+/)?([0-9a-zA-Z]+)").find(clean)
        if (qobuzMatch != null) {
            val rawType = qobuzMatch.groupValues[1].lowercase()
            val type = if (rawType == "interpreter") "artist" else rawType
            val id = qobuzMatch.groupValues[2]
            return "https://open.qobuz.com/$type/$id"
        }

        // 11. Audiomack: audiomack.com/{artist}/(song|album|playlist)/{slug}
        val audiomackMatch = Regex("(?:https?://)?(?:www\\.)?audiomack\\.com/([a-zA-Z0-9_-]+)/(song|album|playlist)/([a-zA-Z0-9_-]+)").find(clean)
        if (audiomackMatch != null) {
            val artist = audiomackMatch.groupValues[1]
            val type = audiomackMatch.groupValues[2].lowercase()
            val slug = audiomackMatch.groupValues[3]
            return "https://audiomack.com/$artist/$type/$slug"
        }

        // 12. Idagio: (app|www).idagio.com/(?:[a-z]{2}/)?(recordings|albums|tracks|profiles|playlists)/{id}
        val idagioMatch = Regex("(?:https?://)?(?:(?:app|www)\\.)?idagio\\.com(?:/[a-z]{2})?/(recordings|albums|tracks|profiles|playlists)/([a-zA-Z0-9_-]+)").find(clean)
        if (idagioMatch != null) {
            val type = idagioMatch.groupValues[1].lowercase()
            val id = idagioMatch.groupValues[2]
            return "https://app.idagio.com/$type/$id"
        }

        // 13. Anghami: (play|www)?\.anghami\.com/(song|album|playlist|artist)/{id}
        val anghamiMatch = Regex("(?:https?://)?(?:(?:play|www)\\.)?anghami\\.com/(song|album|playlist|artist)/([0-9a-zA-Z_-]+)").find(clean)
        if (anghamiMatch != null) {
            val type = anghamiMatch.groupValues[1].lowercase()
            val id = anghamiMatch.groupValues[2]
            return "https://play.anghami.com/$type/$id"
        }

        // 11. Generic Query Parameter Stripping (si, context, rowId, utm_*, ad-tracking)
        if (clean.contains("?")) {
            // Collapse accidental double/triple question marks e.g. "playlist/123??si=..." (#148)
            clean = clean.replace(Regex("\\?+"), "?")
            val base = clean.substringBefore("?")
            val query = clean.substringAfter("?")
            val trackingKeys = setOf(
                "si", "context", "rowid", "feature", "src", "ref", "ref_", "tag",
                "utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term",
                "gclid", "fbclid", "igshid", "msclkid", "uo", "at", "ct", "app", "ls", "pi"
            )
            val keptParams = query.split("&").filter { param ->
                val key = param.substringBefore("=").lowercase().trimStart('?')
                key.isNotBlank() && key !in trackingKeys
            }
            clean = if (keptParams.isEmpty()) base else "$base?${keptParams.joinToString("&")}"
        }

        return clean
    }

    /**
     * Cleans music video noise from YouTube/Vevo/social titles (e.g. "[Official Music Video]", "(Lyrics)", "[4K 60FPS]")
     * while context-sensitively preserving genuine musical attributes (e.g. "(XYZ Remix)", "(Live at Wembley)").
     */
    fun cleanVideoTitle(rawTitle: String): String {
        var cleaned = rawTitle.trim()
        if (cleaned.isBlank()) return cleaned

        // 1. Strip bracketed/parenthesized video metadata noise
        val videoTagsRegex = Regex(
            """(?i)\s*[\[(]\s*(?:official\s+(?:music\s+)?video|official\s+(?:audio|visualizer|lyric(?:s)?\s+video|hd\s+video)|music\s+video|lyric(?:s)?\s+video|lyrics|official\s+lyrics?|visualizer|audio|clip\s+officiel|vid[eé]o\s+officielle?|video\s+oficial|videoclip|lyric\s+clip|4k(?:\s*60fps)?|hd|hq|ultra\s+hd|prod(?:\.|\s+by)[^\])]+)\s*[\])]"""
        )
        cleaned = cleaned.replace(videoTagsRegex, " ")

        // 2. Strip trailing video descriptors with dash/pipe (e.g. "Song Name - Official Video")
        val trailingVideoRegex = Regex(
            """(?i)\s*[-–—|]\s*(?:official\s+(?:music\s+)?video|official\s+audio|clip\s+officiel|video\s+oficial|lyric(?:s)?\s+video|visualizer)$"""
        )
        cleaned = cleaned.replace(trailingVideoRegex, "")

        // 3. Strip leading track numbering or channel prefixes if separated by dash (e.g. "01. Artist - Title")
        cleaned = cleaned.replace(Regex("""^\d{1,3}[\.\-\)]\s*"""), "")

        // 4. Normalize multiple spaces
        cleaned = cleaned.replace(Regex("""\s{2,}"""), " ").trim()

        return if (cleaned.isNotBlank()) cleaned else rawTitle.trim()
    }

    /**
     * Cleans metadata noise from search queries (e.g. "- 2011 Remaster", "(Radio Edit)", "[Live]")
     * to dramatically improve direct API search matching rates across Apple Music, Deezer, and YouTube Music.
     */
    fun cleanSearchQuery(query: String): String {
        var cleaned = cleanVideoTitle(query)
        if (cleaned.isBlank()) return cleaned

        // Strip remastered suffixes
        cleaned = cleaned.replace(Regex("(?i)\\s*-\\s*\\d{4}\\s+remaster(?:ed)?"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*[\\(\\[]\\s*\\d{4}\\s+remaster(?:ed)?\\s*[\\)\\]]"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*[\\(\\[]\\s*remaster(?:ed)?(?:\\s+\\d{4})?\\s*[\\)\\]]"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*-\\s*remaster(?:ed)?"), "")

        // Strip edit and version suffixes
        cleaned = cleaned.replace(Regex("(?i)\\s*[\\(\\[]\\s*(?:radio|single|album|extended|club)\\s+edit\\s*[\\)\\]]"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*-\\s*(?:radio|single|album|extended|club)\\s+edit"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*[\\(\\[]\\s*(?:radio|single|album)\\s+version\\s*[\\)\\]]"), "")

        // Strip live concert suffixes
        cleaned = cleaned.replace(Regex("(?i)\\s*[\\(\\[]\\s*live(?:\\s+at[^)\\]]+)?\\s*[\\)\\]]"), "")
        cleaned = cleaned.replace(Regex("(?i)\\s*-\\s*live(?:\\s+at[^-]+)?"), "")

        // Strip YouTube Topic Channel suffix
        cleaned = cleaned.replace(Regex("(?i)\\s*[-–—]\\s*topic$"), "")

        // Replace disruptive punctuation & symbols with spaces (e.g. +, &, #, |, :, quotes)
        cleaned = cleaned.replace(Regex("""[+&/\\|•~^*#:_"'`]"""), " ")

        // Remove emojis, variation selectors, and miscellaneous decorative symbols
        cleaned = cleaned.replace(Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF\u2600-\u27BF\uFE00-\uFE0F]"""), " ")

        // Clean extra internal spaces
        cleaned = cleaned.replace(Regex("\\s{2,}"), " ").trim()

        return if (cleaned.isNotBlank()) cleaned else query.trim()
    }

    fun isShortLinkDomain(url: String): Boolean {
        val host = extractDomain(url)
        return isHostOrSubdomain(
            host,
            "spotify.link",
            "spotify.app.link",
            "spotify-alternate.app.link",
            "spoti.fi",
            "deezer.page.link",
            "dzr.page.link",
            "link.deezer.com",
            "tidal.link",
            "youtu.be",
            "on.soundcloud.com",
            "soundcloud.app.goo.gl",
            "t.co",
            "bit.ly",
            "amzn.to",
            "amzn.eu",
            "amzn.asia",
            "a.co",
            "apple.co",
            "shazam.com",
            "song.link",
            "album.link",
            "pods.link",
            "artist.link",
            "odesli.co",
            "lnk.to",
            "ffm.to",
            "orcd.co",
            "bfan.link",
            "hyperfollow.com"
        ) || isDistroKidHyperfollowUrl(url)
    }

    private fun isDistroKidHyperfollowUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isBlank()) return false
        val host = extractDomain(clean)
        if (!isHostOrSubdomain(host, "distrokid.com")) return false
        val withoutScheme = clean.substringAfter("://", clean)
        val path = "/" + withoutScheme.substringAfter("/", "").lowercase()
        return path.startsWith("/hyperfollow/")
    }

    fun isSmartLinkAggregatorUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isBlank()) return false
        val host = extractDomain(clean)
        return isHostOrSubdomain(
            host,
            "song.link",
            "album.link",
            "pods.link",
            "artist.link",
            "odesli.co",
            "lnk.to",
            "ffm.to",
            "orcd.co",
            "bfan.link",
            "hyperfollow.com"
        ) || isDistroKidHyperfollowUrl(clean)
    }

    fun unwrapAggregatorDirectUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        return try {
            val parsed = Url(trimmed)
            val host = parsed.host.trim().lowercase()
            if (host != "song.link" && host != "album.link" && host != "odesli.co") {
                return null
            }
            val rawPath = parsed.encodedPath.trimStart('/')
            if (rawPath.isBlank()) return null
            if (rawPath.startsWith("https://", ignoreCase = true) || rawPath.startsWith("http://", ignoreCase = true)) {
                val query = parsed.encodedQuery
                val embedded = if (query.isNotEmpty()) "$rawPath?$query" else rawPath
                return if (!isSmartLinkAggregatorUrl(embedded)) embedded else null
            }
            val isAlbumHost = host == "album.link"
            val match = Regex("""^(s|i|d|y)/([A-Za-z0-9_-]+)$""", RegexOption.IGNORE_CASE).find(rawPath) ?: return null
            val prefix = match.groupValues[1].lowercase()
            val id = match.groupValues[2]
            when (prefix) {
                "s" -> "https://open.spotify.com/${if (isAlbumHost) "album" else "track"}/$id"
                "i" -> if (id.all { it.isDigit() }) "https://music.apple.com/${if (isAlbumHost) "album" else "song"}/$id" else null
                "d" -> if (id.all { it.isDigit() }) "https://www.deezer.com/${if (isAlbumHost) "album" else "track"}/$id" else null
                "y" -> if (!isAlbumHost) "https://music.youtube.com/watch?v=$id" else null
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private val albumPathRegex = Regex("""(?:/album/|/albums/|album\.link/|\.bandcamp\.com/album/)""", RegexOption.IGNORE_CASE)

    fun isAlbumUrl(url: String): Boolean {
        if (hasAppleMusicTrackId(url)) return false
        if (extractQobuzTrackIdParam(url) != null) return false
        if (url.contains("trackAsin=")) return false
        if (url.contains("/track/")) return false
        if (url.contains("/song/")) return false
        parseLastFmUrl(url)?.let { return it.isAlbum }
        val fullLower = url.lowercase()
        if (fullLower.contains("youtube.com") && !fullLower.contains("watch?v=") && !fullLower.contains("youtu.be/")) {
            if (fullLower.contains("/browse/mpreb_") || fullLower.contains("list=olak5uy_")) {
                return true
            }
        }
        val clean = url.substringBefore("?")
        val lower = clean.lowercase()
        if (lower.contains("beatport.com") && lower.contains("/release/")) return true
        return albumPathRegex.containsMatchIn(clean) || clean.endsWith("/album") || clean.endsWith("/albums")
    }

    fun isPlaylistUrl(url: String): Boolean {
        if (hasAppleMusicTrackId(url) || extractQobuzTrackIdParam(url) != null || url.contains("trackAsin=") || url.contains("/track/") || url.contains("/song/")) return false
        val clean = unwrapSocialRedirectUrl(url).lowercase()
        // YouTube URLs with watch?v= or youtu.be/ are individual songs, even if they have a &list= parameter
        if (clean.contains("watch?v=") || clean.contains("youtu.be/")) return false
        // YouTube Music OLAK5uy_ playlists and MPREb_ browse IDs represent official albums, not user playlists (#136)
        if (clean.contains("youtube.com") && (clean.contains("list=olak5uy_") || clean.contains("/browse/mpreb_"))) return false

        val host = extractDomain(clean)
        val path = clean.substringAfter(host, "")

        return (isHostOrSubdomain(host, "spotify.com") && (path.contains("/playlist/") || path.contains("/playlists/"))) ||
                (isHostOrSubdomain(host, "apple.com") && (path.contains("/playlist/") || path.contains("/playlists/"))) ||
                (isHostOrSubdomain(host, "youtube.com") && (path.contains("/playlist") || path.contains("list="))) ||
                (isHostOrSubdomain(host, "deezer.com", "link.deezer.com") && (path.contains("/playlist/") || path.contains("/playlists/") || path.contains("%2fplaylist%2f") || path.contains("%2fplaylists%2f"))) ||
                (isHostOrSubdomain(host, "tidal.com") && (path.contains("/playlist/") || path.contains("/playlists/"))) ||
                (isHostOrSubdomain(host, "qobuz.com") && (path.contains("/playlist/") || path.contains("/playlists/"))) ||
                (isHostOrSubdomain(host, "soundcloud.com") && (path.contains("/sets/") || path.contains("/playlists/"))) ||
                (isAmazonHost(host) && path.contains("/playlists/")) ||
                clean.startsWith("spotify:playlist:")
    }

    fun isPodcastUrl(url: String): Boolean {
        val clean = url.lowercase()
        val host = extractDomain(clean)
        val path = clean.substringAfter(host, "")

        return isHostOrSubdomain(host, "podcasts.apple.com", "podcasts.google.com", "pocketcasts.com", "pca.st", "castbox.fm", "overcast.fm") ||
                ((isHostOrSubdomain(host, "spotify.com", "deezer.com", "tidal.com", "youtube.com", "apple.com") || isAmazonHost(host)) &&
                        (path.contains("/show/") || path.contains("/shows/") || path.contains("/episode/") || path.contains("/episodes/") || path.contains("/podcast/") || path.contains("/podcasts/"))) ||
                clean.startsWith("spotify:episode:") ||
                clean.startsWith("spotify:show:")
    }

    fun isAudiobookUrl(url: String): Boolean {
        val clean = url.lowercase()
        if (clean.startsWith("spotify:audiobook:")) return true
        val host = extractDomain(clean)
        val path = clean.substringAfter(host, "")
        return isHostOrSubdomain(
            host,
            "books.apple.com",
            "audiobooks.apple.com",
            "audible.com",
            "audible.de",
            "audible.co.uk",
            "audible.fr",
            "audible.it",
            "audible.es",
            "audible.ca",
            "audible.in",
            "audible.com.au"
        ) || (
            (isHostOrSubdomain(host, "spotify.com", "apple.com", "storytel.com", "bookbeat.com") || isAmazonHost(host)) &&
                (path.contains("/audiobook/") || path.contains("/audiobooks/"))
            )
    }

    fun isPodcastOrAudiobookUrl(url: String): Boolean {
        return isPodcastUrl(url) || isAudiobookUrl(url)
    }

    fun isSocialOrSessionUrl(url: String): Boolean {
        val clean = url.lowercase()
        return clean.contains("spotify.com/blend/") ||
                clean.startsWith("spotify:blend:") ||
                clean.contains("spotify.com/jam/") ||
                clean.startsWith("spotify:jam:") ||
                clean.contains("spotify.com/live/") ||
                clean.startsWith("spotify:live:") ||
                clean.contains("spotify.com/user/") ||
                clean.startsWith("spotify:user:") ||
                clean.contains("spotify.com/collection")
    }

    private val spotifyIntlPrefixRegex = Regex("""^/intl-[a-z0-9-]+(?=/|$)""", RegexOption.IGNORE_CASE)
    private val spotifyNonEntityPathRegex = Regex(
        """^/(?:wrapped|home|download|downloads|concerts?|genres?|sections?|account|preferences|settings|notifications|content-feed|login|signup|premium|plans|legal|privacy|about)(?:/|$)""",
        RegexOption.IGNORE_CASE
    )

    fun isNonConvertiblePlatformNavigationUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val host = extractDomain(trimmed)
        if (!isHostOrSubdomain(host, "spotify.com")) return false
        return try {
            val normalizedInput = if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
                "https://$trimmed"
            } else {
                trimmed
            }
            val parsed = Url(normalizedInput)
            var path = parsed.encodedPath.lowercase().trim()
            path = spotifyIntlPrefixRegex.replace(path, "")
            if (path.isEmpty() || path == "/") return true
            if (spotifyNonEntityPathRegex.containsMatchIn(path)) return true
            if ((path == "/search" || path == "/search/") && extractSearchQuery(trimmed) == null) return true
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun isPreReleaseUrl(url: String): Boolean {
        val clean = url.lowercase()
        return clean.contains("spotify.com/prerelease/") ||
                clean.startsWith("spotify:prerelease:")
    }

    fun detectEntityType(url: String): MusicEntityType {
        val clean = url.lowercase()
        return when {
            isPodcastUrl(url) -> MusicEntityType.PODCAST
            isAudiobookUrl(url) -> MusicEntityType.AUDIOBOOK
            isSocialOrSessionUrl(url) -> MusicEntityType.SOCIAL_SESSION
            isPreReleaseUrl(url) -> MusicEntityType.PRE_RELEASE
            isSearchUrl(url) -> MusicEntityType.SEARCH
            isPlaylistUrl(url) -> MusicEntityType.PLAYLIST
            isAlbumUrl(url) -> MusicEntityType.ALBUM
            clean.contains("/artist/") || clean.contains("/artists/") || clean.contains("/channel/") || (isHostOrSubdomain(extractDomain(clean), "qobuz.com") && clean.contains("/interpreter/")) -> MusicEntityType.ARTIST
            clean.contains("/track/") || clean.contains("/song/") || clean.contains("youtu.be/") || clean.contains("watch?v=") || clean.contains("/shorts/") || hasAppleMusicTrackId(clean) || extractQobuzTrackIdParam(clean) != null || clean.contains("trackasin=") -> MusicEntityType.TRACK
            else -> MusicEntityType.UNKNOWN
        }
    }

    private fun extractQobuzTrackIdParam(url: String): String? {
        val host = extractDomain(url)
        if (!isHostOrSubdomain(host, "qobuz.com")) return null
        val match = Regex("""(?:[?&])track=(\d+)""").find(url)
        return match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Extracts Apple Music track ID (?i=...) using strict parameter matching (#L11).
     * Avoids false positives from parameters like ?api=..., ?multi=..., or substring collisions.
     */
    fun extractAppleMusicTrackId(url: String): String? {
        val host = extractDomain(url)
        if (!isHostOrSubdomain(host, "apple.com", "music.apple.com")) return null
        val match = Regex("""(?:[?&])i=(\d+)""").find(url)
        return match?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun hasAppleMusicTrackId(url: String): Boolean {
        return extractAppleMusicTrackId(url) != null
    }

    /**
     * Extracts a decoded track or album title slug from an Apple Music URL
     * (/song/<slug>/<id> or /album/<slug>/<id>) as a fallback when iTunes lookup returns empty.
     */
    fun extractAppleMusicSlug(url: String): String? {
        val host = extractDomain(url)
        if (!isHostOrSubdomain(host, "apple.com", "music.apple.com")) return null
        val clean = url.substringBefore("?").substringBefore("#")
        val match = Regex("""/(?:song|album)/([^/]+)/\d+(?:/|$)""", RegexOption.IGNORE_CASE).find(clean) ?: return null
        val rawSlug = match.groupValues[1].decodeUrl()
            .replace(Regex("[-_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (rawSlug.length < 2 || rawSlug.all { it.isDigit() }) return null
        return rawSlug
    }

    fun extractDomain(url: String): String {
        val clean = url.trim()
        if (clean.isBlank()) return "unknown"
        return try {
            val normalizedUrl = if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
                "https://$clean"
            } else {
                clean
            }
            val parsed = Url(normalizedUrl)
            // Reject URLs containing userinfo (@) to prevent host-spoofing / open-redirect attacks (#213)
            if (parsed.user != null || parsed.password != null) {
                return "unknown"
            }
            val host = parsed.host.trim().lowercase()
            host.ifBlank { "unknown" }
        } catch (_: Throwable) {
            "unknown"
        }
    }

    private val AMAZON_TLDS = setOf(
        "com", "de", "co.uk", "fr", "it", "es", "ca", "co.jp", "in", "com.au", "com.br", "com.mx", "nl", "se", "pl"
    )

    private fun isAmazonHost(host: String): Boolean {
        if (!host.contains("amazon.")) return false
        return AMAZON_TLDS.any { tld ->
            host == "amazon.$tld" || host.endsWith(".amazon.$tld")
        }
    }

    private fun isHostOrSubdomain(host: String, vararg domains: String): Boolean {
        return domains.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    fun detectPlatform(url: String): MusicPlatform? {
        val lower = url.trim().lowercase()
        val host = extractDomain(lower)
        return when {
            isHostOrSubdomain(host, "spotify.com", "spotify.link", "spotify.app.link", "spotify-alternate.app.link", "spoti.fi") || lower.startsWith("spotify:") -> MusicPlatform.SPOTIFY
            isHostOrSubdomain(host, "apple.com", "apple.co", "itun.es") -> MusicPlatform.APPLE_MUSIC
            host == "music.youtube.com" -> MusicPlatform.YOUTUBE_MUSIC
            isHostOrSubdomain(host, "youtube.com", "youtu.be") -> MusicPlatform.YOUTUBE_MUSIC
            isHostOrSubdomain(host, "deezer.com", "deezer.page.link") -> MusicPlatform.DEEZER
            isHostOrSubdomain(host, "tidal.com", "tidal.link") -> MusicPlatform.TIDAL
            isHostOrSubdomain(host, "amzn.to", "amzn.eu", "amzn.asia", "a.co") || isAmazonHost(host) -> MusicPlatform.AMAZON_MUSIC
            isHostOrSubdomain(host, "soundcloud.com", "soundcloud.app.goo.gl") -> MusicPlatform.SOUNDCLOUD
            isHostOrSubdomain(host, "bandcamp.com") -> MusicPlatform.BANDCAMP
            isHostOrSubdomain(host, "qobuz.com") || lower.startsWith("qobuzapp:") || lower.startsWith("qobuz:") -> MusicPlatform.QOBUZ
            isHostOrSubdomain(host, "beatport.com") -> MusicPlatform.BEATPORT
            isHostOrSubdomain(host, "audiomack.com") -> MusicPlatform.AUDIOMACK
            isHostOrSubdomain(host, "idagio.com") -> MusicPlatform.IDAGIO
            isHostOrSubdomain(host, "anghami.com") || lower.startsWith("anghami:") -> MusicPlatform.ANGHAMI
            else -> null
        }
    }

    /**
     * Checks whether a canonical/resolved URL belongs to a supported music/podcast streaming platform,
     * a known music aggregator/discovery service, or a known music shortlink domain (#132).
     * Foreign non-streaming domains (e.g. tiktok.com, instagram.com, musiccloud.io) return false
     * so SongLinkEngine can fast-fail immediately without making an unnecessary upstream API call.
     */
    fun isSupportedMusicOrAggregatorUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isBlank()) return false
        if (detectPlatform(clean) != null) return true
        if (isPodcastOrAudiobookUrl(clean)) return true
        if (isShortLinkDomain(clean)) return true
        if (isSmartLinkAggregatorUrl(clean)) return true
        if (isLastFmUrl(clean)) return true
        val host = extractDomain(clean)
        return isHostOrSubdomain(
            host,
            "song.link",
            "album.link",
            "pods.link",
            "artist.link",
            "odesli.co",
            "shazam.com",
            "last.fm"
        )
    }

    /**
     * Resolves a canonical source platform key for telemetry, preserving aggregator sources
     * like `shazam` and `lastfm` instead of reporting `"unknown"`.
     */
    fun detectTelemetrySourceKey(url: String): String {
        detectPlatform(url)?.key?.let { return it }
        val host = extractDomain(url)
        return when {
            isHostOrSubdomain(host, "shazam.com") -> "shazam"
            isLastFmUrl(url) -> "lastfm"
            isSmartLinkAggregatorUrl(url) -> "smartlink"
            else -> "unknown"
        }
    }

    data class LastFmMetadata(
        val artist: String,
        val title: String,
        val isAlbum: Boolean
    )

    private val LASTFM_PATH_REGEX = Regex(
        """^(?:/[a-z]{2}(?:-[a-z]{2})?)?/music/(?:\+noredirect/)?([^/?#]+)(?:/([^/?#]+))?(?:/([^/?#]+))?""",
        RegexOption.IGNORE_CASE
    )
    private val LASTFM_NON_ALBUM_SEGMENTS = setOf(
        "_", "+tracks", "+albums", "+wiki", "+images", "+similar", "+listeners", "+tags", "+shoutbox", "+events", "+partial"
    )

    fun isLastFmUrl(url: String): Boolean {
        val host = extractDomain(url.trim().lowercase())
        return isHostOrSubdomain(host, "last.fm")
    }

    fun parseLastFmUrl(url: String): LastFmMetadata? {
        val trimmed = url.trim()
        if (!isLastFmUrl(trimmed)) return null
        val host = extractDomain(trimmed.lowercase())
        val withoutScheme = trimmed.substringAfter("://", trimmed)
        val pathStart = withoutScheme.indexOf('/')
        if (pathStart < 0) return null
        val path = withoutScheme.substring(pathStart).substringBefore("?").substringBefore("#")
        val match = LASTFM_PATH_REGEX.find(path) ?: return null
        val artistRaw = match.groupValues[1]
        val secondRaw = match.groupValues[2]
        val thirdRaw = match.groupValues[3]
        if (artistRaw.isBlank() || artistRaw.startsWith("+")) return null

        val artist = artistRaw.decodeUrl().trim()
        if (artist.isBlank()) return null

        // Track URL: /music/{Artist}/_/{Track} or /music/{Artist}/{Album}/{Track}
        val isSecondValidTrackParent = secondRaw == "_" ||
            (secondRaw.isNotBlank() && !secondRaw.startsWith("+") && secondRaw.lowercase() !in LASTFM_NON_ALBUM_SEGMENTS)
        if (
            isSecondValidTrackParent &&
            thirdRaw.isNotBlank() &&
            !thirdRaw.startsWith("+") &&
            thirdRaw.lowercase() !in LASTFM_NON_ALBUM_SEGMENTS
        ) {
            val track = thirdRaw.decodeUrl().trim()
            if (track.isNotBlank()) {
                return LastFmMetadata(artist = artist, title = track, isAlbum = false)
            }
        }

        // Album URL: /music/{Artist}/{Album} (when secondRaw is not a special tab or "_")
        if (secondRaw.isNotBlank() && secondRaw.lowercase() !in LASTFM_NON_ALBUM_SEGMENTS && !secondRaw.startsWith("+")) {
            val album = secondRaw.decodeUrl().trim()
            if (album.isNotBlank()) {
                return LastFmMetadata(artist = artist, title = album, isAlbum = true)
            }
        }

        return null
    }

    /**
     * Identifies known regional or third-party music services that SongFlip does not currently support,
     * so the UI can show a specific "<Service> is not supported yet" message instead of a generic error.
     */
    fun detectUnsupportedKnownMusicService(url: String): String? {
        val host = extractDomain(url.trim().lowercase())
        if (host == "unknown" || host.isBlank()) return null
        return when {
            isHostOrSubdomain(host, "jiosaavn.com", "saavn.com") -> "JioSaavn"
            isHostOrSubdomain(host, "gaana.com") -> "Gaana"
            isHostOrSubdomain(host, "wynk.in") -> "Wynk Music"
            isHostOrSubdomain(host, "hungama.com") -> "Hungama"
            isHostOrSubdomain(host, "yandex.ru", "yandex.com") && url.lowercase().contains("music") -> "Yandex Music"
            isHostOrSubdomain(host, "kkbox.com") -> "KKBOX"
            isHostOrSubdomain(host, "boomplay.com") -> "Boomplay"
            else -> null
        }
    }

    private val ALLOWED_NATIVE_SCHEMES = setOf(
        "spotify",
        "music",
        "musics",
        "youtubemusic",
        "podcast",
        "podcasts",
        "pocketcasts",
        "tidal",
        "deezer",
        "deezer-query",
        "amznmp3",
        "amazonmusic",
        "soundcloud",
        "bandcamp",
        "qobuz",
        "qobuzapp",
        "beatport",
        "audiomack",
        "idagio",
        "anghami",
        "debridmusic",
        "demus",
        "yattee",
        "marvispro",
        "marvis",
        "soor",
        "joitunes"
    )

    /**
     * Strictly validates a target web URL returned from the cache or external ingestion endpoint.
     * Enforces HTTPS/HTTP scheme and ensures the host belongs to a valid streaming service or aggregator (#169).
     */
    fun isSafeTargetUrl(url: String): Boolean {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        // Reject non-HTTPS protocols for safe target URLs (#169, #213)
        if (!lower.startsWith("https://")) return false
        val host = extractDomain(lower)
        if (host == "unknown" || host.isBlank()) return false
        return isSupportedMusicOrAggregatorUrl(trimmed)
    }

    /**
     * Strictly validates a native app URI returned from the cache or external ingestion endpoint.
     * Prevents intent spoofing, arbitrary scheme execution (e.g. javascript:, file:, content:, intent:) (#169).
     */
    fun isSafeNativeAppUri(uri: String): Boolean {
        val trimmed = uri.trim()
        val lower = trimmed.lowercase()
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return isSafeTargetUrl(trimmed)
        }
        val scheme = lower.substringBefore(":", "").trim()
        if (scheme.isBlank() || scheme == lower) return false
        return ALLOWED_NATIVE_SCHEMES.contains(scheme)
    }

    fun isSearchUrl(url: String): Boolean {
        val clean = url.trim().lowercase()
        val host = extractDomain(clean)
        val path = clean.substringAfter(host, "")
        return (isHostOrSubdomain(host, "spotify.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "apple.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "youtube.com") && (path.contains("/search") || path.contains("/results"))) ||
                (isHostOrSubdomain(host, "deezer.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "tidal.com") && path.contains("/search")) ||
                ((host.contains("amazon.") || isHostOrSubdomain(host, "amzn.to")) && path.contains("/search")) ||
                (isHostOrSubdomain(host, "soundcloud.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "bandcamp.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "qobuz.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "beatport.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "audiomack.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "idagio.com") && path.contains("/search")) ||
                (isHostOrSubdomain(host, "anghami.com") && path.contains("/search"))
    }

    fun extractSearchQuery(url: String): String? {
        val clean = url.trim()
        val lower = clean.lowercase()
        val host = extractDomain(lower)

        val rawQuery: String? = when {
            // Spotify: open.spotify.com/search/Farin%20Urlaub%20Kein%20Pardon or /intl-de/search/...
            isHostOrSubdomain(host, "spotify.com") && lower.contains("/search") -> {
                val afterSearch = if (clean.contains("/search/")) {
                    clean.substringAfter("/search/", "")
                } else {
                    clean.substringAfter("/search?", "")
                }
                if (afterSearch.startsWith("q=")) {
                    afterSearch.substringAfter("q=", "").substringBefore("&").substringBefore("?")
                } else {
                    afterSearch.substringBefore("?").substringBefore("&")
                }
            }
            // Apple Music: music.apple.com/de/search?term=Farin%20Urlaub
            isHostOrSubdomain(host, "apple.com") && lower.contains("/search") -> {
                if (clean.contains("term=")) {
                    clean.substringAfter("term=", "").substringBefore("&")
                } else if (clean.contains("q=")) {
                    clean.substringAfter("q=", "").substringBefore("&")
                } else {
                    clean.substringAfter("/search/", "").substringBefore("?").substringBefore("&")
                }
            }
            // YouTube Music: music.youtube.com/search?q=Farin+Urlaub
            host == "music.youtube.com" && lower.contains("/search") -> {
                clean.substringAfter("q=", "").substringBefore("&")
            }
            // YouTube: youtube.com/results?search_query=Farin+Urlaub
            isHostOrSubdomain(host, "youtube.com") && lower.contains("/results") -> {
                clean.substringAfter("search_query=", "").substringBefore("&")
            }
            // Deezer: deezer.com/search/Farin%20Urlaub or deezer.com/de/search/Farin%20Urlaub
            isHostOrSubdomain(host, "deezer.com") && lower.contains("/search") -> {
                val afterSearch = if (clean.contains("/search/")) {
                    clean.substringAfter("/search/", "")
                } else {
                    clean.substringAfter("/search?", "")
                }
                if (afterSearch.startsWith("q=")) {
                    afterSearch.substringAfter("q=", "").substringBefore("&")
                } else {
                    afterSearch.substringBefore("?").substringBefore("&")
                }
            }
            // Tidal: tidal.com/search?q=Farin%20Urlaub or listen.tidal.com/search?q=...
            isHostOrSubdomain(host, "tidal.com") && lower.contains("/search") -> {
                if (clean.contains("q=")) {
                    clean.substringAfter("q=", "").substringBefore("&")
                } else {
                    clean.substringAfter("/search/", "").substringBefore("?").substringBefore("&")
                }
            }
            // Amazon Music: music.amazon.com/search/Farin%20Urlaub or ?k=...
            (host.contains("amazon.") || isHostOrSubdomain(host, "amzn.to")) && lower.contains("/search") -> {
                if (clean.contains("k=")) {
                    clean.substringAfter("k=", "").substringBefore("&")
                } else if (clean.contains("keywords=")) {
                    clean.substringAfter("keywords=", "").substringBefore("&")
                } else {
                    clean.substringAfter("/search/", "").substringBefore("?").substringBefore("&")
                }
            }
            // SoundCloud: soundcloud.com/search?q=...
            isHostOrSubdomain(host, "soundcloud.com") && lower.contains("/search") -> {
                clean.substringAfter("q=", "").substringBefore("&")
            }
            // Bandcamp: bandcamp.com/search?q=...
            isHostOrSubdomain(host, "bandcamp.com") && lower.contains("/search") -> {
                clean.substringAfter("q=", "").substringBefore("&")
            }
            // Qobuz: open.qobuz.com/search/{query} or ?q=...
            isHostOrSubdomain(host, "qobuz.com") && lower.contains("/search") -> {
                if (clean.contains("q=")) {
                    clean.substringAfter("q=").substringBefore("&")
                } else {
                    clean.substringAfter("/search/").substringBefore("?").substringBefore("&")
                }
            }
            // Beatport: beatport.com/search?q={query}
            isHostOrSubdomain(host, "beatport.com") && lower.contains("/search") -> {
                if (clean.contains("q=")) {
                    clean.substringAfter("q=").substringBefore("&")
                } else {
                    clean.substringAfter("/search/").substringBefore("?").substringBefore("&")
                }
            }
            // Audiomack: audiomack.com/search?q={query}
            isHostOrSubdomain(host, "audiomack.com") && lower.contains("/search") -> {
                if (clean.contains("q=")) {
                    clean.substringAfter("q=").substringBefore("&")
                } else {
                    clean.substringAfter("/search/").substringBefore("?").substringBefore("&")
                }
            }
            // Idagio: app.idagio.com/search?q={query}
            isHostOrSubdomain(host, "idagio.com") && lower.contains("/search") -> {
                if (clean.contains("q=")) {
                    clean.substringAfter("q=").substringBefore("&")
                } else {
                    clean.substringAfter("/search/").substringBefore("?").substringBefore("&")
                }
            }
            // Anghami: play.anghami.com/search?query={query} or /search?q={query}
            isHostOrSubdomain(host, "anghami.com") && lower.contains("/search") -> {
                if (clean.contains("query=")) {
                    clean.substringAfter("query=").substringBefore("&")
                } else if (clean.contains("q=")) {
                    clean.substringAfter("q=").substringBefore("&")
                } else {
                    clean.substringAfter("/search/").substringBefore("?").substringBefore("&")
                }
            }
            else -> null
        }

        if (rawQuery.isNullOrBlank()) return null

        return try {
            rawQuery.decodeUrl()
        } catch (_: Exception) {
            rawQuery.replace("+", " ").replace("%20", " ")
        }
    }

    private fun String.decodeUrl(): String {
        return try {
            val bytes = mutableListOf<Byte>()
            var i = 0
            val s = this.replace("+", " ")
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length) {
                    val hex = s.substring(i + 1, i + 3)
                    val byteVal = hex.toIntOrNull(16)
                    if (byteVal != null) {
                        bytes.add(byteVal.toByte())
                        i += 3
                        continue
                    }
                }
                val charBytes = c.toString().encodeToByteArray()
                for (b in charBytes) {
                    bytes.add(b)
                }
                i++
            }
            bytes.toByteArray().decodeToString()
        } catch (_: Throwable) {
            this.replace("+", " ").replace("%20", " ")
        }
    }


    fun normalizeToSongLinkDirectUrl(url: String): String {
        val clean = if (url.contains("?")) url.substringBefore("?") else url

        // Spotify
        if (clean.contains("open.spotify.com/track/")) {
            val id = clean.substringAfter("/track/").substringBefore("/").trim()
            if (id.isNotEmpty()) return "https://song.link/s/$id"
        }
        if (clean.contains("open.spotify.com/album/")) {
            val id = clean.substringAfter("/album/").substringBefore("/").trim()
            if (id.isNotEmpty()) return "https://album.link/s/$id"
        }

        // Apple Music
        val appleTrackId = extractAppleMusicTrackId(url)
        if (appleTrackId != null) {
            return "https://song.link/i/$appleTrackId"
        }
        if (clean.contains("apple.com") && clean.contains("/song/")) {
            val id = clean.substringAfter("/song/").substringAfterLast("/").substringBefore("?").trim()
            if (id.isNotEmpty() && id.all { it.isDigit() }) return "https://song.link/i/$id"
        }
        if (clean.contains("apple.com") && clean.contains("/album/")) {
            val id = clean.substringAfter("/album/").substringAfterLast("/").substringBefore("?").trim()
            if (id.isNotEmpty() && id.all { it.isDigit() }) return "https://album.link/i/$id"
        }

        // Deezer
        if (clean.contains("deezer.com") && clean.contains("/track/")) {
            val id = clean.substringAfter("/track/").substringBefore("/").trim()
            if (id.isNotEmpty()) return "https://song.link/d/$id"
        }
        if (clean.contains("deezer.com") && clean.contains("/album/")) {
            val id = clean.substringAfter("/album/").substringBefore("/").trim()
            if (id.isNotEmpty()) return "https://album.link/d/$id"
        }

        // YouTube
        if (clean.contains("youtu.be/")) {
            val id = clean.substringAfter("youtu.be/").substringBefore("/").substringBefore("?").trim()
            if (id.isNotEmpty()) return "https://song.link/y/$id"
        }
        if (clean.contains("youtube.com/shorts/")) {
            val id = clean.substringAfter("youtube.com/shorts/").substringBefore("/").substringBefore("?").trim()
            if (id.isNotEmpty()) return "https://song.link/y/$id"
        }
        if (url.contains("youtube.com/watch") && url.contains("v=")) {
            val id = url.substringAfter("v=").substringBefore("&").substringBefore("?").trim()
            if (id.isNotEmpty()) return "https://song.link/y/$id"
        }

        val regionalCleaned = url
            .replace(Regex("""music\.amazon\.[a-z.]+"""), "music.amazon.com")
            .replace("geo.music.apple.com", "music.apple.com")

        val isAlbum = (clean.contains("/album/") || clean.contains("/albums/")) && !url.contains("trackAsin=")
        return if (isAlbum) "https://album.link/$regionalCleaned" else "https://song.link/$regionalCleaned"
    }

    fun buildSearchUrl(queryText: String, targetPlatformKey: String): String {
        val clean = cleanSearchQuery(queryText)
        val query = clean.encodeURLParameter()
        return when (targetPlatformKey) {
            "youtubeMusic", "youtubemusic" -> "https://music.youtube.com/search?q=$query"
            "appleMusic", "applemusic" -> "https://music.apple.com/search?term=$query"
            "spotify" -> "https://open.spotify.com/search/$query"
            "tidal" -> "https://listen.tidal.com/search?q=$query"
            "deezer" -> "https://www.deezer.com/search/$query"
            "amazonMusic", "amazonmusic" -> "https://music.amazon.com/search/$query"
            "soundcloud" -> "https://soundcloud.com/search?q=$query"
            "bandcamp" -> "https://bandcamp.com/search?q=$query"
            "qobuz" -> "https://play.qobuz.com/search?q=$query"
            "beatport" -> "https://www.beatport.com/search?q=$query"
            "audiomack" -> "https://audiomack.com/search?q=$query"
            "idagio" -> "https://app.idagio.com/search?q=$query"
            "anghami" -> "https://play.anghami.com/search?query=$query"
            else -> "https://music.youtube.com/search?q=$query"
        }
    }

    fun buildPodcastSearchUrl(queryText: String, targetPlatformKey: String): String {
        val clean = cleanSearchQuery(queryText)
        val query = clean.encodeURLParameter()
        return when (targetPlatformKey) {
            "spotify" -> "https://open.spotify.com/search/$query"
            "appleMusic", "applePodcasts" -> "https://podcasts.apple.com/search?term=$query"
            "youtubeMusic" -> "https://music.youtube.com/search?q=$query"
            "pocketCasts" -> "https://play.pocketcasts.com/podcasts/search?q=$query"
            "amazonMusic" -> "https://music.amazon.com/search/$query"
            "deezer" -> "https://www.deezer.com/search/$query"
            else -> "https://open.spotify.com/search/$query"
        }
    }

    fun toPodcastNativeAppUri(targetPlatformKey: String, queryText: String): String? {
        val clean = cleanSearchQuery(queryText)
        val query = clean.encodeURLParameter()
        return when (targetPlatformKey) {
            "spotify" -> if (query.isNotBlank()) "spotify:search:$query" else "spotify:"
            "appleMusic", "applePodcasts" -> if (query.isNotBlank()) "podcast://podcasts.apple.com/search?term=$query" else "podcast://"
            "pocketCasts" -> if (query.isNotBlank()) "pocketcasts://search?q=$query" else "pocketcasts://"
            "youtubeMusic" -> if (query.isNotBlank()) "https://music.youtube.com/search?q=$query" else null
            else -> null
        }
    }

    fun formatTargetUrl(rawUrl: String, targetPlatformKey: String): String {
        var url = rawUrl
        // Self-healing: fix corrupted double-domain if present from legacy cache
        if (url.contains("music.music.youtube.com")) {
            url = url.replace("music.music.youtube.com", "music.youtube.com")
        }
        if (targetPlatformKey == "youtubeMusic") {
            if (url.contains("music.youtube.com")) return url
            if (url.contains("youtu.be/")) {
                val videoId = url.substringAfter("youtu.be/").substringBefore("?").substringBefore("&")
                if (videoId.isNotEmpty()) {
                    return "https://music.youtube.com/watch?v=$videoId"
                }
            }
            val ytDomainRegex = Regex("^https?://(?:www\\.|m\\.)?youtube\\.com")
            if (ytDomainRegex.containsMatchIn(url)) {
                return url.replaceFirst(ytDomainRegex, "https://music.youtube.com")
            }
        }
        if (targetPlatformKey.substringBefore("_") == "qobuz" && url.contains("www.qobuz.com") && url.contains("/search")) {
            val q = if (url.contains("q=")) url.substringAfter("q=").substringBefore("&").substringBefore("#") else ""
            if (q.isNotEmpty()) {
                return "https://play.qobuz.com/search?q=$q"
            }
        }
        return url
    }

    /**
     * Converts native/specialized player URLs into universal, non-paywalled web URLs
     * when the native target app is missing on the device.
     * E.g. converts music.youtube.com URLs to youtube.com URLs so mobile web users
     * land directly on the playable song rather than the "Music Premium" subscription paywall.
     */
    fun toWebFallbackUrl(rawUrl: String, targetPlatformKey: String): String {
        var url = rawUrl
        if (url.startsWith("musics://", ignoreCase = true)) {
            url = "https://" + url.substring("musics://".length)
        } else if (url.startsWith("music://", ignoreCase = true)) {
            url = "https://" + url.substring("music://".length)
        }
        if (url.contains("music.music.youtube.com")) {
            url = url.replace("music.music.youtube.com", "music.youtube.com")
        }
        val cleanKey = targetPlatformKey.substringBefore("_")
        if (cleanKey == "qobuz") {
            if (url.startsWith("qobuzapp://") || url.startsWith("qobuz://")) {
                val rest = url.substringAfter("://")
                return "https://play.qobuz.com/$rest"
            }
            if ((url.contains("www.qobuz.com") || url.contains("open.qobuz.com")) && url.contains("/search")) {
                val q = if (url.contains("q=")) url.substringAfter("q=").substringBefore("&").substringBefore("#") else ""
                if (q.isNotEmpty()) {
                    return "https://play.qobuz.com/search?q=$q"
                }
            }
            extractQobuzTrackIdParam(url)?.let { return "https://play.qobuz.com/track/$it" }
            val qobuzMatch = Regex("(?:https?://)?(?:open|play|www)\\.qobuz\\.com(?:/[a-z]{2}(?:-[a-z]{2})?)?/(track|album|artist|interpreter|playlist)/(?:[a-zA-Z0-9_-]+/)?([0-9a-zA-Z]+)").find(url.trim().substringBefore("?"))
            if (qobuzMatch != null) {
                val rawType = qobuzMatch.groupValues[1].lowercase()
                val mappedType = if (rawType == "interpreter") "artist" else rawType
                val id = qobuzMatch.groupValues[2]
                return "https://play.qobuz.com/$mappedType/$id"
            }
        }
        if (cleanKey == "youtubeMusic") {
            if (url.startsWith("youtubemusic://")) {
                url = url.replace("youtubemusic://", "https://")
            }
            if (url.startsWith("vnd.youtube.music://")) {
                url = url.replace("vnd.youtube.music://", "https://www.youtube.com/")
            }
            if (url.contains("music.youtube.com/search") && url.contains("q=")) {
                val query = url.substringAfter("q=").substringBefore("&").substringBefore("#")
                return "https://www.youtube.com/results?search_query=$query"
            }
            val musicYtRegex = Regex("^https?://music\\.youtube\\.com")
            if (musicYtRegex.containsMatchIn(url)) {
                return url.replaceFirst(musicYtRegex, "https://www.youtube.com")
            }
        }
        return url
    }

    fun toNativeAppUri(url: String, platformKey: String): String {
        return when (platformKey) {
            "spotify" -> toNativeSpotifyUri(url)
            "deezer" -> toNativeDeezerUri(url)
            "tidal" -> toNativeTidalUri(url)
            "appleMusic" -> toNativeAppleMusicUri(url)
            "youtubeMusic" -> toNativeYouTubeMusicUri(url)
            "amazonMusic" -> toNativeAmazonMusicUri(url)
            "soundcloud" -> toNativeSoundCloudUri(url)
            "bandcamp" -> toNativeBandcampUri(url)
            "qobuz" -> toNativeQobuzUri(url)
            "beatport" -> toNativeBeatportUri(url)
            "audiomack" -> toNativeAudiomackUri(url)
            "idagio" -> toNativeIdagioUri(url)
            "anghami" -> toNativeAnghamiUri(url)
            else -> url
        }
    }

    fun toNativeAudiomackUri(url: String): String {
        return url
    }

    fun toNativeIdagioUri(url: String): String {
        return url
    }

    fun toNativeAnghamiUri(url: String): String {
        if (url.startsWith("anghami://")) return url
        val clean = url.trim().substringBefore("?")
        val match = Regex("(?:https?://)?(?:(?:play|www)\\.)?anghami\\.com/(song|album|playlist|artist)/([0-9a-zA-Z_-]+)").find(clean)
        if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            return "anghami://$type/$id"
        }
        return url
    }

    fun toNativeQobuzUri(url: String): String {
        if (url.startsWith("qobuzapp://")) return url
        if (url.startsWith("qobuz://")) return "qobuzapp://" + url.removePrefix("qobuz://")
        extractQobuzTrackIdParam(url)?.let { return "qobuzapp://track/$it" }
        val clean = url.trim().substringBefore("?")
        val match = Regex("(?:open|play|www)\\.qobuz\\.com(?:/[a-z]{2}(?:-[a-z]{2})?)?/(track|album|artist|interpreter|playlist)/(?:[a-zA-Z0-9_-]+/)?([0-9a-zA-Z]+)").find(clean)
        if (match != null) {
            val rawType = match.groupValues[1].lowercase()
            val type = if (rawType == "interpreter") "artist" else rawType
            val id = match.groupValues[2]
            return "qobuzapp://$type/$id"
        }
        return url
    }

    fun toNativeBeatportUri(url: String): String {
        return url
    }

    fun toNativeSpotifyUri(url: String): String {
        if (url.startsWith("spotify:")) return url
        val clean = url.trim().substringBefore("?")
        val match = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/(track|album|artist|playlist|prerelease)/([a-zA-Z0-9]+)").find(clean)
        if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            return "spotify:$type:$id"
        }
        if (clean.contains("open.spotify.com/search/")) {
            val query = clean.substringAfter("open.spotify.com/search/").substringBefore("?").trim()
            if (query.isNotEmpty()) return "spotify:search:$query"
        }
        return url
    }

    fun toNativeDeezerUri(url: String): String {
        if (url.startsWith("deezer://")) return url
        val clean = url.trim().substringBefore("?")
        if (!clean.contains("deezer.com")) return url
        val match = Regex("deezer\\.com(?:/[a-zA-Z-]+)?/(track|album|artist)/(\\d+)").find(clean)
        return if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            "deezer://www.deezer.com/$type/$id"
        } else {
            url
        }
    }

    fun toNativeTidalUri(url: String): String {
        if (url.startsWith("tidal://")) return url
        val clean = url.trim().substringBefore("?")
        if (!clean.contains("tidal.com")) return url
        val match = Regex("tidal\\.com(?:/[a-zA-Z-]+)?(?:/browse)?/(track|album|artist)/([0-9a-zA-Z-]+)").find(clean)
        return if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            "tidal://$type/$id"
        } else {
            url
        }
    }

    fun toNativeAppleMusicUri(url: String): String {
        if (url.startsWith("music://") || url.startsWith("musics://")) return url
        val clean = url.replace("geo.music.apple.com", "music.apple.com")
        return if (clean.contains("music.apple.com")) {
            clean.replace("https://music.apple.com", "music://music.apple.com")
                 .replace("http://music.apple.com", "music://music.apple.com")
        } else {
            clean
        }
    }

    fun toNativeYouTubeMusicUri(url: String): String {
        if (url.startsWith("youtubemusic://")) return url
        var clean = if (url.contains("music.music.youtube.com")) {
            url.replace("music.music.youtube.com", "music.youtube.com")
        } else url
        val ytRegex = Regex("^https?://(?:www\\.|m\\.)?youtube\\.com")
        if (ytRegex.containsMatchIn(clean)) {
            clean = clean.replaceFirst(ytRegex, "https://music.youtube.com")
        }
        return if (clean.contains("music.youtube.com")) {
            clean.replace("https://music.youtube.com", "youtubemusic://music.youtube.com")
                 .replace("http://music.youtube.com", "youtubemusic://music.youtube.com")
        } else {
            clean
        }
    }

    fun toNativeAmazonMusicUri(url: String): String {
        val trimmed = url.trim()
        // Amazon Music's custom scheme (amznmp3://) does not execute /search/ queries reliably;
        // normalize to https:// before checking isSearchUrl so cached amznmp3://.../search/... URIs self-heal (#306).
        val httpsCandidate = if (trimmed.startsWith("amznmp3://", ignoreCase = true)) {
            "https://" + trimmed.substring("amznmp3://".length)
        } else {
            trimmed
        }
        if (isSearchUrl(httpsCandidate)) {
            return httpsCandidate
        }
        if (trimmed.startsWith("amznmp3://", ignoreCase = true)) return trimmed
        val amazonDomainRegex = Regex("^https?://music\\.amazon\\.[a-z.]+", RegexOption.IGNORE_CASE)
        return if (amazonDomainRegex.containsMatchIn(trimmed)) {
            trimmed.replaceFirst(amazonDomainRegex, "amznmp3://music.amazon.com")
        } else {
            trimmed
        }
    }

    fun toNativeSoundCloudUri(url: String): String {
        val trimmed = url.trim()
        // SoundCloud's native custom scheme (com.soundcloud.android) only accepts numeric IDs (e.g. soundcloud://tracks:725908549).
        // Text slugs and search queries must use HTTPS App Links so the app resolves them instead of showing "Unable to load link" (#299).
        if (Regex("^soundcloud://(?:tracks|sounds|users|playlists)[:/]\\d+$", RegexOption.IGNORE_CASE).matches(trimmed)) {
            return trimmed
        }
        val legacyTrackSlug = Regex("^soundcloud://tracks/([a-zA-Z0-9_-]+)/([a-zA-Z0-9_-]+)", RegexOption.IGNORE_CASE).find(trimmed)
        if (legacyTrackSlug != null) {
            return "https://soundcloud.com/${legacyTrackSlug.groupValues[1]}/${legacyTrackSlug.groupValues[2]}"
        }
        if (trimmed.startsWith("soundcloud://search", ignoreCase = true) && trimmed.contains("q=")) {
            val query = trimmed.substringAfter("q=").substringBefore("&").substringBefore("#").trim()
            if (query.isNotEmpty()) {
                return "https://soundcloud.com/search?q=$query"
            }
        }
        if (trimmed.contains("soundcloud.com/search") && trimmed.contains("q=")) {
            val query = trimmed.substringAfter("q=").substringBefore("&").substringBefore("#").trim()
            if (query.isNotEmpty()) {
                return "https://soundcloud.com/search?q=$query"
            }
        }
        val clean = trimmed.substringBefore("?")
        val match = Regex("(?:https?://)?(?:www\\.|m\\.)?soundcloud\\.com/([a-zA-Z0-9_-]+)/(sets/[a-zA-Z0-9_-]+|[a-zA-Z0-9_-]+)").find(clean)
        return if (match != null && match.groupValues[1].lowercase() !in listOf("search", "discover", "upload", "you", "stream", "settings")) {
            "https://soundcloud.com/${match.groupValues[1]}/${match.groupValues[2]}"
        } else {
            url
        }
    }

    fun toNativeBandcampUri(url: String): String {
        return url
    }

    /**
     * Converts a resolved platform URL into a specialized deep-link URI for alternative third-party
     * music clients across Android and iOS (#139).
     * Returns null when the client only supports specific entity types (e.g. Eclipse single tracks)
     * and the caller should fall back to the official app or web URL.
     */
    fun toAlternativeClientUri(
        url: String,
        platformKey: String,
        clientId: String
    ): String? {
        return toAlternativeClientUri(url, platformKey, clientId, null, null)
    }

    fun toAlternativeClientUri(
        url: String,
        platformKey: String,
        clientId: String,
        title: String?,
        artist: String?
    ): String? {
        val cleanUrl = url.trim()
        val normalizedClient = clientId.trim().lowercase()
        return when (normalizedClient) {
            "com.eclipse.android", "eclipse" -> {
                val noQuery = cleanUrl.substringBefore("?")
                if (noQuery.startsWith("debridmusic://play/tidal/")) return noQuery
                if (noQuery.startsWith("tidal://track/")) {
                    val id = noQuery.substringAfter("tidal://track/").substringBefore("/").trim()
                    if (id.isNotEmpty()) return "debridmusic://play/tidal/$id"
                }
                val match = Regex("tidal\\.com(?:/[a-zA-Z-]+)?(?:/browse)?/track/([0-9a-zA-Z-]+)").find(noQuery)
                if (match != null) {
                    val id = match.groupValues[1]
                    if (id.isNotEmpty()) return "debridmusic://play/tidal/$id"
                }
                null
            }
            "demus" -> {
                val webFallback = toWebFallbackUrl(cleanUrl, "youtubeMusic")
                if (webFallback.startsWith("http://") || webFallback.startsWith("https://")) {
                    "demus://?url=$webFallback"
                } else {
                    null
                }
            }
            "yattee" -> {
                val videoId = when {
                    cleanUrl.contains("watch?v=") -> cleanUrl.substringAfter("watch?v=").substringBefore("&").substringBefore("#").trim()
                    cleanUrl.contains("youtu.be/") -> cleanUrl.substringAfter("youtu.be/").substringBefore("?").substringBefore("&").trim()
                    else -> ""
                }
                if (videoId.isNotEmpty()) {
                    "yattee://watch?v=$videoId"
                } else {
                    null
                }
            }
            "marvispro", "marvis" -> {
                val combinedQuery = listOfNotNull(
                    artist?.trim()?.takeIf { it.isNotEmpty() },
                    title?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" ").ifEmpty {
                    if (cleanUrl.contains("term=")) {
                        extractSearchQuery(cleanUrl)
                            ?: cleanUrl.substringAfter("term=").substringBefore("&").replace("+", " ")
                    } else {
                        val slugMatch = Regex("music\\.apple\\.com/(?:[a-zA-Z-]+/)?(?:album|song|artist)/([^/?#]+)").find(cleanUrl)
                        slugMatch?.groupValues?.get(1)?.replace("-", " ").orEmpty()
                    }
                }
                val cleaned = cleanSearchQuery(combinedQuery)
                if (cleaned.isNotEmpty()) {
                    "marvispro://search?term=${cleaned.encodeURLParameter()}&source=applemusic"
                } else {
                    "marvispro://home"
                }
            }
            "soor" -> "soor://"
            "joitunes" -> {
                val normalizedApple = cleanUrl
                    .replace("geo.music.apple.com", "music.apple.com")
                    .replaceFirst("music://", "https://")
                    .replaceFirst("musics://", "https://")
                if (normalizedApple.contains("music.apple.com")) {
                    normalizedApple
                        .replaceFirst("https://music.apple.com", "joitunes://music.apple.com")
                        .replaceFirst("http://music.apple.com", "joitunes://music.apple.com")
                } else {
                    "joitunes://"
                }
            }
            else -> null
        }
    }

    /**
     * Checks if a URL belongs to SongFlip's own domains (e.g. download.songflip.link, share.songflip.link).
     * Used as a defensive guard to prevent self-referential flips and guide users to share authentic music links.
     */
    fun isSongFlipUrl(url: String): Boolean {
        val host = extractDomain(url)
        if (host == "unknown" || host.isBlank()) return false
        return host == "songflip.link" || host.endsWith(".songflip.link") ||
               host == "songflip.de" || host.endsWith(".songflip.de") ||
               host == "songflip.app" || host.endsWith(".songflip.app") ||
               host == "songflip-web.web.app" ||
               host == "songflip-web.firebaseapp.com"
    }

    private val SONGFLIP_PLAYLIST_ID_REGEX = Regex(
        """^https?://(?:www\.|cache\.)?songflip\.link/(?:file-import|p|playlist)/([a-zA-Z0-9_-]{8,64})/?(?:[?#].*)?$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Extracts the playlist ID if [rawUrl] already points to a SongFlip playlist/file-import share URL.
     */
    fun extractSongFlipPlaylistId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return SONGFLIP_PLAYLIST_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    /**
     * Strips known social/tracking query parameters (`si`, `fbclid`, `igshid`, `feature`, `utm_*`)
     * to match backend `stripPlaylistTrackingParams` canonicalization.
     */
    fun stripPlaylistTrackingParams(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val hashIdx = trimmed.indexOf('#')
        val beforeHash = if (hashIdx >= 0) trimmed.substring(0, hashIdx) else trimmed
        val fragment = if (hashIdx >= 0) trimmed.substring(hashIdx) else ""
        val qIdx = beforeHash.indexOf('?')
        if (qIdx < 0) return trimmed

        val base = beforeHash.substring(0, qIdx)
        val query = beforeHash.substring(qIdx + 1)
        val keptParams = query.split('&').filter { param ->
            if (param.isBlank()) return@filter false
            val key = param.substringBefore('=')
            val lowerKey = key.lowercase()
            key != "si" &&
                key != "fbclid" &&
                key != "igshid" &&
                key != "feature" &&
                !lowerKey.startsWith("utm_")
        }
        return if (keptParams.isEmpty()) {
            "$base$fragment"
        } else {
            "$base?${keptParams.joinToString("&")}$fragment"
        }
    }

    /**
     * Computes the canonical lowercase 16-char SHA-256 playlist share hash matching backend `computePlaylistHash`.
     */
    fun computePlaylistShareHash(rawUrl: String, targetPlatformKey: String, length: Int = 16): String {
        val cleanUrl = stripPlaylistTrackingParams(rawUrl)
        val cleanPlatform = targetPlatformKey.removeSuffix("_playlist").trim()
        val digest = de.goork.songflip.core.engine.oauth.OAuthPkceHelper.sha256Hex(
            "$cleanUrl|$cleanPlatform".lowercase()
        )
        return digest.take(length.coerceIn(8, 64))
    }

    // Swift-friendly overload without default parameter (#KotlinNativeInterop)
    fun computePlaylistShareHash(rawUrl: String, targetPlatformKey: String): String =
        computePlaylistShareHash(rawUrl, targetPlatformKey, 16)

    /**
     * Builds the canonical `https://songflip.link/p/<id>` share URL for playlists,
     * preserving existing SongFlip playlist IDs without double-hashing.
     */
    fun buildPlaylistWebShareUrl(rawUrl: String, targetPlatformKey: String): String {
        val existingId = extractSongFlipPlaylistId(rawUrl)
        val id = existingId ?: computePlaylistShareHash(rawUrl, targetPlatformKey, 16)
        return "https://songflip.link/p/$id"
    }

    /**
     * Validates dedicated OAuth / Apple MusicKit Web-Bridge authorization URLs separately from
     * `isSafeTargetUrl` so `songflip.link` remains excluded from music-link detection (anti-loop).
     */
    fun isSafeOAuthAuthorizeUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val host = extractDomain(trimmed.lowercase())
        if (host.isBlank() || host == "unknown") return false
        val afterScheme = trimmed.substringAfter("://", "")
        val slashIdx = afterScheme.indexOf('/')
        val rawPath = if (slashIdx >= 0) afterScheme.substring(slashIdx) else "/"
        val path = rawPath.substringBefore('?').substringBefore('#').lowercase()
        return (isHostOrSubdomain(host, "songflip.link") && path.startsWith("/auth/")) ||
            host == "login.tidal.com" ||
            host == "auth.tidal.com" ||
            host == "accounts.google.com" ||
            host == "accounts.spotify.com"
    }
}

