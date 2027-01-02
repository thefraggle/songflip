package de.goork.songflip.core.engine

import de.goork.songflip.core.cache.LinkHistoryItem
import de.goork.songflip.core.model.TrackMatchConfidence
import de.goork.songflip.core.model.resolvedMatchConfidence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HistoryPlaylistBundlerTest {

    private fun item(
        id: String,
        title: String,
        artist: String,
        timestamp: Long,
        targetPlatformKey: String = "spotify",
        targetUrl: String = "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT",
        canonicalUrl: String = "https://music.apple.com/de/album/test/1?i=2",
        isAlbum: Boolean = false,
        isAcoustic: Boolean = true,
        isFavorite: Boolean = false
    ) = LinkHistoryItem(
        cacheKey = id,
        canonicalUrl = canonicalUrl,
        targetPlatformKey = targetPlatformKey,
        targetUrl = targetUrl,
        platform = "appleMusic",
        title = title,
        artist = artist,
        isAlbum = isAlbum,
        timestamp = timestamp,
        thumbnailUrl = null,
        isFavorite = isFavorite,
        isAcoustic = isAcoustic
    )

    @Test
    fun filtersAlbumsBlankEntriesAndDeduplicatesKeepingNewest() {
        val baseTs = 1799000000000L
        val items = listOf(
            item("1", "Around the World", "Daft Punk", baseTs - 2000L, targetUrl = "https://open.spotify.com/track/old1111111111111111111"),
            item("2", "Around the World!", "daft punk", baseTs, targetUrl = "https://open.spotify.com/track/new2222222222222222222"),
            item("3", "Discovery", "Daft Punk", baseTs - 1000L, isAlbum = true),
            item("4", "   ", "   ", baseTs - 500L),
            item("5", "One More Time", "Daft Punk", baseTs - 3000L, targetUrl = "https://open.spotify.com/track/3333333333333333333333")
        )

        val eligible = HistoryPlaylistBundler.filterEligibleTracks(items)
        assertEquals(2, eligible.size)
        assertEquals("2", eligible[0].cacheKey)
        assertEquals("5", eligible[1].cacheKey)
    }

    @Test
    fun lastSessionWindowUses18HoursFromNewestItem() {
        val newest = 1799000000000L
        val hourMs = 3600 * 1000L
        val items = listOf(
            item("1", "Track A", "Artist A", newest),
            item("2", "Track B", "Artist B", newest - 6 * hourMs),
            item("3", "Track C", "Artist C", newest - 18 * hourMs),
            item("4", "Track Old", "Artist Old", newest - 19 * hourMs)
        )

        val session = HistoryPlaylistBundler.selectScopeItems(items, HistoryBundleScope.LAST_SESSION)
        assertEquals(listOf("1", "2", "3"), session.map { it.cacheKey })

        val all = HistoryPlaylistBundler.selectScopeItems(items, HistoryBundleScope.ALL)
        assertEquals(4, all.size)
    }

    @Test
    fun mapsHistoryItemsToPlaylistTracksWithDirectTargetAndSearchFallback() {
        val ts = 1799000000000L
        val items = listOf(
            // Matches current target platform directly
            item(
                id = "1",
                title = "Never Gonna Give You Up",
                artist = "Rick Astley",
                timestamp = ts,
                targetPlatformKey = "spotify",
                targetUrl = "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"
            ),
            // Target platform was different, but canonicalUrl IS Spotify!
            item(
                id = "2",
                title = "One More Time",
                artist = "Daft Punk",
                timestamp = ts - 1000L,
                targetPlatformKey = "appleMusic",
                targetUrl = "https://music.apple.com/de/album/discovery/1?i=2",
                canonicalUrl = "https://open.spotify.com/track/0DiWol3AO6WpXZgp0goxAV"
            ),
            // Neither target nor canonical matches YouTube Music -> search fallback
            item(
                id = "3",
                title = "Get Lucky",
                artist = "Daft Punk",
                timestamp = ts - 2000L,
                targetPlatformKey = "appleMusic",
                targetUrl = "https://music.apple.com/de/album/ram/3?i=4",
                canonicalUrl = "https://www.deezer.com/track/67238735"
            )
        )

        val mapped = HistoryPlaylistBundler.toPlaylistTrackItems(items, "spotify")
        assertEquals(3, mapped.size)

        assertTrue(mapped[0].matched)
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", mapped[0].targetId)
        assertEquals(TrackMatchConfidence.TITLE, mapped[0].resolvedMatchConfidence())

        assertTrue(mapped[1].matched)
        assertEquals("0DiWol3AO6WpXZgp0goxAV", mapped[1].targetId)

        assertFalse(mapped[2].matched)
        assertEquals(TrackMatchConfidence.SEARCH_FALLBACK, mapped[2].resolvedMatchConfidence())
        assertTrue(mapped[2].targetUrl?.startsWith("https://open.spotify.com/search/") == true)
    }

    @Test
    fun mapsHistoryItemsToParsedImportTracksAndFormatsUtcDateTitle() {
        // 2027-01-02T15:00:00Z = 1798902000000 ms
        val ts = 1798902000000L
        val items = listOf(
            item("1", "Track 1", "Artist 1", ts, canonicalUrl = "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"),
            item("2", "Track 2", "Artist 2", ts - 5000L, canonicalUrl = "https://open.spotify.com/search/Artist%202")
        )
        val parsed = HistoryPlaylistBundler.toParsedImportTracks(items)
        assertEquals(2, parsed.size)
        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", parsed[0].originalUrl)
        assertEquals(null, parsed[1].originalUrl)

        assertEquals("Listen & Flip · 2027-01-02", HistoryPlaylistBundler.defaultBundleTitle(isFavorites = false, epochMs = ts))
        assertEquals("SongFlip Favorites · 2027-01-02", HistoryPlaylistBundler.defaultBundleTitle(isFavorites = true, epochMs = ts))
    }
}
