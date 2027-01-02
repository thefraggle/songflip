package de.goork.songflip.core.engine

import de.goork.songflip.core.cache.LinkHistoryItem
import de.goork.songflip.core.engine.resolvers.ResolverUtils
import de.goork.songflip.core.model.PlaylistTrackItem
import de.goork.songflip.core.util.UrlUtils

enum class HistoryBundleScope {
    LAST_SESSION,
    ALL
}

/**
 * Pure KMP domain helper for bundling History items (Offline Club Mode / Favorites)
 * into a PlaylistTrackItem list, ParsedImportTrack list, or Zero-OAuth batch queue (#308).
 */
object HistoryPlaylistBundler {

    const val SESSION_WINDOW_MS: Long = 18L * 60L * 60L * 1000L
    const val MS_PER_DAY: Long = 86_400_000L

    fun filterEligibleTracks(items: List<LinkHistoryItem>): List<LinkHistoryItem> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { it.timestamp }
        val seen = HashSet<String>()
        val result = ArrayList<LinkHistoryItem>(sorted.size)

        for (item in sorted) {
            if (item.isAlbum) continue
            val cleanTitle = item.title?.trim().orEmpty()
            val cleanArtist = item.artist?.trim().orEmpty()
            if (cleanTitle.isEmpty() && cleanArtist.isEmpty()) continue
            if (UrlUtils.isPlaylistUrl(item.canonicalUrl) || UrlUtils.isNonConvertiblePlatformNavigationUrl(item.canonicalUrl)) {
                continue
            }
            val normArtist = ResolverUtils.keepUnicodeAlphanumeric(ResolverUtils.foldDiacritics(cleanArtist))
                .ifEmpty { cleanArtist.lowercase() }
            val normTitle = ResolverUtils.keepUnicodeAlphanumeric(ResolverUtils.foldDiacritics(cleanTitle))
                .ifEmpty { cleanTitle.lowercase() }
            val key = "${normArtist}|${normTitle}"
            if (seen.add(key)) {
                result.add(item)
            }
        }
        return result
    }

    fun selectScopeItems(
        items: List<LinkHistoryItem>,
        scope: HistoryBundleScope
    ): List<LinkHistoryItem> {
        val eligible = filterEligibleTracks(items)
        if (eligible.isEmpty() || scope == HistoryBundleScope.ALL) return eligible
        val newestTs = eligible.first().timestamp
        return eligible.filter { newestTs - it.timestamp <= SESSION_WINDOW_MS }
    }

    fun eligibleTrackCount(items: List<LinkHistoryItem>): Int = filterEligibleTracks(items).size

    fun toPlaylistTrackItems(
        items: List<LinkHistoryItem>,
        targetPlatformKey: String
    ): List<PlaylistTrackItem> {
        val normTarget = targetPlatformKey.trim()
        return items.map { item ->
            val title = item.title?.trim().orEmpty().ifEmpty { "Unknown Track" }
            val artist = item.artist?.trim().orEmpty()
            val sourceUrl = item.canonicalUrl.takeIf { UrlUtils.isSafeTargetUrl(it) }

            val directFromTarget = item.targetPlatformKey.equals(normTarget, ignoreCase = true) &&
                UrlUtils.isSafeTargetUrl(item.targetUrl) &&
                !UrlUtils.isSearchUrl(item.targetUrl)

            val directUrl: String? = when {
                directFromTarget -> item.targetUrl
                sourceUrl != null && !UrlUtils.isSearchUrl(sourceUrl) &&
                    PlaylistExporter.extractTargetId(normTarget, sourceUrl) != null -> sourceUrl
                else -> null
            }

            if (directUrl != null) {
                val targetId = PlaylistExporter.extractTargetId(normTarget, directUrl)
                PlaylistTrackItem(
                    title = title,
                    artist = artist,
                    matched = true,
                    targetUrl = directUrl,
                    targetId = targetId,
                    sourceUrl = sourceUrl,
                    thumbnailUrl = item.thumbnailUrl,
                    matchConfidence = "title"
                )
            } else {
                val searchQuery = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
                val fallbackSearchUrl = UrlUtils.buildSearchUrl(searchQuery, normTarget)
                PlaylistTrackItem(
                    title = title,
                    artist = artist,
                    matched = false,
                    targetUrl = fallbackSearchUrl,
                    targetId = null,
                    sourceUrl = sourceUrl,
                    thumbnailUrl = item.thumbnailUrl,
                    matchConfidence = "search_fallback"
                )
            }
        }
    }

    fun toParsedImportTracks(items: List<LinkHistoryItem>): List<ParsedImportTrack> {
        return items.mapNotNull { item ->
            val title = item.title?.trim().orEmpty()
            val artist = item.artist?.trim().orEmpty()
            if (title.isEmpty() && artist.isEmpty()) return@mapNotNull null
            val safeOrig = item.canonicalUrl.takeIf {
                UrlUtils.isSafeTargetUrl(it) && !UrlUtils.isSearchUrl(it)
            }
            ParsedImportTrack(
                title = title.ifEmpty { artist },
                artist = artist,
                originalUrl = safeOrig
            )
        }
    }

    fun hasDirectBatchQueueIds(tracks: List<PlaylistTrackItem>, targetPlatformKey: String): Boolean {
        if (!PlaylistExporter.supportsBatchQueue(targetPlatformKey)) return false
        return PlaylistExporter.calculateChunks(
            tracks = tracks,
            chunkSize = PlaylistExporter.DEFAULT_CHUNK_SIZE,
            targetPlatform = targetPlatformKey,
            playlistTitle = "SongFlip"
        ).firstOrNull()?.zeroOAuthUrl != null
    }

    fun defaultBundleTitle(isFavorites: Boolean, epochMs: Long): String {
        val date = formatUtcDate(epochMs)
        return if (isFavorites) "SongFlip Favorites · $date" else "Listen & Flip · $date"
    }

    /**
     * Converts epoch milliseconds to YYYY-MM-DD in UTC using Howard Hinnant's civil-from-days algorithm
     * so commonMain needs no JVM-only java.time imports.
     */
    internal fun formatUtcDate(epochMs: Long): String {
        val days = kotlin.math.floor(epochMs.toDouble() / MS_PER_DAY.toDouble()).toLong()
        val z = days + 719468L
        val era = (if (z >= 0L) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + (if (mp < 10L) 3L else -9L)
        val year = y + (if (m <= 2L) 1L else 0L)
        val mm = m.toString().padStart(2, '0')
        val dd = d.toString().padStart(2, '0')
        return "$year-$mm-$dd"
    }
}
