package de.goork.songflip.core.model

import de.goork.songflip.core.engine.PlaylistExporter
import de.goork.songflip.core.engine.resolvers.ResolverUtils
import de.goork.songflip.core.util.UrlUtils
import kotlinx.serialization.Serializable

enum class TrackMatchConfidence {
    ISRC,
    TITLE,
    SEARCH_FALLBACK,
    NONE
}

@Serializable
data class PlaylistTrackItem(
    val title: String,
    val artist: String,
    val matched: Boolean = false,
    val targetUrl: String? = null,
    val targetId: String? = null,
    val sourceUrl: String? = null,
    val thumbnailUrl: String? = null,
    val matchConfidence: String? = null
) {
    constructor(
        title: String,
        artist: String,
        matched: Boolean,
        targetUrl: String?,
        targetId: String?,
        sourceUrl: String?,
        thumbnailUrl: String?
    ) : this(title, artist, matched, targetUrl, targetId, sourceUrl, thumbnailUrl, null)

    fun isSuspectedGhost(): Boolean = isSuspectedAiOrGhostTrack()

    fun resolvedConfidenceKey(): String = when (resolvedMatchConfidence()) {
        TrackMatchConfidence.ISRC -> "isrc"
        TrackMatchConfidence.TITLE -> "title"
        TrackMatchConfidence.SEARCH_FALLBACK -> "search_fallback"
        TrackMatchConfidence.NONE -> "none"
    }
}

fun PlaylistTrackItem.resolvedMatchConfidence(): TrackMatchConfidence =
    when (matchConfidence?.lowercase()?.trim()) {
        "isrc" -> if (matched) TrackMatchConfidence.ISRC else TrackMatchConfidence.NONE
        "search_fallback" -> TrackMatchConfidence.SEARCH_FALLBACK
        "title" -> if (matched) TrackMatchConfidence.TITLE else TrackMatchConfidence.NONE
        else -> when {
            !targetUrl.isNullOrBlank() && UrlUtils.isSearchUrl(targetUrl) -> TrackMatchConfidence.SEARCH_FALLBACK
            matched -> TrackMatchConfidence.TITLE
            else -> TrackMatchConfidence.NONE
        }
    }

@Serializable
data class PlaylistChunk(
    val partIndex: Int,
    val rangeStart: Int,
    val rangeEnd: Int,
    val zeroOAuthUrl: String? = null,
    val matchedCount: Int = 0,
    val totalTracks: Int = 0
)

@Serializable
data class PlaylistConversionResult(
    val status: String = "success",
    val playlistId: String = "",
    val title: String = "",
    val sourcePlatform: String = "",
    val targetPlatform: String = "",
    val thumbnailUrl: String? = null,
    val totalTracks: Int = 0,
    val originalTotalTracks: Int = 0,
    val convertedTracks: Int = 0,
    val matchedCount: Int = 0,
    val zeroOAuthUrl: String? = null,
    val webShareUrl: String? = null,
    val isLimited: Boolean = false,
    val isPartial: Boolean = false,
    val tracks: List<PlaylistTrackItem> = emptyList(),
    val parts: List<PlaylistChunk> = emptyList(),
    val duplicateTracksRemoved: Int = 0,
    val ghostTracksFiltered: Int = 0
) {
    val suspectedGhostTrackCount: Int
        get() = tracks.count { it.isSuspectedAiOrGhostTrack() }

    fun applyGhostFilter(
        hideGhostTracks: Boolean,
        targetPlatformOverride: String = targetPlatform
    ): PlaylistConversionResult {
        if (!hideGhostTracks) return this
        val visible = tracks.filterNot { it.isSuspectedAiOrGhostTrack() }
        if (visible.size == tracks.size) return this
        val effPlatform = targetPlatformOverride.ifBlank { targetPlatform }
        val recomputedChunks = PlaylistExporter.calculateChunks(visible, PlaylistExporter.DEFAULT_CHUNK_SIZE, effPlatform, title)
        val recomputedZero = if (effPlatform.isNotBlank()) recomputedChunks.firstOrNull()?.zeroOAuthUrl else zeroOAuthUrl
        return copy(
            tracks = visible,
            convertedTracks = visible.size,
            matchedCount = visible.count { it.matched },
            ghostTracksFiltered = tracks.size - visible.size,
            parts = if (parts.isNotEmpty() || visible.size > PlaylistExporter.DEFAULT_CHUNK_SIZE) recomputedChunks else emptyList(),
            zeroOAuthUrl = recomputedZero
        )
    }

    fun replaceTrackMatch(
        index: Int,
        newTargetUrl: String,
        newTitle: String? = null,
        newArtist: String? = null,
        newThumbnailUrl: String? = null,
        targetPlatformOverride: String = targetPlatform
    ): PlaylistConversionResult {
        if (index !in tracks.indices) return this
        val effPlatform = targetPlatformOverride.ifBlank { targetPlatform }
        val isSearch = UrlUtils.isSearchUrl(newTargetUrl)
        val extractedId = if (isSearch) null else PlaylistExporter.extractTargetId(effPlatform, newTargetUrl)
        val updatedTracks = tracks.toMutableList()
        val old = updatedTracks[index]
        updatedTracks[index] = old.copy(
            title = newTitle?.takeIf { it.isNotBlank() } ?: old.title,
            artist = newArtist?.takeIf { it.isNotBlank() } ?: old.artist,
            targetUrl = newTargetUrl,
            targetId = extractedId ?: old.targetId,
            thumbnailUrl = newThumbnailUrl ?: old.thumbnailUrl,
            matched = !isSearch,
            matchConfidence = if (isSearch) "search_fallback" else "title"
        )
        val recomputedChunks = PlaylistExporter.calculateChunks(updatedTracks, PlaylistExporter.DEFAULT_CHUNK_SIZE, effPlatform, title)
        val recomputedZero = if (effPlatform.isNotBlank()) recomputedChunks.firstOrNull()?.zeroOAuthUrl else zeroOAuthUrl
        return copy(
            tracks = updatedTracks,
            matchedCount = updatedTracks.count { it.matched },
            parts = if (parts.isNotEmpty() || updatedTracks.size > PlaylistExporter.DEFAULT_CHUNK_SIZE) recomputedChunks else emptyList(),
            zeroOAuthUrl = recomputedZero
        )
    }
}

