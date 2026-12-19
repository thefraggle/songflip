package de.goork.songflip.core.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Parsed song item extracted from a playlist file (.m3u8, .csv, .xml, .json, plain text).
 */
data class ParsedImportTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val isrc: String? = null,
    val originalUrl: String? = null
)

/**
 * Universal parser for playlist files.
 * Supports:
 * 1. M3U / M3U8 (Extended M3U with #EXTINF directives)
 * 2. RFC 4180 CSV with dynamic header resolution (SongFlip, Exportify, Soundiiz, MusConv)
 * 3. Plain-text tracklists ("Artist - Title", "1. Artist - Title")
 */
object PlaylistImportParser {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Parses raw playlist file content based on content or optional file name extension.
     */
    fun parse(content: String, fileNameHint: String? = null): List<ParsedImportTrack> {
        val trimmed = content.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return emptyList()

        val ext = fileNameHint?.substringAfterLast('.', "")?.lowercase() ?: ""

        return when {
            ext == "m3u" || ext == "m3u8" || trimmed.startsWith("#EXTM3U") -> parseM3u(trimmed)
            ext == "xml" || ext == "plist" || isLikelyItunesXml(trimmed) -> parseItunesXml(trimmed)
            ext == "json" || trimmed.startsWith("{") || trimmed.startsWith("[") -> parseSpotifyOrGenericJson(trimmed)
            ext == "csv" || isLikelyCsv(trimmed) -> parseCsv(trimmed)
            else -> parsePlainText(trimmed)
        }
    }

    private fun isLikelyItunesXml(content: String): Boolean {
        return content.contains("<plist") && (content.contains("<key>Tracks</key>") || content.contains("<key>Track ID</key>"))
    }

    /**
     * Parses Apple Music / iTunes Library.xml (plist) exports in pure Kotlin (Kotlin/Native safe).
     * Extracts Tracks dictionary and preserves Playlist Items order when present.
     */
    fun parseItunesXml(content: String): List<ParsedImportTrack> {
        val trackDicts = mutableMapOf<String, ParsedImportTrack>()
        val orderedIds = mutableListOf<String>()

        val tracksSectionStart = content.indexOf("<key>Tracks</key>")
        val playlistsSectionStart = content.indexOf("<key>Playlists</key>")

        val tracksBlock = when {
            tracksSectionStart != -1 && playlistsSectionStart > tracksSectionStart ->
                content.substring(tracksSectionStart, playlistsSectionStart)
            tracksSectionStart != -1 -> content.substring(tracksSectionStart)
            else -> content
        }

        // Split individual track <dict> blocks inside Tracks
        val entryRegex = Regex("""<key>(\d+)</key>\s*<dict>([\s\S]*?)</dict>""")
        for (match in entryRegex.findAll(tracksBlock)) {
            val id = match.groupValues[1].trim()
            val body = match.groupValues[2]
            if (body.contains("<key>Podcast</key><true/>") || body.contains("<key>Has Video</key><true/>")) {
                continue
            }
            val title = extractPlistStringValue(body, "Name").orEmpty()
            if (title.isBlank()) continue
            val artist = extractPlistStringValue(body, "Artist").orEmpty()
            val album = extractPlistStringValue(body, "Album")?.ifBlank { null }
            trackDicts[id] = ParsedImportTrack(title = title, artist = artist, album = album)
        }

        if (playlistsSectionStart != -1) {
            val playlistsBlock = content.substring(playlistsSectionStart)
            val itemsStart = playlistsBlock.indexOf("<key>Playlist Items</key>")
            if (itemsStart != -1) {
                val itemsSub = playlistsBlock.substring(itemsStart)
                val endArray = itemsSub.indexOf("</array>")
                val slice = if (endArray != -1) itemsSub.substring(0, endArray) else itemsSub
                val itemIdRegex = Regex("""<key>Track ID</key>\s*<integer>(\d+)</integer>""")
                for (m in itemIdRegex.findAll(slice)) {
                    orderedIds.add(m.groupValues[1].trim())
                }
            }
        }

        if (orderedIds.isNotEmpty()) {
            val orderedTracks = orderedIds.mapNotNull { trackDicts[it] }
            if (orderedTracks.isNotEmpty()) return orderedTracks
        }
        return trackDicts.values.toList()
    }

