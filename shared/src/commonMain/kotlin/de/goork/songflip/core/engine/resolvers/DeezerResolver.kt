package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.engine.EngineConfig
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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class DeezerError(
    val type: String? = null,
    val message: String? = null,
    val code: Int? = null
)

@Serializable
internal data class DeezerSearchResponse(
    val data: List<DeezerItem> = emptyList(),
    val error: DeezerError? = null
)

@Serializable
internal data class DeezerItem(
    val link: String? = null,
    val name: String? = null,
    val title: String? = null,
    @SerialName("title_short")
    val titleShort: String? = null,
    @SerialName("title_version")
    val titleVersion: String? = null,
    val artist: DeezerArtist? = null,
    val album: DeezerAlbumRef? = null,
    @SerialName("nb_fan")
    val nbFan: Int? = null
)

@Serializable
internal data class DeezerAlbumRef(
    val title: String? = null
)

@Serializable
internal data class DeezerArtist(
    val name: String? = null
)

class DeezerResolver(
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val circuitBreaker: PlatformCircuitBreaker = PlatformCircuitBreaker.shared
) : PlatformResolver {

    override val platform: MusicPlatform = MusicPlatform.DEEZER

    override suspend fun resolveTrack(query: String, audiophileMode: Boolean): String? {
        return resolveTrackDetailed(query, audiophileMode).getOrNull()
    }

    override suspend fun resolveAlbum(query: String, audiophileMode: Boolean): String? {
        return resolveAlbumDetailed(query, audiophileMode).getOrNull()
    }

    override suspend fun resolveTrackDetailed(query: String, audiophileMode: Boolean): ResolutionOutcome<String> {
        return searchDeezerDetailed(query, isAlbum = false, audiophileMode = audiophileMode)
    }

    override suspend fun resolveAlbumDetailed(query: String, audiophileMode: Boolean): ResolutionOutcome<String> {
        return searchDeezerDetailed(query, isAlbum = true, audiophileMode = audiophileMode)
    }

    private suspend fun searchDeezerDetailed(
        query: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false
    ): ResolutionOutcome<String> {
        val primary = executeDeezerSearch(query, isAlbum, audiophileMode)
        if (primary is ResolutionOutcome.Success) return primary
        if (primary is ResolutionOutcome.RateLimited) return primary // Immediate cascade abort

        val stripped = ResolverUtils.stripEditionSuffix(query)
        if (stripped != query && stripped.isNotBlank()) {
            val second = executeDeezerSearch(stripped, isAlbum, audiophileMode)
            if (second is ResolutionOutcome.Success) return second
            if (second is ResolutionOutcome.RateLimited) return second
        }
        val noParens = query.replace(Regex("\\s*\\([^)]*\\)"), "")
            .replace(Regex("\\s*\\[[^\\]]*\\]"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (noParens != query && noParens != stripped && noParens.isNotBlank()) {
            val third = executeDeezerSearch(noParens, isAlbum, audiophileMode)
            if (third is ResolutionOutcome.Success) return third
            if (third is ResolutionOutcome.RateLimited) return third
        }
        val simplifiedQuery = query
            .replace(Regex("(?i)\\s+(?:feat\\.?|ft\\.?)\\s+[^\\-–(]+"), "")
            .replace(Regex(",\\s*[^,\\-–]+(?=\\s*[\\-–])"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (simplifiedQuery.isNotBlank() && simplifiedQuery != query && simplifiedQuery != stripped && simplifiedQuery != noParens) {
            val fourth = executeDeezerSearch(simplifiedQuery, isAlbum, audiophileMode)
            if (fourth is ResolutionOutcome.Success) return fourth
            if (fourth is ResolutionOutcome.RateLimited) return fourth
        }
        return ResolutionOutcome.NotFound
    }

    private suspend fun executeDeezerSearch(
        query: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false
    ): ResolutionOutcome<String> {
        val host = "api.deezer.com"
        if (!circuitBreaker.canExecute(host)) {
            val remaining = circuitBreaker.getCooldownRemainingSeconds(host)
            return ResolutionOutcome.RateLimited(host = host, retryAfterSeconds = remaining)
        }

        return try {
            val encoded = query.encodeURLParameter()
            val endpoint = if (isAlbum) "search/album" else "search"
            val limit = if (audiophileMode) 20 else 15
            val resp = client.get("https://$host/$endpoint?q=$encoded&limit=$limit") {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) SongFlip/${EngineConfig.APP_VERSION}")
            }
            if (resp.status.value == 429) {
                val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                circuitBreaker.recordRateLimit(host, retryAfter)
                return ResolutionOutcome.RateLimited(host = host, retryAfterSeconds = retryAfter)
            }
            if (resp.status.isSuccess()) {
                val bodyText = resp.bodyAsText()
                val parsed = json.decodeFromString<DeezerSearchResponse>(bodyText)
                if (parsed.error != null && (parsed.error.code == 4 || parsed.error.code == 429)) {
                    circuitBreaker.recordRateLimit(host, 300L)
                    return ResolutionOutcome.RateLimited(host = host, retryAfterSeconds = 300L)
                }
                circuitBreaker.recordSuccess(host)
                val link = selectBestDeezerCandidate(parsed.data, query, isAlbum, audiophileMode)
                if (!link.isNullOrEmpty()) {
                    return ResolutionOutcome.Success(link)
                }
                return ResolutionOutcome.NotFound
            }
            if (resp.status.value in listOf(401, 403, 404, 410) || resp.status.value >= 500) {
                val ssrItems = fetchDeezerSearchItemsFromWeb(encoded, isAlbum)
                val ssrLink = selectBestDeezerCandidate(ssrItems, query, isAlbum, audiophileMode)
                if (!ssrLink.isNullOrEmpty()) {
                    return ResolutionOutcome.Success(ssrLink)
                }
            }
            ResolutionOutcome.NotFound
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val ssrItems = fetchDeezerSearchItemsFromWeb(query.encodeURLParameter(), isAlbum)
            val ssrLink = selectBestDeezerCandidate(ssrItems, query, isAlbum, audiophileMode)
            if (!ssrLink.isNullOrEmpty()) {
                return ResolutionOutcome.Success(ssrLink)
            }
            ResolutionOutcome.Error("Deezer search failed: ${t.message}", t)
        }
    }

    private fun selectBestDeezerCandidate(
        items: List<DeezerItem>,
        query: String,
        isAlbum: Boolean,
        audiophileMode: Boolean
    ): String? {
        if (items.isEmpty()) return null
        val match = if (audiophileMode) {
            items
                .map { item ->
                    val candidateTitle = item.title ?: item.titleShort ?: item.name
                    val candidateArtist = item.artist?.name
                    val score = ResolverUtils.scoreAudiophileCandidate(
                        query = query,
                        candidateArtist = candidateArtist,
                        candidateTitle = candidateTitle,
                        candidateVersion = item.titleVersion,
                        albumTitle = item.album?.title,
                        isLossless = true
                    )
                    item to score
                }
                .filter { it.second > Int.MIN_VALUE }
                .maxByOrNull { it.second }
                ?.first
        } else {
            ResolverUtils.findBestCandidate(
                candidates = items,
                query = query,
                isAlbum = isAlbum,
                getArtist = { it.artist?.name },
                getTitle = { it.title ?: it.titleShort ?: it.name },
                getVersion = { it.titleVersion },
                getAlbumTitle = { it.album?.title }
            )
        }
        return match?.link
    }

    override suspend fun resolveArtist(artistName: String): String? {
        val host = "api.deezer.com"
        if (!circuitBreaker.canExecute(host)) return null

        return try {
            val encoded = artistName.encodeURLParameter()
            val resp = client.get("https://$host/search/artist?q=$encoded&limit=10")
            if (resp.status.value == 429) {
                val retryAfter = resp.headers["Retry-After"]?.toLongOrNull() ?: 300L
                circuitBreaker.recordRateLimit(host, retryAfter)
                return null
            }
            if (resp.status.isSuccess()) {
                val bodyText = resp.bodyAsText()
                val parsed = json.decodeFromString<DeezerSearchResponse>(bodyText)
                if (parsed.error != null && (parsed.error.code == 4 || parsed.error.code == 429)) {
                    circuitBreaker.recordRateLimit(host, 300L)
                    return null
                }
                circuitBreaker.recordSuccess(host)
                var bestLink: String? = null
                var maxFans = -1
                for (item in parsed.data) {
                    val name = item.name ?: ""
                    if (ResolverUtils.isArtistNameMatch(name, artistName)) {
                        val fans = item.nbFan ?: 0
                        val link = item.link
                        if (fans > maxFans && !link.isNullOrEmpty()) {
                            maxFans = fans
                            bestLink = link
                        }
                    }
                }
                if (bestLink != null) return bestLink
                return null
            }
            if (resp.status.value in listOf(401, 403, 404, 410) || resp.status.value >= 500) {
                return resolveArtistFromWebAppState(encoded, artistName)
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            resolveArtistFromWebAppState(artistName.encodeURLParameter(), artistName)
        }
    }

    private suspend fun fetchDeezerSearchAppState(encodedQuery: String): JsonObject? {
        return try {
            val resp = client.get("https://www.deezer.com/search/$encodedQuery") {
                header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                header("Accept-Language", "en-US,en;q=0.9")
            }
            if (!resp.status.isSuccess()) return null
            val html = resp.bodyAsText()
            val markerIdx = html.indexOf("window.__DZR_APP_STATE__")
            if (markerIdx < 0) return null
            val jsonStart = html.indexOf('{', markerIdx)
            if (jsonStart < 0) return null

            var depth = 0
            var inString = false
            var escaped = false
            var jsonEnd = -1
            for (i in jsonStart until html.length) {
                val ch = html[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (ch == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (ch == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) {
                            jsonEnd = i
                            break
                        }
                    }
                }
            }
            if (jsonEnd <= jsonStart) return null
            json.parseToJsonElement(html.substring(jsonStart, jsonEnd + 1)).jsonObject
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchDeezerSearchItemsFromWeb(encodedQuery: String, isAlbum: Boolean): List<DeezerItem> {
        val state = fetchDeezerSearchAppState(encodedQuery) ?: return emptyList()
        val sectionKey = if (isAlbum) "ALBUM" else "TRACK"
        val dataArray = state[sectionKey]?.jsonObject?.get("data")?.jsonArray ?: return emptyList()
        return dataArray.mapNotNull { el ->
            val obj = el.jsonObject
            if (isAlbum) {
                val albId = obj["ALB_ID"]?.jsonPrimitive?.contentOrNull?.trim()
                val title = obj["ALB_TITLE"]?.jsonPrimitive?.contentOrNull?.trim()
                val artist = obj["ART_NAME"]?.jsonPrimitive?.contentOrNull?.trim()
                if (albId.isNullOrEmpty() || title.isNullOrEmpty()) return@mapNotNull null
                DeezerItem(
                    link = "https://www.deezer.com/album/$albId",
                    title = title,
                    titleVersion = obj["VERSION"]?.jsonPrimitive?.contentOrNull?.trim(),
                    artist = artist?.let { DeezerArtist(name = it) },
                    album = DeezerAlbumRef(title = title)
                )
            } else {
                val sngId = obj["SNG_ID"]?.jsonPrimitive?.contentOrNull?.trim()
                val title = obj["SNG_TITLE"]?.jsonPrimitive?.contentOrNull?.trim()
                val artist = obj["ART_NAME"]?.jsonPrimitive?.contentOrNull?.trim()
                val albTitle = obj["ALB_TITLE"]?.jsonPrimitive?.contentOrNull?.trim()
                if (sngId.isNullOrEmpty() || title.isNullOrEmpty()) return@mapNotNull null
                DeezerItem(
                    link = "https://www.deezer.com/track/$sngId",
                    title = title,
                    titleVersion = obj["VERSION"]?.jsonPrimitive?.contentOrNull?.trim(),
                    artist = artist?.let { DeezerArtist(name = it) },
                    album = albTitle?.let { DeezerAlbumRef(title = it) }
                )
            }
        }
    }

    private suspend fun resolveArtistFromWebAppState(encodedQuery: String, artistName: String): String? {
        val state = fetchDeezerSearchAppState(encodedQuery) ?: return null
        val dataArray = state["ARTIST"]?.jsonObject?.get("data")?.jsonArray ?: return null
        var bestLink: String? = null
        var maxFans = -1
        for (el in dataArray) {
            val obj = el.jsonObject
            val name = obj["ART_NAME"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            if (ResolverUtils.isArtistNameMatch(name, artistName)) {
                val fans = obj["NB_FAN"]?.jsonPrimitive?.intOrNull ?: 0
                val artId = obj["ART_ID"]?.jsonPrimitive?.contentOrNull?.trim()
                if (fans > maxFans && !artId.isNullOrEmpty()) {
                    maxFans = fans
                    bestLink = "https://www.deezer.com/artist/$artId"
                }
            }
        }
        return bestLink
    }
}
