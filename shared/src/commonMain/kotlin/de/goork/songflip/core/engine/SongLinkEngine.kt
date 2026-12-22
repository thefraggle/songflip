package de.goork.songflip.core.engine

import de.goork.songflip.core.analytics.getSystemCountryCode
import de.goork.songflip.core.cache.LinkCache
import de.goork.songflip.core.cache.createDefaultCacheStorage
import de.goork.songflip.core.engine.resilience.ResolutionOutcome
import de.goork.songflip.core.engine.resolvers.AppleMusicResolver
import de.goork.songflip.core.engine.resolvers.DeezerResolver
import de.goork.songflip.core.engine.resolvers.PlatformResolver
import de.goork.songflip.core.engine.resolvers.QobuzResolver
import de.goork.songflip.core.engine.resolvers.SongLinkApiResolver
import de.goork.songflip.core.engine.resolvers.SoundCloudResolver
import de.goork.songflip.core.engine.resolvers.SpotifyResolver
import de.goork.songflip.core.engine.resolvers.TidalResolver
import de.goork.songflip.core.engine.resolvers.YouTubeMusicResolver
import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.core.util.SongFlipLogger
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import de.goork.songflip.core.util.PlatformLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class SongLinkEngine(
    private val client: HttpClient = createPlatformHttpClient(),
    val cache: LinkCache = LinkCache(storage = createDefaultCacheStorage())
) {
    constructor() : this(createPlatformHttpClient(), LinkCache(storage = createDefaultCacheStorage()))

    companion object {
        val shared: SongLinkEngine by lazy { SongLinkEngine() }
        private val AUDIOPHILE_PLATFORMS = setOf("tidal", "qobuz", "appleMusic", "deezer")
        private val BRIDGEABLE_PLATFORMS = setOf("spotify", "tidal", "amazonMusic")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    // Platform Resolver Strategies
    private val appleMusicResolver = AppleMusicResolver(client, json, countryCodeProvider = { getSystemCountryCode() })
    private val deezerResolver = DeezerResolver(client, json)
    private val tidalResolver = TidalResolver(client, json, countryCodeProvider = { getSystemCountryCode() })
    private val youTubeMusicResolver = YouTubeMusicResolver(client)
    private val spotifyResolver = SpotifyResolver(client, json)
    private val qobuzResolver = QobuzResolver(client, json)
    private val soundCloudResolver = SoundCloudResolver(client)

    private val platformResolvers: Map<String, PlatformResolver> = mapOf(
        "youtubeMusic" to youTubeMusicResolver,
        "appleMusic" to appleMusicResolver,
        "deezer" to deezerResolver,
        "tidal" to tidalResolver,
        "spotify" to spotifyResolver,
        "qobuz" to qobuzResolver,
        "soundcloud" to soundCloudResolver
    )

    private val metadataExtractor = MetadataExtractor(
        client = client,
        json = json,
        appleMusicResolver = appleMusicResolver,
        deezerResolver = deezerResolver,
        youTubeMusicResolver = youTubeMusicResolver,
        spotifyResolver = spotifyResolver,
        qobuzResolver = qobuzResolver
    )

    private val shortLinkResolver = ShortLinkResolver(client) { metadataExtractor.resolveShazamToAppleMusic(it) }

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val l2CacheClient = L2CacheClient(client, json, backgroundScope)

    private val podcastResolver = PodcastResolver(client, json, cache)

    @Throws(CancellationException::class, Throwable::class)
    suspend fun resolveTargetUrl(
        inputUrl: String,
        targetPlatformKey: String = "youtubeMusic",
        customApiUrl: String = "",
        customApiToken: String = ""
    ): ResolutionResult {
        return resolveTargetUrl(
            inputUrl = inputUrl,
            targetPlatformKey = targetPlatformKey,
            customApiUrl = customApiUrl,
            customApiToken = customApiToken,
            isPro = false,
            authToken = "",
            isPrefetch = false,
            forceRefresh = false
        )
    }

    suspend fun resolveTargetUrl(
        inputUrl: String,
        targetPlatformKey: String,
        customApiUrl: String,
        customApiToken: String,
        forceRefresh: Boolean
    ): ResolutionResult {
        return resolveTargetUrl(
            inputUrl = inputUrl,
            targetPlatformKey = targetPlatformKey,
            customApiUrl = customApiUrl,
            customApiToken = customApiToken,
            isPro = false,
            authToken = "",
            isPrefetch = false,
            forceRefresh = forceRefresh
        )
    }

    suspend fun forceRefreshTargetUrl(
        inputUrl: String,
        targetPlatformKey: String = "youtubeMusic",
        customApiUrl: String = "",
        customApiToken: String = "",
        isPro: Boolean = false,
        authToken: String = "",
        audiophileMode: Boolean = false
    ): ResolutionResult {
        return resolveTargetUrl(
            inputUrl = inputUrl,
            targetPlatformKey = targetPlatformKey,
            customApiUrl = customApiUrl,
            customApiToken = customApiToken,
            isPro = isPro,
            authToken = authToken,
            isPrefetch = false,
            forceRefresh = true,
            audiophileMode = audiophileMode
        )
    }

    suspend fun resolveTargetUrl(
        inputUrl: String,
        targetPlatformKey: String,
        customApiUrl: String,
        customApiToken: String,
        isPro: Boolean,
        authToken: String,
        isPrefetch: Boolean,
        forceRefresh: Boolean
    ): ResolutionResult {
        return resolveTargetUrl(
            inputUrl = inputUrl,
            targetPlatformKey = targetPlatformKey,
            customApiUrl = customApiUrl,
            customApiToken = customApiToken,
            isPro = isPro,
            authToken = authToken,
            isPrefetch = isPrefetch,
            forceRefresh = forceRefresh,
            audiophileMode = false
        )
    }

    @Throws(CancellationException::class, Throwable::class)
    suspend fun prefetch(
        inputUrl: String,
        targetPlatformKey: String = "youtubeMusic",
        isPro: Boolean = false,
        authToken: String = ""
    ) {
        val cleanUrl = UrlUtils.extractCleanUrl(inputUrl) ?: return
        val resolvedUrl = if (UrlUtils.isShortLinkDomain(cleanUrl)) {
            resolveCanonicalUrl(cleanUrl)
        } else {
            cleanUrl
        }
        val canonicalUrl = UrlUtils.normalizeUrl(resolvedUrl)
        val now = getCurrentTimeMillis()
        if (cache.get(canonicalUrl, targetPlatformKey, now) != null) return
        try {
            resolveTargetUrl(
                inputUrl = canonicalUrl,
                targetPlatformKey = targetPlatformKey,
                isPro = isPro,
                authToken = authToken,
                isPrefetch = true
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongFlipLogger.d("SongLinkEngine", "Prefetch failed for $canonicalUrl: ${e.message}")
        }
    }

    suspend fun queryL2ServerCache(
        canonicalUrl: String,
        targetPlatformKey: String,
        authToken: String,
        forceRefresh: Boolean = false
    ): ResolutionResult.Success? = l2CacheClient.queryL2ServerCache(
        canonicalUrl = canonicalUrl,
        targetPlatformKey = targetPlatformKey,
        authToken = authToken,
        forceRefresh = forceRefresh,
        platformResolvers = platformResolvers,
        countryCode = getSystemCountryCode()
    )

    suspend fun warmupUniversalWebShare(
        rawUrl: String,
        authToken: String = ""
    ): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val canonical = if (UrlUtils.isShortLinkDomain(trimmed)) {
            resolveCanonicalUrl(trimmed)
        } else {
            trimmed
        }
        return l2CacheClient.warmupUniversalWebShare(
            canonicalUrl = canonical,
            authToken = authToken
        )
    }

    fun warmupUniversalWebShareAsync(
        rawUrl: String,
        authToken: String = ""
    ) {
        if (rawUrl.isBlank()) return
        backgroundScope.launch {
            try {
                warmupUniversalWebShare(rawUrl = rawUrl, authToken = authToken)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                SongFlipLogger.w("SongLinkEngine", "Universal share warmup failed for $rawUrl: ${e.message}")
            }
        }
    }

    @Throws(CancellationException::class, Throwable::class)
    suspend fun resolveTargetUrl(
        inputUrl: String,
        targetPlatformKey: String,
        customApiUrl: String = "",
        customApiToken: String = "",
        isPro: Boolean = false,
        authToken: String = "",
        isPrefetch: Boolean = false,
        forceRefresh: Boolean = false,
        audiophileMode: Boolean = false
    ): ResolutionResult {
        val effectiveAudiophile = isPro && audiophileMode && targetPlatformKey in AUDIOPHILE_PLATFORMS
        try {
            // 1. Extract clean URL
            val cleanUrl = UrlUtils.extractCleanUrl(inputUrl)
                ?: return ResolutionResult.Error("No valid URL found in input", errorReason = "invalid_url")

            // 2. Custom API / Webhook (if configured)
            if (customApiUrl.isNotBlank()) {
                val customResult = queryCustomApi(customApiUrl, customApiToken, cleanUrl, targetPlatformKey)
                if (customResult != null) {
                    val formatted = UrlUtils.formatTargetUrl(customResult, targetPlatformKey)
                    val rawNativeUri = UrlUtils.toNativeAppUri(formatted, targetPlatformKey)
                    val nativeUri = rawNativeUri.takeIf { UrlUtils.isSafeNativeAppUri(it) }
                    return ResolutionResult.Success(
                        targetUrl = formatted,
                        platform = "custom_api",
                        nativeAppUri = nativeUri
                    )
                }
            }

            // 3. Resolve short links
            val resolvedUrl = if (UrlUtils.isShortLinkDomain(cleanUrl)) {
                resolveCanonicalUrl(cleanUrl)
            } else {
                cleanUrl
            }
            val canonicalUrl = UrlUtils.normalizeUrl(resolvedUrl)

            // Fast-fail for foreign non-music domains (e.g. TikTok, Instagram Reels, generic websites) (#132)
            if (!UrlUtils.isSupportedMusicOrAggregatorUrl(canonicalUrl)) {
                val knownUnsupportedService = UrlUtils.detectUnsupportedKnownMusicService(canonicalUrl)
                return ResolutionResult.UnsupportedEntity(
                    originalUrl = canonicalUrl,
                    platform = knownUnsupportedService ?: "unknown",
                    entityType = if (knownUnsupportedService != null) "unsupported_music_service" else "unsupported_domain",
                    message = knownUnsupportedService ?: "UNSUPPORTED_DOMAIN"
                )
            }

            // Playlist links cannot be converted 1:1 in background
            if (UrlUtils.isPlaylistUrl(canonicalUrl)) {
                val platformKey = UrlUtils.detectPlatform(canonicalUrl)?.key ?: "unknown"
                return ResolutionResult.Playlist(
                    originalUrl = canonicalUrl,
                    platform = platformKey,
                    message = "PLAYLIST_NOT_SUPPORTED"
                )
            }

            // Audiobook links cannot be converted due to DRM and platform barriers
            if (UrlUtils.isAudiobookUrl(canonicalUrl)) {
                val platformKey = UrlUtils.detectPlatform(canonicalUrl)?.key ?: "unknown"
                return ResolutionResult.PodcastOrAudiobook(
                    originalUrl = canonicalUrl,
                    platform = platformKey,
                    isAudiobook = true,
                    message = "AUDIOBOOK_NOT_SUPPORTED"
                )
            }

            // Dynamic Podcast Resolution (Issue #31)
            if (UrlUtils.isPodcastUrl(canonicalUrl)) {
                return podcastResolver.resolvePodcast(canonicalUrl, targetPlatformKey, isPrefetch, forceRefresh)
            }

            // Social & Session links (Spotify Blend, Jam, Live, User profile) cannot be converted 1:1
            if (UrlUtils.isSocialOrSessionUrl(canonicalUrl)) {
                val platformKey = UrlUtils.detectPlatform(canonicalUrl)?.key ?: "unknown"
                return ResolutionResult.UnsupportedEntity(
                    originalUrl = canonicalUrl,
                    platform = platformKey,
                    entityType = "social_session",
                    message = "SOCIAL_SESSION_NOT_SUPPORTED"
                )
            }

            // Non-convertible platform navigation pages (e.g. open.spotify.com/, /wrapped, /home, /concert)
            if (UrlUtils.isNonConvertiblePlatformNavigationUrl(canonicalUrl)) {
                val platformKey = UrlUtils.detectPlatform(canonicalUrl)?.key ?: "unknown"
                return ResolutionResult.UnsupportedEntity(
                    originalUrl = canonicalUrl,
                    platform = platformKey,
                    entityType = "platform_navigation",
                    message = "PLATFORM_NAVIGATION_NOT_SUPPORTED"
                )
            }

            // Spotify Pre-Releases (Unreleased albums/singles with countdown)
            if (UrlUtils.isPreReleaseUrl(canonicalUrl)) {
                if (targetPlatformKey == "spotify") {
                    val nativeUri = UrlUtils.toNativeSpotifyUri(canonicalUrl)
                    return ResolutionResult.Success(
                        targetUrl = canonicalUrl,
                        platform = "spotify",
                        isAlbum = true,
                        nativeAppUri = nativeUri
                    )
                }
                val info = spotifyResolver.extractPreReleaseInfo(canonicalUrl)
                val title = info.title
                val artist = info.artist
                val query = listOfNotNull(artist, title).joinToString(" ").ifBlank { "music" }
                val targetSearchUrl = UrlUtils.buildSearchUrl(query, targetPlatformKey)
                val nativeSpotifyUri = UrlUtils.toNativeSpotifyUri(canonicalUrl)
                return ResolutionResult.PreRelease(
                    originalUrl = canonicalUrl,
                    platform = targetPlatformKey,
                    title = title,
                    artist = artist,
                    targetSearchUrl = targetSearchUrl,
                    nativeSpotifyUri = nativeSpotifyUri,
                    message = "PRE_RELEASE_NOT_YET_AVAILABLE"
                )
            }

            val isExplicitTrackUrl = UrlUtils.hasAppleMusicTrackId(canonicalUrl) || canonicalUrl.contains("/song/") || canonicalUrl.contains("/track/")
            val isExplicitAlbumUrl = !isExplicitTrackUrl && UrlUtils.isAlbumUrl(canonicalUrl)
            val now = getCurrentTimeMillis()

            if (!forceRefresh) {
                // 4. L1 Cache Lookup (< 5ms). On forceRefresh we skip the cache read to resolve freshly
                // from upstream, while preserving existing history and favorite flags (#171).
                // Self-healing: skip stale Qobuz search fallbacks cached on www.qobuz.com and stale
                // *_search entries for bridgeable platforms (spotify/tidal/amazonMusic) so they re-resolve.
                val cached = cache.get(canonicalUrl, targetPlatformKey, now)
                val isStaleBridgeableSearch = cached != null &&
                    cached.platform.endsWith("_search") &&
                    targetPlatformKey in BRIDGEABLE_PLATFORMS
                if (cached != null && !cached.targetUrl.contains("www.qobuz.com/") && !isStaleBridgeableSearch) {
                    if (!isPrefetch) {
                        cache.markAsHistory(canonicalUrl, targetPlatformKey, now)
                    }
                    return cached.copy(isCacheHit = true)
                }
            }

            // 4.2. Search URL Resolution (Spotify, Apple Music, YouTube, Deezer, Tidal search links)
            val searchQuery = UrlUtils.extractSearchQuery(canonicalUrl)
            if (searchQuery != null) {
                val directUrl = resolveDirectPlatformUrl(searchQuery, targetPlatformKey, isAlbum = false, audiophileMode = effectiveAudiophile)
                if (directUrl == null && isPro && authToken.isNotBlank()) {
                    val l2Direct = queryL2ServerCache(canonicalUrl, targetPlatformKey, authToken, forceRefresh)
                        ?.takeIf { !UrlUtils.isSearchUrl(it.targetUrl) && !it.platform.endsWith("_search") }
                    if (l2Direct != null) {
                        cache.put(canonicalUrl, targetPlatformKey, l2Direct, now, isHistory = !isPrefetch)
                        return l2Direct
                    }
                }
                val finalTargetUrl = directUrl ?: UrlUtils.buildSearchUrl(searchQuery, targetPlatformKey)
                val nativeUri = UrlUtils.toNativeAppUri(finalTargetUrl, targetPlatformKey)
                val result = ResolutionResult.Success(
                    targetUrl = finalTargetUrl,
                    platform = if (directUrl != null) targetPlatformKey else "${targetPlatformKey}_search",
                    title = searchQuery,
                    artist = null,
                    isAlbum = false,
                    nativeAppUri = nativeUri
                )
                cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                return result
            }

            // 4.5. L2 Server Cache (PRO Feature - < 30ms; bypassed in audiophile mode only when the client
            // has a working unauthenticated/tokenized catalog API — Tidal v1 is retired, so backend /resolve
            // with Tidal OpenAPI v2 stays enabled when no client Tidal bearer token is configured).
            var l2SearchFallback: ResolutionResult.Success? = null
            val allowL2Lookup = isPro && authToken.isNotBlank() && (
                !effectiveAudiophile ||
                    (targetPlatformKey == "tidal" && de.goork.songflip.core.engine.resilience.DynamicTokenRegistry.getTidalBearerToken().isNullOrBlank())
                )
            if (allowL2Lookup) {
                val l2Result = queryL2ServerCache(canonicalUrl, targetPlatformKey, authToken, forceRefresh)
                if (l2Result != null) {
                    val isSearchFallback = UrlUtils.isSearchUrl(l2Result.targetUrl) || l2Result.platform.endsWith("_search")
                    if (!isSearchFallback) {
                        if (effectiveAudiophile && !l2Result.title.isNullOrBlank()) {
                            val rawQ = if (!l2Result.artist.isNullOrBlank() && !l2Result.title.contains(l2Result.artist, ignoreCase = true)) {
                                "${l2Result.artist} ${l2Result.title}"
                            } else {
                                l2Result.title
                            }
                            val upgraded = resolveDirectPlatformUrl(
                                query = UrlUtils.cleanSearchQuery(rawQ),
                                targetPlatformKey = targetPlatformKey,
                                isAlbum = l2Result.isAlbum,
                                audiophileMode = true,
                                allowCrossPlatformBridge = false
                            )
                            val finalUrl = if (upgraded != null) UrlUtils.formatTargetUrl(upgraded, targetPlatformKey) else l2Result.targetUrl
                            val finalResult = l2Result.copy(
                                targetUrl = finalUrl,
                                nativeAppUri = UrlUtils.toNativeAppUri(finalUrl, targetPlatformKey).ifBlank { null }
                            )
                            cache.put(canonicalUrl, targetPlatformKey, finalResult, now, isHistory = !isPrefetch)
                            return finalResult
                        }
                        cache.put(canonicalUrl, targetPlatformKey, l2Result, now, isHistory = !isPrefetch)
                        return l2Result
                    } else {
                        l2SearchFallback = l2Result
                    }
                }
            }

            // 5. Parallel Multi-Source Resolution with global safety timeout (#196)
            val (songLinkData, trackInfo) = withContext(Dispatchers.Default) {
                withTimeoutOrNull(9_000L) {
                    supervisorScope {
                        val songLinkDeferred = async { fetchSongLinkData(canonicalUrl) }
                        val fallbackTrackDeferred = async {
                            extractTrackInfo(canonicalUrl)
                                ?: if (resolvedUrl != canonicalUrl) extractTrackInfo(resolvedUrl) else null
                        }
                        val sld = try { songLinkDeferred.await() } catch (e: Exception) { if (e is CancellationException) throw e; null }
                        val ti = try { fallbackTrackDeferred.await() } catch (e: Exception) { if (e is CancellationException) throw e; null }
                        Pair(sld, ti)
                    }
                }
            } ?: Pair(null, null)

            if (songLinkData != null) {
                // If the user requested an explicit track (e.g. Apple Music with ?i=...), but song.link mapped it to the whole album:
                if (isExplicitTrackUrl && songLinkData.isAlbum) {
                    val resolvedQuery = trackInfo ?: if (songLinkData.artist.isNotEmpty() && !songLinkData.title.contains(songLinkData.artist, ignoreCase = true)) {
                        "${songLinkData.artist} ${songLinkData.title}"
                    } else {
                        songLinkData.title
                    }
                    val directTrackUrl = resolveDirectPlatformUrl(resolvedQuery, targetPlatformKey, isAlbum = false, audiophileMode = effectiveAudiophile)
                    val finalTargetUrl = directTrackUrl ?: UrlUtils.buildSearchUrl(resolvedQuery, targetPlatformKey)
                    val nativeUri = UrlUtils.toNativeAppUri(finalTargetUrl, targetPlatformKey)
                    val result = ResolutionResult.Success(
                        targetUrl = finalTargetUrl,
                        platform = if (directTrackUrl != null) targetPlatformKey else "${targetPlatformKey}_search",
                        title = trackInfo ?: songLinkData.title.ifEmpty { null },
                        artist = songLinkData.artist.ifEmpty { null },
                        isAlbum = false,
                        nativeAppUri = nativeUri,
                        thumbnailUrl = songLinkData.thumbnailUrl
                    )
                    cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                    l2CacheClient.pingCacheIngestAsync(
                        originalUrl = canonicalUrl,
                        targetUrl = finalTargetUrl,
                        targetPlatform = result.platform,
                        title = result.title,
                        artist = result.artist,
                        isAlbum = false,
                        links = songLinkData.links
                    )
                    return result
                }

                val directUrl = songLinkData.links[targetPlatformKey]
                    ?: if (targetPlatformKey == "youtubeMusic") songLinkData.links["youtube"] else null

                val isAlbum = if (isExplicitTrackUrl) false else (songLinkData.isAlbum || isExplicitAlbumUrl)

                // Audiophile Quality Matcher (#85): When enabled for Pro users on Tidal/Qobuz/Apple Music/Deezer,
                // evaluate target catalog candidates to prefer Hi-Res / Lossless / Atmos studio masters over Radio Edits & Compilations.
                val audiophileUpgradedUrl = if (effectiveAudiophile && songLinkData.title.isNotEmpty()) {
                    val rawQuery = if (songLinkData.artist.isNotEmpty() && !songLinkData.title.contains(songLinkData.artist, ignoreCase = true)) {
                        "${songLinkData.artist} ${songLinkData.title}"
                    } else {
                        songLinkData.title
                    }
                    val cleanQuery = UrlUtils.cleanSearchQuery(rawQuery)
                    resolveDirectPlatformUrl(
                        query = cleanQuery,
                        targetPlatformKey = targetPlatformKey,
                        isAlbum = isAlbum,
                        audiophileMode = true,
                        allowCrossPlatformBridge = directUrl.isNullOrEmpty()
                    )
                } else null

                val effectiveDirectUrl = audiophileUpgradedUrl ?: directUrl

                if (!effectiveDirectUrl.isNullOrEmpty()) {
                    val isAlbumPlaylist = effectiveDirectUrl.contains("playlist?list=") || effectiveDirectUrl.contains("/playlist/") || effectiveDirectUrl.contains("/album/") || effectiveDirectUrl.contains("/albums/")
                    if (isExplicitTrackUrl && isAlbumPlaylist) {
                        val trackQuery = if (songLinkData.artist.isNotEmpty() && !songLinkData.title.contains(songLinkData.artist, ignoreCase = true)) {
                            "${songLinkData.artist} ${songLinkData.title}"
                        } else {
                            songLinkData.title
                        }
                        val resolvedDirectUrl = resolveDirectPlatformUrl(trackQuery, targetPlatformKey, isAlbum = false, audiophileMode = effectiveAudiophile)
                        if (resolvedDirectUrl != null) {
                            val nativeUri = UrlUtils.toNativeAppUri(resolvedDirectUrl, targetPlatformKey)
                            val result = ResolutionResult.Success(
                                targetUrl = resolvedDirectUrl,
                                platform = targetPlatformKey,
                                title = songLinkData.title.ifEmpty { null },
                                artist = songLinkData.artist.ifEmpty { null },
                                isAlbum = false,
                                nativeAppUri = nativeUri,
                                thumbnailUrl = songLinkData.thumbnailUrl
                            )
                            cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                            l2CacheClient.pingCacheIngestAsync(
                                originalUrl = canonicalUrl,
                                targetUrl = resolvedDirectUrl,
                                targetPlatform = targetPlatformKey,
                                title = songLinkData.title.ifEmpty { null },
                                artist = songLinkData.artist.ifEmpty { null },
                                isAlbum = false,
                                links = songLinkData.links
                            )
                            return result
                        }
                    }

                    val formatted = UrlUtils.formatTargetUrl(effectiveDirectUrl, targetPlatformKey)
                    val nativeUri = UrlUtils.toNativeAppUri(formatted, targetPlatformKey)
                    val result = ResolutionResult.Success(
                        targetUrl = formatted,
                        platform = targetPlatformKey,
                        title = songLinkData.title.ifEmpty { null },
                        artist = songLinkData.artist.ifEmpty { null },
                        isAlbum = isAlbum,
                        nativeAppUri = nativeUri,
                        thumbnailUrl = songLinkData.thumbnailUrl
                    )
                    cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                    l2CacheClient.pingCacheIngestAsync(
                        originalUrl = canonicalUrl,
                        targetUrl = formatted,
                        targetPlatform = targetPlatformKey,
                        title = songLinkData.title.ifEmpty { null },
                        artist = songLinkData.artist.ifEmpty { null },
                        isAlbum = isAlbum,
                        links = songLinkData.links
                    )
                    return result
                }

                if (songLinkData.title.isNotEmpty()) {
                    val rawQuery = if (songLinkData.artist.isNotEmpty() && !songLinkData.title.contains(songLinkData.artist, ignoreCase = true)) {
                        "${songLinkData.artist} ${songLinkData.title}"
                    } else {
                        songLinkData.title
                    }
                    val cleanQuery = UrlUtils.cleanSearchQuery(rawQuery)

                    val resolvedDirectUrl = resolveDirectPlatformUrl(
                        query = cleanQuery,
                        targetPlatformKey = targetPlatformKey,
                        isAlbum = isAlbum,
                        audiophileMode = effectiveAudiophile
                    ) ?: if (cleanQuery != rawQuery) {
                        resolveDirectPlatformUrl(
                            query = rawQuery,
                            targetPlatformKey = targetPlatformKey,
                            isAlbum = isAlbum,
                            audiophileMode = effectiveAudiophile
                        )
                    } else null

                    val finalTargetUrl = resolvedDirectUrl ?: UrlUtils.buildSearchUrl(cleanQuery, targetPlatformKey)
                    val nativeUri = UrlUtils.toNativeAppUri(finalTargetUrl, targetPlatformKey)
                    val result = ResolutionResult.Success(
                        targetUrl = finalTargetUrl,
                        platform = if (resolvedDirectUrl != null) targetPlatformKey else "${targetPlatformKey}_search",
                        title = songLinkData.title.ifEmpty { null },
                        artist = songLinkData.artist.ifEmpty { null },
                        isAlbum = isAlbum,
                        nativeAppUri = nativeUri,
                        thumbnailUrl = songLinkData.thumbnailUrl
                    )
                    cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                    l2CacheClient.pingCacheIngestAsync(
                        originalUrl = canonicalUrl,
                        targetUrl = finalTargetUrl,
                        targetPlatform = result.platform,
                        title = songLinkData.title.ifEmpty { null },
                        artist = songLinkData.artist.ifEmpty { null },
                        isAlbum = isAlbum,
                        links = songLinkData.links
                    )
                    return result
                }
            }

            // 6. Fallback Metadata Extraction via OEmbed / Public APIs
            if (trackInfo != null && trackInfo.isNotBlank()) {
                val cleanTrack = UrlUtils.cleanSearchQuery(trackInfo)
                val resolvedDirectUrl = resolveDirectPlatformUrl(
                    query = cleanTrack,
                    targetPlatformKey = targetPlatformKey,
                    isAlbum = isExplicitAlbumUrl,
                    audiophileMode = effectiveAudiophile
                ) ?: if (cleanTrack != trackInfo) {
                    resolveDirectPlatformUrl(
                        query = trackInfo,
                        targetPlatformKey = targetPlatformKey,
                        isAlbum = isExplicitAlbumUrl,
                        audiophileMode = effectiveAudiophile
                    )
                } else null

                val targetUrl = resolvedDirectUrl ?: UrlUtils.buildSearchUrl(cleanTrack, targetPlatformKey)
                val platform = if (resolvedDirectUrl != null) targetPlatformKey else "${targetPlatformKey}_search"
                val nativeUri = UrlUtils.toNativeAppUri(targetUrl, targetPlatformKey)
                val result = ResolutionResult.Success(
                    targetUrl = targetUrl,
                    platform = platform,
                    title = trackInfo,
                    artist = null,
                    isAlbum = isExplicitAlbumUrl,
                    nativeAppUri = nativeUri
                )
                cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                return result
            }

            // 7. Fallback: Artist Page Detection
            val artistInfo = metadataExtractor.extractArtistInfo(canonicalUrl)
                ?: if (resolvedUrl != canonicalUrl) metadataExtractor.extractArtistInfo(resolvedUrl) else null
            if (artistInfo != null && artistInfo.isNotBlank()) {
                val directArtistUrl = resolveDirectArtistUrl(artistInfo, targetPlatformKey)
                val finalTargetUrl = directArtistUrl ?: UrlUtils.buildSearchUrl(artistInfo, targetPlatformKey)
                val nativeUri = UrlUtils.toNativeAppUri(finalTargetUrl, targetPlatformKey)
                val result = ResolutionResult.Success(
                    targetUrl = finalTargetUrl,
                    platform = if (directArtistUrl != null) targetPlatformKey else "${targetPlatformKey}_artist",
                    title = null,
                    artist = artistInfo,
                    isAlbum = false,
                    nativeAppUri = nativeUri
                )
                cache.put(canonicalUrl, targetPlatformKey, result, now, isHistory = !isPrefetch)
                return result
            }

            // 8. Fallback: Playlist Search Routing
            val playlistInfo = metadataExtractor.extractPlaylistInfo(canonicalUrl)
            if (playlistInfo != null && playlistInfo.isNotBlank()) {
                val searchUrl = UrlUtils.buildSearchUrl(playlistInfo, targetPlatformKey)
                val nativeUri = UrlUtils.toNativeAppUri(searchUrl, targetPlatformKey)
                return ResolutionResult.Success(
                    targetUrl = searchUrl,
                    platform = "${targetPlatformKey}_playlist",
                    title = playlistInfo,
                    artist = null,
                    isAlbum = false,
                    nativeAppUri = nativeUri
                )
            }

            if (l2SearchFallback != null) {
                cache.put(canonicalUrl, targetPlatformKey, l2SearchFallback, now, isHistory = !isPrefetch)
                return l2SearchFallback
            }

            val staleHit = cache.getStale(canonicalUrl, targetPlatformKey)
            if (staleHit != null) {
                SongFlipLogger.i("SongLinkEngine", "Serving stale offline fallback for $canonicalUrl")
                return staleHit
            }

            return ResolutionResult.Error("Could not resolve music link", errorReason = "no_match_found")
        } catch (e: Exception) {
            if (e is CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) {
                throw e
            }
            SongFlipLogger.w("SongLinkEngine", "Primary resolution failed for $inputUrl: ${e.message}", e)
            try {
                val cleanUrl = UrlUtils.extractCleanUrl(inputUrl) ?: inputUrl
                val isExplicitAlbumUrl = UrlUtils.isAlbumUrl(cleanUrl)

                val trackInfo = kotlinx.coroutines.withTimeoutOrNull(3_500L) { extractTrackInfo(cleanUrl) }
                if (trackInfo != null) {
                    val resolved = kotlinx.coroutines.withTimeoutOrNull(3_500L) {
                        resolveDirectPlatformUrl(trackInfo, targetPlatformKey, isExplicitAlbumUrl, audiophileMode = effectiveAudiophile)
                    } ?: UrlUtils.buildSearchUrl(trackInfo, targetPlatformKey)
                    val nativeUri = UrlUtils.toNativeAppUri(resolved, targetPlatformKey)
                    return ResolutionResult.Success(
                        targetUrl = resolved,
                        platform = "${targetPlatformKey}_fallback",
                        title = trackInfo,
                        artist = null,
                        isAlbum = isExplicitAlbumUrl,
                        nativeAppUri = nativeUri
                    )
                }
            } catch (fallbackEx: Exception) {
                if (fallbackEx is CancellationException && fallbackEx !is kotlinx.coroutines.TimeoutCancellationException) {
                    throw fallbackEx
                }
                SongFlipLogger.w("SongLinkEngine", "Fallback resolution failed for $inputUrl: ${fallbackEx.message}", fallbackEx)
            }

            // Local-first offline fallback: serve retained stale history/cache entry before returning error
            val staleClean = UrlUtils.extractCleanUrl(inputUrl)
            if (staleClean != null) {
                val staleCanonical = UrlUtils.normalizeUrl(staleClean)
                val staleHit = cache.getStale(staleCanonical, targetPlatformKey)
                if (staleHit != null) {
                    SongFlipLogger.i("SongLinkEngine", "Serving stale offline fallback for $staleCanonical")
                    return staleHit
                }
            }

            val errorReason = if (e is io.ktor.client.plugins.HttpRequestTimeoutException || e is kotlinx.coroutines.TimeoutCancellationException) {
                "timeout"
            } else {
                "network_error"
            }
            return ResolutionResult.Error(e.message ?: "Unknown network error", errorReason = errorReason)
        }
    }

    private data class SongLinkData(
        val title: String,
        val artist: String,
        val type: String,
        val links: Map<String, String>,
        val thumbnailUrl: String? = null
    ) {
        val isAlbum: Boolean
            get() = type.equals("album", ignoreCase = true) || type.equals("ep", ignoreCase = true)
    }

    private suspend fun fetchSongLinkData(url: String): SongLinkData? {
        return try {
            val targetSongLink = UrlUtils.normalizeToSongLinkDirectUrl(url)
            val resp = client.get(targetSongLink) {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            }
            if (!resp.status.isSuccess()) return null

            val html = resp.bodyAsText()
            val scriptTag = "<script id=\"__NEXT_DATA__\" type=\"application/json\">"
            if (!html.contains(scriptTag)) return null

            val jsonString = html.substringAfter(scriptTag).substringBefore("</script>")
            val rootObj = json.parseToJsonElement(jsonString).jsonObject
            val pageProps = rootObj["props"]?.jsonObject?.get("pageProps")?.jsonObject ?: return null
            val pageData = pageProps["pageData"]?.jsonObject ?: return null

            val pageId = pageData["pageId"]?.jsonPrimitive?.content ?: ""
            val entityUniqueId = pageData["entityUniqueId"]?.jsonPrimitive?.content ?: ""
            val isAlbumEntity = pageId.contains("|album|") || entityUniqueId.contains("|album|")

            val entityData = pageData["entityData"]?.jsonObject
            var title = entityData?.get("title")?.jsonPrimitive?.content ?: ""
            var artist = entityData?.get("artistName")?.jsonPrimitive?.content ?: ""
            val entityType = entityData?.get("type")?.jsonPrimitive?.content ?: (if (isAlbumEntity) "album" else "")
            var thumbnailUrl = entityData?.get("thumbnailUrl")?.jsonPrimitive?.content

            val sections = pageData["sections"]?.jsonArray
            if (sections != null && sections.isNotEmpty()) {
                val firstSection = sections[0].jsonObject
                if (title.isEmpty()) {
                    title = firstSection["title"]?.jsonPrimitive?.content ?: ""
                }
                if (artist.isEmpty()) {
                    artist = firstSection["artistName"]?.jsonPrimitive?.content ?: ""
                }
                if (thumbnailUrl.isNullOrBlank()) {
                    thumbnailUrl = firstSection["thumbnailUrl"]?.jsonPrimitive?.content
                }
            }

            val linksMap = mutableMapOf<String, String>()
            if (sections != null) {
                for (sectionElem in sections) {
                    val section = sectionElem.jsonObject
                    val links = section["links"]?.jsonArray ?: continue
                    for (linkElem in links) {
                        val linkObj = linkElem.jsonObject
                        val platform = linkObj["platform"]?.jsonPrimitive?.content ?: ""
                        val linkUrl = linkObj["url"]?.jsonPrimitive?.content ?: ""
                        if (platform.isNotEmpty() && linkUrl.isNotEmpty()) {
                            linksMap[platform] = linkUrl
                        }
                    }
                }
            }

            SongLinkData(title = title, artist = artist, type = entityType, links = linksMap, thumbnailUrl = thumbnailUrl)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    private suspend fun resolveDirectPlatformUrl(
        query: String,
        targetPlatformKey: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false,
        allowCrossPlatformBridge: Boolean = true
    ): String? {
        val cleanQuery = UrlUtils.cleanSearchQuery(query)
        val resolver = platformResolvers[targetPlatformKey]
        val outcome = when {
            resolver == null -> null
            isAlbum -> resolver.resolveAlbumDetailed(cleanQuery, audiophileMode)
            else -> resolver.resolveTrackDetailed(cleanQuery, audiophileMode)
        }
        val directUrl = when (outcome) {
            is ResolutionOutcome.Success -> outcome.data.takeIf { !UrlUtils.isSearchUrl(it) }
            is ResolutionOutcome.RateLimited -> {
                SongFlipLogger.w("SongLinkEngine", "Direct platform lookup rate-limited for $targetPlatformKey")
                null
            }
            is ResolutionOutcome.NotFound, is ResolutionOutcome.Error, null -> null
        }
        if (directUrl != null) return UrlUtils.formatTargetUrl(directUrl, targetPlatformKey)

        // Platforms without a working unauthenticated direct search API (Spotify, Tidal v2, Amazon Music)
        // bridge via Apple Music / Deezer -> Odesli.
        if (allowCrossPlatformBridge && targetPlatformKey in BRIDGEABLE_PLATFORMS && cleanQuery.isNotBlank()) {
            return resolveViaCrossPlatformBridge(cleanQuery, targetPlatformKey, isAlbum, audiophileMode)
        }
        return null
    }

    private suspend fun resolveViaCrossPlatformBridge(
        cleanQuery: String,
        targetPlatformKey: String,
        isAlbum: Boolean,
        audiophileMode: Boolean
    ): String? = supervisorScope {
        // Query both bridge catalogs concurrently to stay well under the redirect timeout budget.
        val bridgeResults = listOf(appleMusicResolver, deezerResolver).map { bridgeResolver ->
            async {
                val outcome = if (isAlbum) {
                    bridgeResolver.resolveAlbumDetailed(cleanQuery, audiophileMode)
                } else {
                    bridgeResolver.resolveTrackDetailed(cleanQuery, audiophileMode)
                }
                val bridgeUrl = (outcome as? ResolutionOutcome.Success)?.data
                    ?.takeIf { !UrlUtils.isSearchUrl(it) }
                    ?: return@async null
                val bridgedSongLink = fetchSongLinkData(bridgeUrl) ?: return@async null
                bridgedSongLink.links[targetPlatformKey]
                    ?.takeIf { it.isNotBlank() && !UrlUtils.isSearchUrl(it) }
                    ?.let { UrlUtils.formatTargetUrl(it, targetPlatformKey) }
            }
        }
        for (deferred in bridgeResults) {
            val resolvedUrl = try {
                deferred.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (resolvedUrl != null) {
                return@supervisorScope resolvedUrl
            }
        }
        null
    }

    private suspend fun resolveDirectArtistUrl(artistName: String, targetPlatformKey: String): String? =
        platformResolvers[targetPlatformKey]?.resolveArtist(artistName)


    suspend fun extractTrackInfo(url: String): String? = metadataExtractor.extractTrackInfo(url)

    suspend fun resolveCanonicalUrl(url: String): String = shortLinkResolver.resolveCanonicalUrl(url)

    private suspend fun queryCustomApi(apiUrl: String, token: String, url: String, targetPlatform: String): String? {
        val cleanApiUrl = apiUrl.trim()
        if (!cleanApiUrl.startsWith("https://", ignoreCase = true) || UrlUtils.extractDomain(cleanApiUrl) == "unknown") {
            SongFlipLogger.w("SongLinkEngine", "Rejected insecure customApiUrl")
            return null
        }
        return try {
            val payload = buildJsonObject {
                put("url", url)
                put("targetPlatform", targetPlatform)
            }.toString()
            val resp = client.post(cleanApiUrl) {
                contentType(ContentType.Application.Json)
                setBody(payload)
                if (token.isNotBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
            if (resp.status.isSuccess()) {
                val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                val targetUrl = root["targetUrl"]?.jsonPrimitive?.content
                    ?: root["url"]?.jsonPrimitive?.content
                if (!targetUrl.isNullOrEmpty() && UrlUtils.isSafeTargetUrl(targetUrl)) {
                    return targetUrl
                }
            }
            null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SongFlipLogger.w("SongLinkEngine", "queryCustomApi failed: ${e.message}", e)
            null
        }
    }
}
