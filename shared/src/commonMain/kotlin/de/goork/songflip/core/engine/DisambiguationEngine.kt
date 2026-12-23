package de.goork.songflip.core.engine

import de.goork.songflip.core.engine.resolvers.QobuzResolver
import de.goork.songflip.core.engine.resolvers.SoundCloudResolver
import de.goork.songflip.core.engine.resolvers.TidalResolver
import de.goork.songflip.core.engine.resolvers.YouTubeMusicResolver
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DisambiguationCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val releaseYear: String? = null,
    val durationMs: Long? = null,
    val targetUrl: String,
    val nativeAppUri: String? = null,
    val coverUrl: String? = null,
    val previewUrl: String? = null,
    val isCurrentMatch: Boolean = false
)

class DisambiguationEngine(
    private val client: HttpClient = createPlatformHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
) {
    private val qobuzResolver = QobuzResolver(client, json)
    private val youTubeMusicResolver = YouTubeMusicResolver(client)
    private val tidalResolver = TidalResolver(client, json)
    private val soundCloudResolver = SoundCloudResolver(client)

    companion object {
        val shared: DisambiguationEngine by lazy { DisambiguationEngine() }

        internal fun isCandidateCurrentMatch(candidateUrl: String, currentMatchedUrl: String?): Boolean {
            val candidate = candidateUrl.trim().trimEnd('/')
            val matched = currentMatchedUrl?.trim()?.trimEnd('/').orEmpty()
            if (candidate.isEmpty() || matched.isEmpty()) return false
            if (candidate == matched) return true
            if (matched.contains("://")) {
                val matchedPath = matched.substringAfter("://").substringAfter('/', "").substringBefore('?')
                if (matchedPath.isEmpty()) return false
                if (candidate.contains("://")) {
                    val candidatePath = candidate.substringAfter("://").substringAfter('/', "").substringBefore('?')
                    if (candidatePath.isEmpty()) return false
                    return candidatePath == matchedPath &&
                        candidate.substringAfter('?', "") == matched.substringAfter('?', "")
                }
                return false
            } else if (matched.length < 4) {
                return false
            }
            return candidate == matched
        }
    }

    @Throws(Throwable::class)
    suspend fun getCandidatesOrThrow(
        title: String,
        artist: String,
        targetPlatformKey: String,
        currentMatchedUrl: String? = null,
        limit: Int = 10
    ): List<DisambiguationCandidate> {
        return getCandidates(title, artist, targetPlatformKey, currentMatchedUrl, limit).getOrThrow()
    }

    private data class SeedTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String? = null,
        val durationMs: Long? = null,
        val coverUrl: String? = null,
        val previewUrl: String? = null,
        val targetUrl: String? = null
    )

    private suspend fun fetchITunesSeeds(encoded: String, limit: Int): List<SeedTrack> {
        return try {
            val resp = client.get("https://itunes.apple.com/search?term=$encoded&entity=song&limit=$limit")
            if (!resp.status.isSuccess()) return emptyList()
            val parsed = json.decodeFromString<ITunesSearchResponse>(resp.bodyAsText())
            parsed.results.mapNotNull { item ->
                val tName = item.trackName?.trim()
                val aName = item.artistName?.trim()
                if (tName.isNullOrEmpty() || aName.isNullOrEmpty()) return@mapNotNull null
                val highResCover = item.artworkUrl100?.replace("100x100bb", "600x600bb")
                SeedTrack(
                    id = item.trackId?.toString() ?: item.trackViewUrl ?: "${aName}_$tName",
                    title = tName,
                    artist = aName,
                    album = item.collectionName,
                    durationMs = item.trackTimeMillis,
                    coverUrl = highResCover ?: item.artworkUrl100,
                    previewUrl = item.previewUrl,
                    targetUrl = item.trackViewUrl
                )
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchDeezerSeeds(encoded: String, limit: Int): List<SeedTrack> {
        return try {
            val resp = client.get("https://api.deezer.com/search?q=$encoded&limit=$limit")
            if (!resp.status.isSuccess()) return emptyList()
            val parsed = json.decodeFromString<DeezerSearchResponse>(resp.bodyAsText())
            parsed.data.mapNotNull { item ->
                val tName = item.title?.trim()
                val aName = item.artist?.name?.trim()
                if (tName.isNullOrEmpty() || aName.isNullOrEmpty()) return@mapNotNull null
                SeedTrack(
                    id = item.id?.toString() ?: item.link ?: "${aName}_$tName",
                    title = tName,
                    artist = aName,
                    album = item.album?.title,
                    durationMs = item.duration?.let { it * 1000L },
                    coverUrl = item.album?.cover_medium,
                    previewUrl = item.preview,
                    targetUrl = item.link
                )
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun getCandidates(
        title: String,
        artist: String,
        targetPlatformKey: String,
        currentMatchedUrl: String? = null,
        limit: Int = 6
    ): Result<List<DisambiguationCandidate>> {
        val cleanQuery = "$artist $title".trim()
        val encoded = cleanQuery.encodeURLParameter()

        return try {
            val candidates = mutableListOf<DisambiguationCandidate>()

            when (targetPlatformKey.lowercase()) {
                "applemusic" -> {
                    fetchITunesSeeds(encoded, limit).forEach { seed ->
                        val url = seed.targetUrl ?: return@forEach
                        candidates.add(
                            DisambiguationCandidate(
                                id = seed.id,
                                title = seed.title,
                                artist = seed.artist,
                                album = seed.album,
                                durationMs = seed.durationMs,
                                targetUrl = url,
                                nativeAppUri = UrlUtils.toNativeAppUri(url, "appleMusic").takeIf { UrlUtils.isSafeNativeAppUri(it) },
                                coverUrl = seed.coverUrl,
                                previewUrl = seed.previewUrl,
                                isCurrentMatch = isCandidateCurrentMatch(url, currentMatchedUrl)
                            )
                        )
                    }
                }
                "deezer" -> {
                    val deezerSeeds = fetchDeezerSeeds(encoded, limit)
                    if (deezerSeeds.isNotEmpty()) {
                        deezerSeeds.forEach { seed ->
                            val url = seed.targetUrl ?: return@forEach
                            candidates.add(
                                DisambiguationCandidate(
                                    id = seed.id,
                                    title = seed.title,
                                    artist = seed.artist,
                                    album = seed.album,
                                    durationMs = seed.durationMs,
                                    targetUrl = url,
                                    nativeAppUri = UrlUtils.toNativeAppUri(url, "deezer").takeIf { UrlUtils.isSafeNativeAppUri(it) },
                                    coverUrl = seed.coverUrl,
                                    previewUrl = seed.previewUrl,
                                    isCurrentMatch = isCandidateCurrentMatch(url, currentMatchedUrl)
                                )
                            )
                        }
                    } else {
                        // Fallback when api.deezer.com is unavailable (e.g. Jan 2027 public API sunset):
                        // seed from iTunes and link to deezer.com/search.
                        fetchITunesSeeds(encoded, limit).forEach { seed ->
                            val url = UrlUtils.buildSearchUrl("${seed.artist} ${seed.title}", "deezer")
                            candidates.add(
                                DisambiguationCandidate(
                                    id = seed.id,
                                    title = seed.title,
                                    artist = seed.artist,
                                    album = seed.album,
                                    durationMs = seed.durationMs,
                                    targetUrl = url,
                                    nativeAppUri = UrlUtils.toNativeAppUri(url, "deezer").takeIf { UrlUtils.isSafeNativeAppUri(it) },
                                    coverUrl = seed.coverUrl,
                                    previewUrl = seed.previewUrl,
                                    isCurrentMatch = isCandidateCurrentMatch(url, currentMatchedUrl)
                                )
                            )
                        }
                    }
                }
                else -> {
                    val seeds = fetchITunesSeeds(encoded, limit).ifEmpty { fetchDeezerSeeds(encoded, limit) }
                    if (seeds.isNotEmpty()) {
                        val resolvedItems = coroutineScope {
                            seeds.mapIndexed { idx, seed ->
                                async {
                                    val query = "${seed.artist} ${seed.title}"
                                    val resolveDirect = idx < 4
                                    val url = when (targetPlatformKey.lowercase()) {
                                        "youtubemusic" -> (if (resolveDirect) youTubeMusicResolver.resolveTrack(query) else null)
                                            ?: UrlUtils.buildSearchUrl(query, "youtubeMusic")
                                        "spotify" -> UrlUtils.buildSearchUrl(query, "spotify")
                                        "tidal" -> (if (resolveDirect) tidalResolver.resolveTrack(query) else null)
                                            ?: UrlUtils.buildSearchUrl(query, "tidal")
                                        "soundcloud" -> (if (resolveDirect) soundCloudResolver.resolveTrack(query) else null)
                                            ?: UrlUtils.buildSearchUrl(query, "soundcloud")
                                        "qobuz" -> (if (resolveDirect) qobuzResolver.resolveTrack(query) else null)
                                            ?: UrlUtils.buildSearchUrl(query, "qobuz")
                                        else -> UrlUtils.buildSearchUrl(query, targetPlatformKey)
                                    }
                                    val nativeUri = UrlUtils.toNativeAppUri(url, targetPlatformKey)
                                        .takeIf { UrlUtils.isSafeNativeAppUri(it) }
                                    DisambiguationCandidate(
                                        id = seed.id,
                                        title = seed.title,
                                        artist = seed.artist,
                                        album = seed.album,
                                        durationMs = seed.durationMs,
                                        targetUrl = url,
                                        nativeAppUri = nativeUri,
                                        coverUrl = seed.coverUrl,
                                        previewUrl = seed.previewUrl,
                                        isCurrentMatch = isCandidateCurrentMatch(url, currentMatchedUrl)
                                    )
                                }
                            }.awaitAll()
                        }
                        candidates.addAll(resolvedItems)
                    }
                }
            }

            Result.success(candidates)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
