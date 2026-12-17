package de.goork.songflip.core.cache

import de.goork.songflip.core.engine.ProLimits
import de.goork.songflip.core.engine.getCurrentTimeMillis
import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.core.util.UrlUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PortableHistoryEntry(
    val canonicalUrl: String,
    val targetPlatform: String,
    val targetUrl: String,
    val title: String? = null,
    val artist: String? = null,
    val isAlbum: Boolean = false,
    val thumbnailUrl: String? = null,
    val isFavorite: Boolean = false,
    val timestampMs: Long = 0L
)

@Serializable
data class PortableBackupPackage(
    val schemaVersion: Int = PortableBackupCodec.SCHEMA_VERSION,
    val exportedAtMs: Long = 0L,
    val targetPlatform: String = "appleMusic",
    val preferredPlayers: Map<String, String> = emptyMap(),
    val history: List<PortableHistoryEntry> = emptyList()
)

data class PortableBackupImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val targetPlatform: String,
    val preferredPlayers: Map<String, String>
)

object PortableBackupCodec {
    const val SCHEMA_VERSION = 1
    const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB
    const val MAX_IMPORT_ENTRIES = 1000

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun exportToJson(
        cache: LinkCache,
        targetPlatform: String,
        preferredPlayers: Map<String, String> = emptyMap(),
        exportedAtMs: Long = getCurrentTimeMillis()
    ): String {
        val items = cache.getHistoryEntries(limit = MAX_IMPORT_ENTRIES, currentTimeMs = exportedAtMs)
        val entries = items.map { item ->
            PortableHistoryEntry(
                canonicalUrl = item.canonicalUrl,
                targetPlatform = item.targetPlatformKey,
                targetUrl = item.targetUrl,
                title = item.title,
                artist = item.artist,
                isAlbum = item.isAlbum,
                thumbnailUrl = item.thumbnailUrl,
                isFavorite = item.isFavorite,
                timestampMs = item.timestamp
            )
        }
        val pkg = PortableBackupPackage(
            schemaVersion = SCHEMA_VERSION,
            exportedAtMs = exportedAtMs,
            targetPlatform = targetPlatform,
            preferredPlayers = preferredPlayers.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() },
            history = entries
        )
        return json.encodeToString(pkg)
    }

    fun parseAndValidate(rawJson: String): PortableBackupPackage {
        val bytes = rawJson.encodeToByteArray().size
        require(bytes <= MAX_BACKUP_BYTES) { "Backup file exceeds 2 MB limit" }
        val pkg = try {
            json.decodeFromString<PortableBackupPackage>(rawJson)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid .songflip JSON format", e)
        }
        require(pkg.schemaVersion == SCHEMA_VERSION) {
            "Unsupported backup schemaVersion: ${pkg.schemaVersion}"
        }
        require(pkg.history.size <= MAX_IMPORT_ENTRIES) {
            "Backup contains too many entries (${pkg.history.size} > $MAX_IMPORT_ENTRIES)"
        }
        return pkg
    }

    suspend fun importFromJson(
        rawJson: String,
        cache: LinkCache,
        isPro: Boolean,
        maxFreeFavorites: Int = ProLimits.MAX_FREE_FAVORITES,
        currentTimeMs: Long = getCurrentTimeMillis()
    ): PortableBackupImportResult {
        val pkg = parseAndValidate(rawJson)
        val existingItems = cache.getHistoryEntries(limit = MAX_IMPORT_ENTRIES, currentTimeMs = currentTimeMs)
        val existingKeys = existingItems.mapTo(HashSet()) { "${it.canonicalUrl}|${it.targetPlatformKey}" }

        var imported = 0
        var skipped = 0

        for (entry in pkg.history) {
            if (!UrlUtils.isSafeTargetUrl(entry.canonicalUrl) ||
                !UrlUtils.isSafeTargetUrl(entry.targetUrl) ||
                entry.targetPlatform.isBlank()
            ) {
                skipped += 1
                continue
            }

            val dedupKey = "${entry.canonicalUrl}|${entry.targetPlatform}"
            if (dedupKey in existingKeys) {
                skipped += 1
                continue
            }
            existingKeys.add(dedupKey)

            val ts = if (entry.timestampMs > 0L) entry.timestampMs else currentTimeMs
            val safeThumb = entry.thumbnailUrl?.takeIf { UrlUtils.isSafeTargetUrl(it) }
            cache.put(
                canonicalUrl = entry.canonicalUrl,
                targetPlatformKey = entry.targetPlatform,
                result = ResolutionResult.Success(
                    targetUrl = entry.targetUrl,
                    platform = entry.targetPlatform,
                    title = entry.title,
                    artist = entry.artist,
                    isAlbum = entry.isAlbum,
                    thumbnailUrl = safeThumb
                ),
                currentTimeMs = ts,
                isHistory = true
            )

            if (entry.isFavorite) {
                val updated = cache.getHistoryEntries(limit = MAX_IMPORT_ENTRIES, currentTimeMs = currentTimeMs)
                val inserted = updated.firstOrNull {
                    it.canonicalUrl == entry.canonicalUrl && it.targetPlatformKey == entry.targetPlatform
                }
                if (inserted != null && !inserted.isFavorite) {
                    cache.toggleFavoriteWithLimit(
                        cacheKey = inserted.cacheKey,
                        isPro = isPro,
                        maxFreeFavorites = maxFreeFavorites,
                        currentTimeMs = currentTimeMs
                    )
                }
            }
            imported += 1
        }

        return PortableBackupImportResult(
            importedCount = imported,
            skippedCount = skipped,
            targetPlatform = pkg.targetPlatform,
            preferredPlayers = pkg.preferredPlayers
        )
    }
}