    private fun extractPlistStringValue(dictBody: String, key: String): String? {
        val pattern = Regex("""<key>${Regex.escape(key)}</key>\s*<string>([\s\S]*?)</string>""")
        val raw = pattern.find(dictBody)?.groupValues?.get(1) ?: return null
        return unescapeXmlEntities(raw).trim()
    }

    private fun unescapeXmlEntities(raw: String): String {
        var result = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        result = Regex("""&#(\d+);""").replace(result) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
        result = Regex("""&#x([0-9a-fA-F]+);""").replace(result) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
        return result
    }

    /**
     * Parses Spotify GDPR export files (Playlist1.json, YourLibrary.json) and generic JSON track arrays.
     */
    fun parseSpotifyOrGenericJson(content: String): List<ParsedImportTrack> {
        return try {
            val root = jsonParser.parseToJsonElement(content)
            val tracks = mutableListOf<ParsedImportTrack>()

            fun addTrackObj(obj: JsonObject) {
                val nested = obj["track"] as? JsonObject
                val source = nested ?: obj
                val title = (
                    source["trackName"]?.jsonPrimitive?.contentOrNull
                        ?: source["title"]?.jsonPrimitive?.contentOrNull
                        ?: source["name"]?.jsonPrimitive?.contentOrNull
                        ?: source["track"]?.jsonPrimitive?.contentOrNull
                    )?.trim().orEmpty()
                if (title.isBlank()) return

                val artist = (
                    source["artistName"]?.jsonPrimitive?.contentOrNull
                        ?: source["artist"]?.jsonPrimitive?.contentOrNull
                        ?: source["artists"]?.jsonPrimitive?.contentOrNull
                    )?.trim().orEmpty()
                val album = (
                    source["albumName"]?.jsonPrimitive?.contentOrNull
                        ?: source["album"]?.jsonPrimitive?.contentOrNull
                    )?.trim()?.ifBlank { null }
                val isrc = source["isrc"]?.jsonPrimitive?.contentOrNull?.trim()?.ifBlank { null }
                val rawUri = (
                    source["trackUri"]?.jsonPrimitive?.contentOrNull
                        ?: source["uri"]?.jsonPrimitive?.contentOrNull
                        ?: source["url"]?.jsonPrimitive?.contentOrNull
                        ?: source["originalUrl"]?.jsonPrimitive?.contentOrNull
                    )?.trim()?.ifBlank { null }
                val normalizedUrl = normalizeSpotifyExportUri(rawUri)
                tracks.add(
                    ParsedImportTrack(
                        title = title,
                        artist = artist,
                        album = album,
                        isrc = isrc,
                        originalUrl = normalizedUrl
                    )
                )
            }

            when (root) {
                is JsonArray -> {
                    root.forEach { el -> (el as? JsonObject)?.let(::addTrackObj) }
                }
                is JsonObject -> {
                    val playlists = root["playlists"] as? JsonArray
                    if (playlists != null) {
                        for (pl in playlists) {
                            val items = (pl as? JsonObject)?.get("items") as? JsonArray ?: continue
                            for (item in items) {
                                (item as? JsonObject)?.let(::addTrackObj)
                            }
                        }
                    }
                    val libTracks = root["tracks"] as? JsonArray
                    if (libTracks != null) {
                        for (item in libTracks) {
                            (item as? JsonObject)?.let(::addTrackObj)
                        }
                    }
                    val genericItems = root["items"] as? JsonArray
                    if (genericItems != null) {
                        for (item in genericItems) {
                            (item as? JsonObject)?.let(::addTrackObj)
                        }
                    }
                }
                else -> Unit
            }
            tracks
        } catch (_: Throwable) {
            parsePlainText(content)
        }
    }

