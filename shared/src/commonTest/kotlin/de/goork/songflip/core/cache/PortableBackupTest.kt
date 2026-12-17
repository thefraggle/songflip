package de.goork.songflip.core.cache

import de.goork.songflip.core.model.ResolutionResult
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class InMemoryBackupStorage : CacheStorage {
    private val map = linkedMapOf<String, CacheEntry>()
    override fun get(key: String): CacheEntry? = map[key]
    override fun put(key: String, entry: CacheEntry) { map[key] = entry }
    override fun remove(key: String) { map.remove(key) }
    override fun clear() { map.clear() }
    override fun loadAll(): Map<String, CacheEntry> = map.toMap()
}

class PortableBackupTest {

    @Test
    fun roundtripExportAndIdempotentImportPreservesHistoryAndFavorites() = runBlocking {
        val sourceCache = LinkCache(storage = InMemoryBackupStorage())
        sourceCache.put(
            canonicalUrl = "https://open.spotify.com/track/111",
            targetPlatformKey = "youtubeMusic",
            result = ResolutionResult.Success(
                targetUrl = "https://music.youtube.com/watch?v=aaa",
                platform = "youtubeMusic",
                title = "Track One",
                artist = "Artist A"
            ),
            currentTimeMs = 1_700_000_000_000L,
            isHistory = true
        )
        val srcItems = sourceCache.getHistoryEntries(limit = 10, currentTimeMs = 1_700_000_000_000L)
        assertEquals(1, srcItems.size)
        sourceCache.toggleFavoriteWithLimit(srcItems.first().cacheKey, isPro = true, currentTimeMs = 1_700_000_000_000L)

        val json = PortableBackupCodec.exportToJson(
            cache = sourceCache,
            targetPlatform = "youtubeMusic",
            preferredPlayers = mapOf("youtubeMusic" to "com.prism.music"),
            exportedAtMs = 1_700_000_000_100L
        )
        assertFalse(json.contains("pro_auth_token"))
        assertFalse(json.contains("custom_api_token"))

        val targetCache = LinkCache(storage = InMemoryBackupStorage())
        val firstImport = PortableBackupCodec.importFromJson(
            rawJson = json,
            cache = targetCache,
            isPro = false,
            maxFreeFavorites = 3,
            currentTimeMs = 1_700_000_001_000L
        )
        assertEquals(1, firstImport.importedCount)
        assertEquals("youtubeMusic", firstImport.targetPlatform)
        assertEquals(mapOf("youtubeMusic" to "com.prism.music"), firstImport.preferredPlayers)

        val restored = targetCache.getHistoryEntries(limit = 10, currentTimeMs = 1_700_000_001_000L)
        assertEquals(1, restored.size)
        assertEquals("Track One", restored.first().title)
        assertTrue(restored.first().isFavorite)

        // Second import is idempotent (0 new duplicates)
        val secondImport = PortableBackupCodec.importFromJson(
            rawJson = json,
            cache = targetCache,
            isPro = false,
            maxFreeFavorites = 3,
            currentTimeMs = 1_700_000_002_000L
        )
        assertEquals(0, secondImport.importedCount)
        assertEquals(1, secondImport.skippedCount)
        assertEquals(1, targetCache.getHistoryEntries(limit = 10, currentTimeMs = 1_700_000_002_000L).size)
    }

    @Test
    fun importEnforcesMaxFreeFavoritesAndRejectsUnsafeUrls() = runBlocking {
        val pkgJson = """
            {
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "targetPlatform": "spotify",
              "history": [
                {
                  "canonicalUrl": "javascript:alert(1)",
                  "targetPlatform": "spotify",
                  "targetUrl": "https://open.spotify.com/track/bad",
                  "title": "XSS",
                  "isFavorite": true,
                  "timestampMs": 1700000000000
                },
                {
                  "canonicalUrl": "https://open.spotify.com/track/ok1",
                  "targetPlatform": "spotify",
                  "targetUrl": "https://open.spotify.com/track/ok1",
                  "title": "OK 1",
                  "isFavorite": true,
                  "timestampMs": 1700000000001
                },
                {
                  "canonicalUrl": "https://open.spotify.com/track/ok2",
                  "targetPlatform": "spotify",
                  "targetUrl": "https://open.spotify.com/track/ok2",
                  "title": "OK 2",
                  "isFavorite": true,
                  "timestampMs": 1700000000002
                }
              ]
            }
        """.trimIndent()

        val targetCache = LinkCache(storage = InMemoryBackupStorage())
        val res = PortableBackupCodec.importFromJson(
            rawJson = pkgJson,
            cache = targetCache,
            isPro = false,
            maxFreeFavorites = 1,
            currentTimeMs = 1_700_000_001_000L
        )
        assertEquals(2, res.importedCount)
        assertEquals(1, res.skippedCount)
        val entries = targetCache.getHistoryEntries(limit = 10, currentTimeMs = 1_700_000_001_000L)
        assertEquals(1, entries.count { it.isFavorite })
    }

    @Test
    fun parseRejectsOversizedOrUnsupportedSchema() {
        val oversized = "x".repeat(PortableBackupCodec.MAX_BACKUP_BYTES + 10)
        assertFailsWith<IllegalArgumentException> {
            PortableBackupCodec.parseAndValidate(oversized)
        }
        assertFailsWith<IllegalArgumentException> {
            PortableBackupCodec.parseAndValidate("""{"schemaVersion":99,"exportedAtMs":1,"targetPlatform":"spotify"}""")
        }
    }
}
