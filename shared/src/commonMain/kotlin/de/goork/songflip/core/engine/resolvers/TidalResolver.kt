package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.engine.EngineConfig
import de.goork.songflip.core.engine.resilience.DynamicTokenRegistry
import de.goork.songflip.core.engine.resilience.PlatformCircuitBreaker
import de.goork.songflip.core.engine.resilience.ResolutionOutcome
import de.goork.songflip.core.model.MusicPlatform
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class TidalSearchResponse(
    val tracks: TidalItemsContainer? = null,
    val albums: TidalItemsContainer? = null,
    val artists: TidalItemsContainer? = null
)

@Serializable
internal data class TidalItemsContainer(
    val items: List<TidalItem> = emptyList()
)

@Serializable
internal data class TidalItem(
    val id: String? = null,
    val title: String? = null,
    val name: String? = null,
    val version: String? = null,
    val audioQuality: String? = null,
    val audioModes: List<String> = emptyList(),
    val mediaMetadata: TidalMediaMetadata? = null,
    val album: TidalAlbumRef? = null,
    val artist: TidalArtist? = null,
    val artists: List<TidalArtist> = emptyList(),
    val popularity: Int? = null
)

@Serializable
internal data class TidalMediaMetadata(
    val tags: List<String> = emptyList()
)

@Serializable
internal data class TidalAlbumRef(
    val id: String? = null,
    val title: String? = null
)

@Serializable
internal data class TidalArtist(
    val name: String? = null
)