    private fun normalizeSpotifyExportUri(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""^spotify:track:([a-zA-Z0-9]{22})$""").find(raw)
        if (match != null) {
            return "https://open.spotify.com/track/${match.groupValues[1]}"
        }
        return if (raw.startsWith("https://") || raw.startsWith("http://")) raw else null
    }

    /**
     * Parses Extended M3U and M3U8 content.
     * Looks for #EXTINF:<duration>,[Artist - ]Title
     */
    fun parseM3u(content: String): List<ParsedImportTrack> {
        val tracks = mutableListOf<ParsedImportTrack>()
        val lines = content.lines()
        var pendingExtInf: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                // Example: #EXTINF:180,Daft Punk - Get Lucky
                // Example: #EXTINF:-1,Get Lucky
                val commaIndex = line.indexOf(',')
                if (commaIndex != -1 && commaIndex < line.length - 1) {
                    pendingExtInf = line.substring(commaIndex + 1).trim()
                }
            } else if (!line.startsWith("#")) {
                // This is either a media file path or a streaming URL
                val titleInfo = pendingExtInf ?: cleanFileName(line)
                pendingExtInf = null

                val track = splitArtistAndTitle(titleInfo, originalUrl = if (line.startsWith("http://") || line.startsWith("https://")) line else null)
                if (track.title.isNotBlank()) {
                    tracks.add(track)
                }
            }
        }

        // If there was an EXTINF at the end without a URL line, add it too
        pendingExtInf?.let {
            val track = splitArtistAndTitle(it)
            if (track.title.isNotBlank()) {
                tracks.add(track)
            }
        }

        return tracks
    }

    /**
     * Parses CSV files with flexible column headers.
     */
    fun parseCsv(content: String): List<ParsedImportTrack> {
        val lines = parseCsvLines(content)
        if (lines.isEmpty()) return emptyList()

        val header = lines.first().map { it.trim().lowercase().replace("\"", "").replace("[^a-z0-9]".toRegex(), "") }
        val titleIdx = header.indexOfFirst { it in listOf("title", "track", "trackname", "song", "songtitle", "name") }
        val artistIdx = header.indexOfFirst { it in listOf("artist", "artistname", "artists", "artistnames", "creator") }
        val albumIdx = header.indexOfFirst { it in listOf("album", "albumname", "collection") }
        val isrcIdx = header.indexOfFirst { it in listOf("isrc", "isrccode") }
        val urlIdx = header.indexOfFirst { it in listOf("url", "targeturl", "sourceurl", "spotifyuri", "link") }

        // If no explicit title or artist header is found, try line-by-line fallback
        if (titleIdx == -1 && artistIdx == -1) {
            return parsePlainText(content)
        }

        val tracks = mutableListOf<ParsedImportTrack>()
        for (i in 1 until lines.size) {
            val row = lines[i]
            if (row.all { it.isBlank() }) continue

            val title = if (titleIdx in row.indices) row[titleIdx].trim() else ""
            val artist = if (artistIdx in row.indices) row[artistIdx].trim() else ""
            val album = if (albumIdx in row.indices) row[albumIdx].trim().ifBlank { null } else null
            val isrc = if (isrcIdx in row.indices) row[isrcIdx].trim().ifBlank { null } else null
            val url = if (urlIdx in row.indices) row[urlIdx].trim().ifBlank { null } else null

            if (title.isNotBlank() && artist.isNotBlank()) {
                tracks.add(ParsedImportTrack(title = title, artist = artist, album = album, isrc = isrc, originalUrl = url))
            } else if (title.isNotBlank()) {
                tracks.add(splitArtistAndTitle(title, album = album, isrc = isrc, originalUrl = url))
            }
        }

        return tracks
    }

    /**
     * Parses plain text tracklists.
     * Patterns handled:
     * - "Artist - Title"
     * - "1. Artist - Title"
     * - "Artist: Title"
     * - "Title (by Artist)"
     */
    fun parsePlainText(content: String): List<ParsedImportTrack> {
        val tracks = mutableListOf<ParsedImportTrack>()
        val lines = content.lines()

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue

            // Strip leading list numbering (e.g. "01.", "1)", "[1]")
            val cleaned = line.replace("""^(\[\d+\]|\d+[\.\)\-\:]\s*)""".toRegex(), "").trim()
            if (cleaned.isNotBlank()) {
                val track = splitArtistAndTitle(cleaned)
                if (track.title.isNotBlank()) {
                    tracks.add(track)
                }
            }
        }

        return tracks
    }

    private fun isLikelyCsv(content: String): Boolean {
        val firstLine = content.lines().firstOrNull()?.lowercase() ?: return false
        val hasDelimiter = firstLine.contains(',') || firstLine.contains(';') || firstLine.contains('\t')
        val hasKeywords = firstLine.contains("track") || firstLine.contains("title") || firstLine.contains("artist")
        return hasDelimiter && hasKeywords
    }

    private fun splitArtistAndTitle(
        text: String,
        album: String? = null,
        isrc: String? = null,
        originalUrl: String? = null
    ): ParsedImportTrack {
        // Strip file extensions if present
        val clean = text.replace("""\.(mp3|m4a|flac|wav|ogg|aac|alac)$""".toRegex(RegexOption.IGNORE_CASE), "").trim()

        // 1. Try "Artist - Title" or "Artist – Title" or "Artist — Title"
        val dashSeparators = listOf(" - ", " – ", " — ", " | ", " : ")
        for (sep in dashSeparators) {
            if (clean.contains(sep)) {
                val parts = clean.split(sep, limit = 2)
                val artistPart = parts[0].trim()
                val titlePart = parts[1].trim()
                if (artistPart.isNotBlank() && titlePart.isNotBlank()) {
                    return ParsedImportTrack(
                        title = titlePart,
                        artist = artistPart,
                        album = album,
                        isrc = isrc,
                        originalUrl = originalUrl
                    )
                }
            }
        }

        // 2. Try "Title (by Artist)" or "Title by Artist"
        val byRegex = """^(.*?)\s+(?:by|\(by\))\s+(.*?)\)?$""".toRegex(RegexOption.IGNORE_CASE)
        val byMatch = byRegex.find(clean)
        if (byMatch != null) {
            val titlePart = byMatch.groupValues[1].trim()
            val artistPart = byMatch.groupValues[2].trim()
            val isCommonPhrase = Regex(
                "^(?:me|you|us|him|her|them|day|night|side|one|step|little|now|myself|yourself|chance|design|far)$",
                RegexOption.IGNORE_CASE
            ).matches(artistPart)
            if (titlePart.isNotBlank() && artistPart.isNotBlank() && (!isCommonPhrase || clean.contains("(by ", ignoreCase = true))) {
                return ParsedImportTrack(
                    title = titlePart,
                    artist = artistPart,
                    album = album,
                    isrc = isrc,
                    originalUrl = originalUrl
                )
            }
        }

        // Fallback: entire text is treated as title with empty artist
        return ParsedImportTrack(
            title = clean,
            artist = "",
            album = album,
            isrc = isrc,
            originalUrl = originalUrl
        )
    }

    private fun cleanFileName(path: String): String {
        val fileName = path.substringAfterLast('/').substringAfterLast('\\')
        return fileName.replace("""\.(mp3|m4a|flac|wav|ogg|aac|alac)$""".toRegex(RegexOption.IGNORE_CASE), "").trim()
    }

    /**
     * Robust RFC 4180 CSV line tokenizer handling quotes, commas, semicolons, and tabs.
     */
    private fun parseCsvLines(content: String): List<List<String>> {
        val lines = mutableListOf<List<String>>()
        val firstLine = content.lines().firstOrNull() ?: return emptyList()
        val delimiter = when {
            firstLine.count { it == '\t' } > firstLine.count { it == ',' } -> '\t'
            firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
            else -> ','
        }

        var inQuotes = false
        val currentField = StringBuilder()
        val currentRow = mutableListOf<String>()

        var i = 0
        while (i < content.length) {
            val c = content[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < content.length && content[i + 1] == '"') {
                        currentField.append('"')
                        i++ // Skip escaped quote
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                (c == '\r' || c == '\n') && !inQuotes -> {
                    if (c == '\r' && i + 1 < content.length && content[i + 1] == '\n') {
                        i++ // CRLF
                    }
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    if (currentRow.any { it.isNotBlank() }) {
                        lines.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> {
                    currentField.append(c)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) {
                lines.add(currentRow.toList())
            }
        }

        return lines
    }
}