private val SUSPECTED_AI_REGEX = Regex(
    "(?i)(?:[\\[(]?(?:suno(?:\\s+ai)?|udio(?:\\s+ai)?|generative\\s+ai|ai\\s+generated|ai\\s+music)[\\])]?)"
)

private val SUSPECTED_GHOST_SPAM_REGEX = Regex(
    "(?i)(?:white|brown|pink|green)\\s+noise|binaural\\s+(?:beats|sleep|waves)|ambient\\s+drone.*sleep|nature\\s+sounds.*sleep|sleep\\s+sounds.*noise|rain\\s+sounds.*sleep|relaxing\\s+rain.*\\d+"
)

fun PlaylistTrackItem.isSuspectedAiOrGhostTrack(): Boolean {
    val combined = "$title $artist"
    return SUSPECTED_AI_REGEX.containsMatchIn(combined) || SUSPECTED_GHOST_SPAM_REGEX.containsMatchIn(combined)
}

fun PlaylistConversionResult.cleanGhostAndAiTracks(): PlaylistConversionResult {
    if (tracks.isEmpty()) return this
    val cleanTracks = tracks.filterNot { it.isSuspectedAiOrGhostTrack() }
    val filteredCount = tracks.size - cleanTracks.size
    return if (filteredCount > 0) {
        copy(
            tracks = cleanTracks,
            convertedTracks = cleanTracks.size,
            matchedCount = cleanTracks.count { it.matched },
            ghostTracksFiltered = ghostTracksFiltered + filteredCount
        )
    } else {
        this
    }
}

fun PlaylistConversionResult.deduplicated(): PlaylistConversionResult {
    if (tracks.isEmpty()) return this
    val seen = mutableSetOf<String>()
    val uniqueTracks = mutableListOf<PlaylistTrackItem>()
    for (t in tracks) {
        val normTitle = ResolverUtils.foldDiacritics(t.title.trim())
            .let { ResolverUtils.keepUnicodeAlphanumeric(it) }
            .ifEmpty { t.title.lowercase().trim() }
        val normArtist = ResolverUtils.foldDiacritics(t.artist.trim())
            .let { ResolverUtils.keepUnicodeAlphanumeric(it) }
            .ifEmpty { t.artist.lowercase().trim() }
        val key = "${normArtist}_${normTitle}"
        if (seen.add(key)) {
            uniqueTracks.add(t)
        }
    }
    val removed = tracks.size - uniqueTracks.size
    return if (removed > 0) {
        copy(
            tracks = uniqueTracks,
            convertedTracks = uniqueTracks.size,
            matchedCount = uniqueTracks.count { it.matched },
            duplicateTracksRemoved = duplicateTracksRemoved + removed
        )
    } else {
        this
    }
}

@Serializable
enum class PlaylistErrorCode {
    UNSUPPORTED_PLATFORM,
    PRIVATE_OR_RESTRICTED,
    EMPTY_PLAYLIST,
    NOT_FOUND,
    UPSTREAM_TIMEOUT,
    RATE_LIMITED,
    EXTRACTION_FAILED,
    UNKNOWN_ERROR
}

val PlaylistErrorCode.isPermanentFailure: Boolean
    get() = when (this) {
        PlaylistErrorCode.UNSUPPORTED_PLATFORM,
        PlaylistErrorCode.PRIVATE_OR_RESTRICTED,
        PlaylistErrorCode.EMPTY_PLAYLIST,
        PlaylistErrorCode.NOT_FOUND -> true
        PlaylistErrorCode.UPSTREAM_TIMEOUT,
        PlaylistErrorCode.RATE_LIMITED,
        PlaylistErrorCode.EXTRACTION_FAILED,
        PlaylistErrorCode.UNKNOWN_ERROR -> false
    }

@Serializable
data class PlaylistErrorPayload(
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    val reason: String? = null
)

class PlaylistConversionException(
    val errorCode: PlaylistErrorCode,
    override val message: String,
    val reason: String? = null
) : Exception(message)

sealed class PlaylistConversionState {
    data object Idle : PlaylistConversionState()
    data class Loading(val message: String? = null) : PlaylistConversionState()
    data class Converting(val current: Int, val total: Int) : PlaylistConversionState()
    data class Success(val result: PlaylistConversionResult) : PlaylistConversionState()
    data class Error(
        val message: String,
        val errorCode: PlaylistErrorCode = PlaylistErrorCode.UNKNOWN_ERROR,
        val reason: String? = null
    ) : PlaylistConversionState()
    data object SamePlatform : PlaylistConversionState()
}