class TidalResolver(
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val tidalAppToken: String = DynamicTokenRegistry.DEFAULT_TIDAL_TOKEN,
    private val countryCodeProvider: () -> String = { "DE" },
    private val circuitBreaker: PlatformCircuitBreaker = PlatformCircuitBreaker.shared,
    private val tokenProvider: () -> String = { DynamicTokenRegistry.getTidalToken() },
    private val bearerTokenProvider: () -> String? = { DynamicTokenRegistry.getTidalBearerToken() },
    private val enableLegacyV1Search: Boolean = true
) : PlatformResolver {
    private val unauthorizedHosts = mutableSetOf<String>()
    private val unauthorizedHostsLock = de.goork.songflip.core.util.PlatformLock()

    override val platform: MusicPlatform = MusicPlatform.TIDAL

    private val searchBaseUrls = listOf(
        "https://api.tidal.com/v1/search"
    )

    private fun getCountryCode(): String {
        val raw = countryCodeProvider().trim().uppercase()
        return if (raw.length == 2 && raw.all { it.isLetter() }) raw else "DE"
    }

    override suspend fun resolveTrack(query: String, audiophileMode: Boolean): String? {
        return resolveTrackDetailed(query, audiophileMode).getOrNull()
    }

    override suspend fun resolveAlbum(query: String, audiophileMode: Boolean): String? {
        return resolveAlbumDetailed(query, audiophileMode).getOrNull()
    }

    override suspend fun resolveTrackDetailed(query: String, audiophileMode: Boolean): ResolutionOutcome<String> {
        return searchTidalDetailed(query, isAlbum = false, audiophileMode = audiophileMode)
    }

    override suspend fun resolveAlbumDetailed(query: String, audiophileMode: Boolean): ResolutionOutcome<String> {
        return searchTidalDetailed(query, isAlbum = true, audiophileMode = audiophileMode)
    }

    private suspend fun searchTidalDetailed(
        query: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false
    ): ResolutionOutcome<String> {
        val primary = executeTidalSearch(query, isAlbum, audiophileMode)
        if (primary is ResolutionOutcome.Success) return primary
        if (primary is ResolutionOutcome.RateLimited) return primary // Immediate cascade abort

        val stripped = ResolverUtils.stripEditionSuffix(query)
        if (stripped != query && stripped.isNotBlank()) {
            val second = executeTidalSearch(stripped, isAlbum, audiophileMode)
            if (second is ResolutionOutcome.Success) return second
            if (second is ResolutionOutcome.RateLimited) return second
        }
        val noParens = query.replace(Regex("\\s*\\([^)]*\\)"), "")
            .replace(Regex("\\s*\\[[^\\]]*\\]"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (noParens != query && noParens != stripped && noParens.isNotBlank()) {
            val third = executeTidalSearch(noParens, isAlbum, audiophileMode)
            if (third is ResolutionOutcome.Success) return third
            if (third is ResolutionOutcome.RateLimited) return third
        }
        val simplifiedQuery = query
            .replace(Regex("(?i)\\s+(?:feat\\.?|ft\\.?)\\s+[^\\-–(]+"), "")
            .replace(Regex(",\\s*[^,\\-–]+(?=\\s*[\\-–])"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (simplifiedQuery.isNotBlank() && simplifiedQuery != query && simplifiedQuery != stripped && simplifiedQuery != noParens) {
            val fourth = executeTidalSearch(simplifiedQuery, isAlbum, audiophileMode)
            if (fourth is ResolutionOutcome.Success) return fourth
            if (fourth is ResolutionOutcome.RateLimited) return fourth
        }
        return ResolutionOutcome.NotFound
    }

    private fun parseTidalV2Items(body: String, kind: String): List<TidalItem> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val included = (root["included"] as? JsonArray) ?: return emptyList()

        val byKey = mutableMapOf<String, JsonObject>()
        for (el in included) {
            val obj = el as? JsonObject ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
            byKey["$type:$id"] = obj
        }

        val rootDataEl = root["data"]
        val rootDataObj = when (rootDataEl) {
            is JsonArray -> rootDataEl.firstOrNull() as? JsonObject
            is JsonObject -> rootDataEl
            else -> null
        }
        val relData = rootDataObj
            ?.get("relationships")?.jsonObject
            ?.get(kind)?.jsonObject
            ?.get("data") as? JsonArray

        val orderedObjects = if (relData != null && relData.isNotEmpty()) {
            relData.mapNotNull { ref ->
                val refObj = ref as? JsonObject ?: return@mapNotNull null
                val t = refObj["type"]?.jsonPrimitive?.contentOrNull ?: kind
                val id = refObj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                byKey["$t:$id"]
            }
        } else {
            included.mapNotNull { it as? JsonObject }.filter {
                it["type"]?.jsonPrimitive?.contentOrNull == kind
            }
        }

        return orderedObjects.map { entry ->
            val id = entry["id"]?.jsonPrimitive?.contentOrNull
            val attrs = entry["attributes"] as? JsonObject
            val title = attrs?.get("title")?.jsonPrimitive?.contentOrNull
            val name = attrs?.get("name")?.jsonPrimitive?.contentOrNull
            val version = attrs?.get("version")?.jsonPrimitive?.contentOrNull
            val popFloat = attrs?.get("popularity")?.jsonPrimitive?.floatOrNull
            val popularity = popFloat?.let { if (it <= 1.0f) (it * 100).toInt() else it.toInt() }
            val mediaTags = (attrs?.get("mediaTags") as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?: emptyList()

            val artistRefs = entry["relationships"]?.jsonObject
                ?.get("artists")?.jsonObject
                ?.get("data") as? JsonArray
            val artists = artistRefs?.mapNotNull { ref ->
                val refId = (ref as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val artistName = byKey["artists:$refId"]?.get("attributes")?.jsonObject
                    ?.get("name")?.jsonPrimitive?.contentOrNull
                artistName?.let { TidalArtist(name = it) }
            } ?: emptyList()

            TidalItem(
                id = id,
                title = title,
                name = name,
                version = version,
                mediaMetadata = if (mediaTags.isNotEmpty()) TidalMediaMetadata(tags = mediaTags) else null,
                artists = artists,
                popularity = popularity
            )
        }
    }

    private suspend fun executeTidalSearch(
        query: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false
    ): ResolutionOutcome<String> {
        val encoded = query.encodeURLParameter()
        val limit = if (audiophileMode) 20 else 15
        val countryCode = getCountryCode()
        val bearerToken = bearerTokenProvider()?.takeIf { it.isNotBlank() }
        val effectiveToken = if (tidalAppToken != DynamicTokenRegistry.DEFAULT_TIDAL_TOKEN) {
            tidalAppToken
        } else {
            tokenProvider()
        }

        var anyRateLimited = false
        var lastRateLimitRetryAfter: Long? = null

        if (bearerToken != null) {
            val host = "openapi.tidal.com"
            if (!circuitBreaker.canExecute(host)) {
                return ResolutionOutcome.RateLimited(
                    host = host,
                    retryAfterSeconds = circuitBreaker.getCooldownRemainingSeconds(host) ?: 300L
                )
            }
            val includeType = if (isAlbum) "albums,artists" else "tracks,artists"
            val v2Url = "https://openapi.tidal.com/v2/searchResults?filter%5Bquery%5D=$encoded&countryCode=$countryCode&include=${includeType.encodeURLParameter()}"
            try {
                val resp = client.get(v2Url) {
                    header("Authorization", "Bearer $bearerToken")
                    header("Accept", "application/vnd.api+json")
                    header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) SongFlip/${EngineConfig.APP_VERSION}")
                }
                if (resp.status.value == 429) {
                    val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                    circuitBreaker.recordRateLimit(host, retryAfter)
                    return ResolutionOutcome.RateLimited(host = host, retryAfterSeconds = retryAfter)
                }
                if (resp.status.isSuccess()) {
                    val body = resp.bodyAsText()
                    if (body.isNotBlank()) {
                        circuitBreaker.recordSuccess(host)
                        val items = parseTidalV2Items(body, if (isAlbum) "albums" else "tracks")
                        val match = selectBestTidalCandidate(items, query, isAlbum, audiophileMode)
                        val itemId = match?.id
                        if (!itemId.isNullOrEmpty()) {
                            val directUrl = if (isAlbum) "https://tidal.com/browse/album/$itemId" else "https://tidal.com/browse/track/$itemId"
                            return ResolutionOutcome.Success(directUrl)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
            return ResolutionOutcome.NotFound
        }

        if (!enableLegacyV1Search) {
            return ResolutionOutcome.NotFound
        }

        for (baseUrl in searchBaseUrls) {
            val host = if (baseUrl.contains("listen.tidal.com")) "listen.tidal.com" else "api.tidal.com"
            if (unauthorizedHostsLock.withLock { host in unauthorizedHosts }) continue
            if (!circuitBreaker.canExecute(host)) {
                anyRateLimited = true
                lastRateLimitRetryAfter = circuitBreaker.getCooldownRemainingSeconds(host)
                continue
            }

            try {
                val resp = client.get("$baseUrl?query=$encoded&limit=$limit&countryCode=$countryCode") {
                    header("x-tidal-token", effectiveToken)
                    header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) SongFlip/${EngineConfig.APP_VERSION}")
                }
                if (resp.status.value == 429) {
                    val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                    circuitBreaker.recordRateLimit(host, retryAfter)
                    anyRateLimited = true
                    lastRateLimitRetryAfter = retryAfter
                    continue
                }
                if (resp.status.value in setOf(401, 403, 404, 410)) {
                    unauthorizedHostsLock.withLock { unauthorizedHosts.add(host) }
                    continue
                }
                if (resp.status.isSuccess()) {
                    val body = resp.bodyAsText()
                    if (body.isBlank()) continue
                    if (body.trimStart().startsWith("<")) {
                        unauthorizedHostsLock.withLock { unauthorizedHosts.add(host) }
                        continue
                    }
                    circuitBreaker.recordSuccess(host)
                    val parsed = json.decodeFromString<TidalSearchResponse>(body)
                    val container = if (isAlbum) parsed.albums else parsed.tracks
                    val items = container?.items ?: emptyList()
                    if (items.isEmpty()) continue

                    val validItem = selectBestTidalCandidate(items, query, isAlbum, audiophileMode)

                    if (validItem != null) {
                        val itemId = validItem.id
                        if (!itemId.isNullOrEmpty()) {
                            val directUrl = if (isAlbum) "https://tidal.com/browse/album/$itemId" else "https://tidal.com/browse/track/$itemId"
                            return ResolutionOutcome.Success(directUrl)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }

        if (anyRateLimited) {
            return ResolutionOutcome.RateLimited(host = "tidal", retryAfterSeconds = lastRateLimitRetryAfter ?: 300L)
        }

        return ResolutionOutcome.NotFound
    }

    private fun selectBestTidalCandidate(
        items: List<TidalItem>,
        query: String,
        isAlbum: Boolean,
        audiophileMode: Boolean
    ): TidalItem? {
        if (items.isEmpty()) return null
        return if (audiophileMode) {
            items
                .map { item ->
                    val candidateTitle = item.title ?: item.name
                    val candidateArtist = item.artist?.name ?: item.artists.firstOrNull()?.name
                    val tags = item.mediaMetadata?.tags ?: emptyList()
                    val qualityUpper = (item.audioQuality ?: "").uppercase()
                    val isHiRes = tags.any { it.contains("HIRES", ignoreCase = true) || it.equals("MQA", ignoreCase = true) } ||
                        qualityUpper.contains("HI_RES")
                    val isLossless = isHiRes || tags.any { it.contains("LOSSLESS", ignoreCase = true) } ||
                        qualityUpper == "LOSSLESS"
                    val isSpatial = item.audioModes.any { it.contains("ATMOS", ignoreCase = true) || it.contains("360", ignoreCase = true) } ||
                        tags.any { it.contains("ATMOS", ignoreCase = true) || it.contains("360", ignoreCase = true) }

                    val baseScore = ResolverUtils.scoreAudiophileCandidate(
                        query = query,
                        candidateArtist = candidateArtist,
                        candidateTitle = candidateTitle,
                        candidateVersion = item.version,
                        albumTitle = item.album?.title,
                        isHiRes = isHiRes,
                        isLossless = isLossless,
                        isSpatialOrAtmos = isSpatial
                    )
                    val popBonus = ((item.popularity ?: 0).coerceIn(0, 100)) / 10
                    item to (if (baseScore == Int.MIN_VALUE) Int.MIN_VALUE else baseScore + popBonus)
                }
                .filter { it.second > Int.MIN_VALUE }
                .maxByOrNull { it.second }
                ?.first
        } else {
            ResolverUtils.findBestCandidate(
                candidates = items,
                query = query,
                isAlbum = isAlbum,
                getArtist = { it.artist?.name ?: it.artists.firstOrNull()?.name },
                getTitle = { it.title ?: it.name },
                getVersion = { it.version },
                getAlbumTitle = { it.album?.title }
            )
        }
    }

    override suspend fun resolveArtist(artistName: String): String? {
        val encoded = artistName.encodeURLParameter()
        val countryCode = getCountryCode()
        val bearerToken = bearerTokenProvider()?.takeIf { it.isNotBlank() }
        if (bearerToken != null) {
            val host = "openapi.tidal.com"
            if (circuitBreaker.canExecute(host)) {
                try {
                    val v2Url = "https://openapi.tidal.com/v2/searchResults?filter%5Bquery%5D=$encoded&countryCode=$countryCode&include=artists"
                    val resp = client.get(v2Url) {
                        header("Authorization", "Bearer $bearerToken")
                        header("Accept", "application/vnd.api+json")
                        header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) SongFlip/${EngineConfig.APP_VERSION}")
                    }
                    if (resp.status.value == 429) {
                        val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                        circuitBreaker.recordRateLimit(host, retryAfter)
                    } else if (resp.status.isSuccess()) {
                        val body = resp.bodyAsText()
                        if (body.isNotBlank()) {
                            circuitBreaker.recordSuccess(host)
                            val items = parseTidalV2Items(body, "artists")
                            val best = items
                                .filter { ResolverUtils.isArtistNameMatch(it.name ?: "", artistName) }
                                .maxByOrNull { it.popularity ?: 0 }
                            if (!best?.id.isNullOrEmpty()) {
                                return "https://tidal.com/artist/${best?.id}"
                            }
                        }
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                }
            }
            return null
        }
        if (!enableLegacyV1Search) {
            return null
        }

        val effectiveToken = if (tidalAppToken != DynamicTokenRegistry.DEFAULT_TIDAL_TOKEN) {
            tidalAppToken
        } else {
            tokenProvider()
        }

        for (baseUrl in searchBaseUrls) {
            val host = if (baseUrl.contains("listen.tidal.com")) "listen.tidal.com" else "api.tidal.com"
            if (unauthorizedHostsLock.withLock { host in unauthorizedHosts }) continue
            if (!circuitBreaker.canExecute(host)) continue

            try {
                val resp = client.get("$baseUrl?query=$encoded&limit=10&countryCode=$countryCode") {
                    header("x-tidal-token", effectiveToken)
                    header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) SongFlip/${EngineConfig.APP_VERSION}")
                }
                if (resp.status.value == 429) {
                    val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                    circuitBreaker.recordRateLimit(host, retryAfter)
                    continue
                }
                if (resp.status.value in setOf(401, 403, 404, 410)) {
                    unauthorizedHostsLock.withLock { unauthorizedHosts.add(host) }
                    continue
                }
                if (resp.status.isSuccess()) {
                    val body = resp.bodyAsText()
                    if (body.isBlank()) continue
                    if (body.trimStart().startsWith("<")) {
                        unauthorizedHostsLock.withLock { unauthorizedHosts.add(host) }
                        continue
                    }
                    circuitBreaker.recordSuccess(host)
                    val parsed = json.decodeFromString<TidalSearchResponse>(body)
                    val items = parsed.artists?.items
                    if (!items.isNullOrEmpty()) {
                        var bestId: String? = null
                        var maxPop = -1
                        for (item in items) {
                            val name = item.name ?: ""
                            if (ResolverUtils.isArtistNameMatch(name, artistName)) {
                                val pop = item.popularity ?: 0
                                if (pop > maxPop) {
                                    maxPop = pop
                                    bestId = item.id
                                }
                            }
                        }
                        if (!bestId.isNullOrEmpty()) {
                            return "https://tidal.com/artist/$bestId"
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
            }
        }
        return null
    }
}
