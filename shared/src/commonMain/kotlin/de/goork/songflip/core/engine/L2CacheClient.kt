package de.goork.songflip.core.engine

import de.goork.songflip.core.engine.resilience.ResolutionOutcome
import de.goork.songflip.core.engine.resolvers.PlatformResolver
import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.core.util.SongFlipLogger
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.timeout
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Handles communication with the SongFlip L2 server-side edge cache (/resolve & /ingest).
 */
class L2CacheClient(
    private val client: HttpClient,
    private val json: Json,
    private val backgroundScope: CoroutineScope
) {
    fun pingCacheIngestAsync(
        originalUrl: String,
        targetUrl: String,
        targetPlatform: String,
        title: String?,
        artist: String?,
        isAlbum: Boolean,
        links: Map<String, String>? = null
    ) {
        if (originalUrl.isBlank() || targetUrl.isBlank()) return
        // Only ingest verified direct platform mappings with complete metadata and at least 3 platform links.
        if (targetPlatform.endsWith("_search") || targetPlatform.endsWith("_artist") || targetPlatform.endsWith("_fallback")) return
        if (UrlUtils.isSearchUrl(targetUrl) || UrlUtils.isSearchUrl(originalUrl)) return
        if (title.isNullOrBlank() || artist.isNullOrBlank()) return
        if (links == null || links.size < 3) return
        val ingestBase = EngineConfig.backendCacheBaseUrl
        if (ingestBase.isBlank()) return

        backgroundScope.launch {
            try {
                val jsonPayload = buildJsonObject {
                    put("originalUrl", originalUrl)
                }.toString()

                client.post("$ingestBase/ingest") {
                    header("Content-Type", "application/json")
                    header("x-web-client", "songflip-app")
                    header("x-app-version", EngineConfig.APP_VERSION)
                    setBody(jsonPayload)
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                // Background ingestion is non-blocking and best-effort, but log for diagnostics
                SongFlipLogger.w("L2CacheClient", "Background cache ingest failed for $originalUrl: ${t.message}", t)
            }
        }
    }

    suspend fun queryL2ServerCache(
        canonicalUrl: String,
        targetPlatformKey: String,
        authToken: String,
        forceRefresh: Boolean = false,
        platformResolvers: Map<String, PlatformResolver> = emptyMap(),
        countryCode: String = ""
    ): ResolutionResult.Success? {
        if (authToken.isBlank()) return null
        val encodedUrl = canonicalUrl.encodeURLParameter()
        val platformParam = "&platform=${targetPlatformKey.encodeURLParameter()}"
        val cleanCountry = countryCode.trim().uppercase()
        val countryParam = if (cleanCountry.length == 2 && cleanCountry.all(Char::isLetter)) {
            "&country=${cleanCountry.encodeURLParameter()}"
        } else {
            ""
        }
        val refreshParam = if (forceRefresh) "&force_refresh=true" else ""
        val endpoints = EngineConfig.buildBackendEndpoints("/resolve?url=$encodedUrl$platformParam$countryParam$refreshParam")
        if (endpoints.isEmpty()) return null

        for (endpoint in endpoints) {
            try {
                val resp = client.get(endpoint) {
                    header("Authorization", "Bearer $authToken")
                    header("Accept", "application/json")
                    if (client.pluginOrNull(HttpTimeout) != null) {
                        timeout {
                            requestTimeoutMillis = 2_500L
                            connectTimeoutMillis = 2_000L
                            socketTimeoutMillis = 2_500L
                        }
                    }
                }
                if (resp.status.isSuccess()) {
                    val body = resp.bodyAsText()
                    val root = json.parseToJsonElement(body).jsonObject
                    if (root["status"]?.jsonPrimitive?.content == "success") {
                        val item = root["item"]?.jsonObject
                        if (item != null) {
                            val title = item["title"]?.jsonPrimitive?.content?.ifBlank { null }
                            val artist = item["artist"]?.jsonPrimitive?.content?.ifBlank { null }
                            val isAlbum = item["isAlbum"]?.jsonPrimitive?.booleanOrNull ?: false
                            val links = item["links"]?.jsonObject
                            val thumbnailUrl = item["thumbnailUrl"]?.jsonPrimitive?.content?.ifBlank { null }
                                ?: root["thumbnailUrl"]?.jsonPrimitive?.content?.ifBlank { null }

                            val rawTarget = when (targetPlatformKey) {
                                "spotify" -> links?.get("spotify")?.jsonPrimitive?.content
                                "appleMusic" -> links?.get("appleMusic")?.jsonPrimitive?.content
                                "youtubeMusic" -> links?.get("youtubeMusic")?.jsonPrimitive?.content ?: links?.get("youtube")?.jsonPrimitive?.content
                                "deezer" -> links?.get("deezer")?.jsonPrimitive?.content
                                "tidal" -> links?.get("tidal")?.jsonPrimitive?.content
                                "amazonMusic" -> links?.get("amazonMusic")?.jsonPrimitive?.content
                                else -> links?.get(targetPlatformKey)?.jsonPrimitive?.content
                            }

                            if (!rawTarget.isNullOrBlank()) {
                                val searchFallbackQuery = UrlUtils.extractSearchQuery(rawTarget)
                                val upgradedDirectUrl = if (searchFallbackQuery != null) {
                                    val candidateQuery = if (!title.isNullOrBlank()) {
                                        if (!artist.isNullOrBlank() && !title.contains(artist, ignoreCase = true)) {
                                            "$artist $title"
                                        } else {
                                            title
                                        }
                                    } else {
                                        searchFallbackQuery
                                    }
                                    val cleanQuery = UrlUtils.cleanSearchQuery(candidateQuery)
                                    val resolver = platformResolvers[targetPlatformKey]
                                    val outcome = when {
                                        resolver == null -> null
                                        isAlbum -> resolver.resolveAlbumDetailed(cleanQuery, audiophileMode = false)
                                        else -> resolver.resolveTrackDetailed(cleanQuery, audiophileMode = false)
                                    }
                                    when (outcome) {
                                        is ResolutionOutcome.Success -> outcome.data.takeIf { !UrlUtils.isSearchUrl(it) }
                                        is ResolutionOutcome.RateLimited -> {
                                            SongFlipLogger.w("L2CacheClient", "Direct upgrade rate-limited for $targetPlatformKey")
                                            null
                                        }
                                        else -> null
                                    }
                                } else null

                                val effectiveRawTarget = upgradedDirectUrl ?: rawTarget
                                val isStillSearchFallback = upgradedDirectUrl == null && searchFallbackQuery != null
                                val formatted = UrlUtils.formatTargetUrl(effectiveRawTarget, targetPlatformKey)
                                if (!UrlUtils.isSafeTargetUrl(formatted)) {
                                    SongFlipLogger.w("L2CacheClient", "Rejected unsafe targetUrl from backend cache: $formatted")
                                    continue
                                }
                                val nativeUri = UrlUtils.toNativeAppUri(formatted, targetPlatformKey)
                                val safeNativeUri = if (nativeUri.isNotBlank() && UrlUtils.isSafeNativeAppUri(nativeUri)) nativeUri else null
                                return ResolutionResult.Success(
                                    targetUrl = formatted,
                                    platform = if (isStillSearchFallback) "${targetPlatformKey}_search" else targetPlatformKey,
                                    title = title,
                                    artist = artist,
                                    isAlbum = isAlbum,
                                    nativeAppUri = safeNativeUri,
                                    thumbnailUrl = thumbnailUrl
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                SongFlipLogger.w("L2CacheClient", "L2 cache query failed for $endpoint: ${e.message}")
            }
        }
        return null
    }

    /**
     * Ensures a universal `/s/<id>` WebShare entry exists in the backend L2 cache.
     * Tries authenticated `/resolve?platform=universal` first (when [authToken] is present)
     * and falls back to public `POST /ingest` so share links never 404 even for Free users or
     * transient token/redirect failures.
     */
    suspend fun warmupUniversalWebShare(
        canonicalUrl: String,
        authToken: String = ""
    ): Boolean {
        val cleanUrl = canonicalUrl.trim()
        if (cleanUrl.isBlank() || UrlUtils.isSearchUrl(cleanUrl)) return false

        if (authToken.isNotBlank()) {
            val encodedUrl = cleanUrl.encodeURLParameter()
            val endpoints = EngineConfig.buildBackendEndpoints("/resolve?url=$encodedUrl&platform=universal")
            for (endpoint in endpoints) {
                try {
                    val resp = client.get(endpoint) {
                        header("Authorization", "Bearer $authToken")
                        header("Accept", "application/json")
                        if (client.pluginOrNull(HttpTimeout) != null) {
                            timeout {
                                requestTimeoutMillis = 10_000L
                                connectTimeoutMillis = 4_000L
                                socketTimeoutMillis = 10_000L
                            }
                        }
                    }
                    if (resp.status.isSuccess()) {
                        return true
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    SongFlipLogger.w("L2CacheClient", "Universal share /resolve warmup failed for $endpoint: ${e.message}")
                }
            }
        }

        val ingestBase = EngineConfig.backendCacheBaseUrl
        if (ingestBase.isBlank()) return false

        return try {
            val jsonPayload = buildJsonObject {
                put("originalUrl", cleanUrl)
            }.toString()
            val resp = client.post("$ingestBase/ingest") {
                header("Content-Type", "application/json")
                header("x-web-client", "songflip-app")
                header("x-app-version", EngineConfig.APP_VERSION)
                setBody(jsonPayload)
                if (client.pluginOrNull(HttpTimeout) != null) {
                    timeout {
                        requestTimeoutMillis = 10_000L
                        connectTimeoutMillis = 4_000L
                        socketTimeoutMillis = 10_000L
                    }
                }
            }
            resp.status.isSuccess()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongFlipLogger.w("L2CacheClient", "Universal share /ingest warmup failed for $cleanUrl: ${e.message}")
            false
        }
    }

    fun warmupUniversalWebShareAsync(
        canonicalUrl: String,
        authToken: String = ""
    ) {
        if (canonicalUrl.isBlank()) return
        backgroundScope.launch {
            warmupUniversalWebShare(canonicalUrl = canonicalUrl, authToken = authToken)
        }
    }
}
