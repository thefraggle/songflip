package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ITunesResponse(
    val resultCount: Int = 0,
    val results: List<ITunesItem> = emptyList()
)

@Serializable
internal data class ITunesItem(
    val artistId: Long? = null,
    val artistName: String? = null,
    val trackName: String? = null,
    val collectionName: String? = null,
    val collectionArtistName: String? = null,
    val trackCount: Int? = null,
    val discCount: Int? = null,
    val trackTimeMillis: Long? = null,
    val trackViewUrl: String? = null,
    val collectionViewUrl: String? = null,
    val artistLinkUrl: String? = null,
    val artistViewUrl: String? = null
)

class AppleMusicResolver(
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
    private val countryCodeProvider: () -> String = { "US" }
) : PlatformResolver {

    override val platform: MusicPlatform = MusicPlatform.APPLE_MUSIC

    private fun getCountryCode(): String {
        val raw = countryCodeProvider().trim().uppercase()
        return if (raw.length == 2 && raw.all { it.isLetter() }) raw else "US"
    }

    override suspend fun resolveTrack(query: String, audiophileMode: Boolean): String? {
        return resolveTrack(query, audiophileMode, expectedDurationMs = null)
    }

    override suspend fun resolveTrack(query: String, audiophileMode: Boolean, expectedDurationMs: Long?): String? {
        return searchAppleMusic(query, isAlbum = false, audiophileMode = audiophileMode, expectedDurationMs = expectedDurationMs)
    }

    override suspend fun resolveAlbum(query: String, audiophileMode: Boolean): String? {
        return searchAppleMusic(query, isAlbum = true, audiophileMode = audiophileMode, expectedDurationMs = null)
    }

    private suspend fun searchAppleMusic(
        query: String,
        isAlbum: Boolean = false,
        audiophileMode: Boolean = false,
        expectedDurationMs: Long? = null
    ): String? {
        val primary = executeAppleMusicSearch(query, isAlbum, audiophileMode, expectedDurationMs)
        if (primary != null) return primary
        val stripped = ResolverUtils.stripEditionSuffix(query)
        if (stripped != query && stripped.isNotBlank()) {
            val strippedHit = executeAppleMusicSearch(stripped, isAlbum, audiophileMode, expectedDurationMs)
            if (strippedHit != null) return strippedHit
        }
        return executeWebSearchFallback(query, isAlbum, audiophileMode, expectedDurationMs)
    }

    internal fun parseAppleMusicWebSearchIds(html: String, kind: String): List<String> {
        if (html.isBlank()) return emptyList()
        val pattern = Regex(""""kind"\s*:\s*"${Regex.escape(kind)}"\s*,\s*"identifiers"\s*:\s*\{\s*"storeAdamID"\s*:\s*"(\d+)"""")
        val ids = LinkedHashSet<String>()
        for (m in pattern.findAll(html)) {
            val id = m.groupValues[1]
            if (id.isNotEmpty()) {
                ids.add(id)
                if (ids.size >= 10) break
            }
        }
        return ids.toList()
    }

    private suspend fun executeWebSearchFallback(
        query: String,
        isAlbum: Boolean,
        audiophileMode: Boolean,
        expectedDurationMs: Long?
    ): String? {
        return try {
            val country = getCountryCode()
            val encoded = query.encodeURLParameter()
            val webResp = client.get("https://music.apple.com/${country.lowercase()}/search?term=$encoded")
            if (!webResp.status.isSuccess()) return null
            val kind = if (isAlbum) "album" else "song"
            val ids = parseAppleMusicWebSearchIds(webResp.bodyAsText(), kind)
            if (ids.isEmpty()) return null
            val lookupResp = client.get("https://itunes.apple.com/lookup?id=${ids.joinToString(",")}&country=$country")
            if (!lookupResp.status.isSuccess()) return null
            val parsed = json.decodeFromString<ITunesResponse>(lookupResp.bodyAsText())
            pickBestCandidateUrl(parsed.results, query, isAlbum, audiophileMode, expectedDurationMs)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    private fun pickBestCandidateUrl(
        results: List<ITunesItem>,
        query: String,
        isAlbum: Boolean,
        audiophileMode: Boolean,
        expectedDurationMs: Long?
    ): String? {
        val validItem = if (audiophileMode) {
            results
                .map { item ->
                    val title = if (isAlbum) item.collectionName else item.trackName
                    val score = ResolverUtils.scoreAudiophileCandidate(
                        query = query,
                        candidateArtist = item.artistName,
                        candidateTitle = title,
                        albumTitle = item.collectionName,
                        albumArtist = item.collectionArtistName,
                        isLossless = true,
                        albumTrackCount = item.trackCount,
                        expectedDurationMs = expectedDurationMs,
                        candidateDurationMs = if (isAlbum) null else item.trackTimeMillis
                    )
                    item to score
                }
                .filter { it.second > Int.MIN_VALUE }
                .maxByOrNull { it.second }
                ?.first
        } else {
            val lowerQuery = query.lowercase()
            val wantsRemix = lowerQuery.contains("remix") || Regex("""\b(?:remix|mix)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
            val wantsLive = Regex("""\b(?:live|concert|tour)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
            val wantsAcoustic = Regex("""\b(?:acoustic|unplugged)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
            val wantsInstrumental = Regex("""\b(?:instrumental|karaoke)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
            val wantsEdition = lowerQuery.contains("deluxe") ||
                lowerQuery.contains("bonus") ||
                lowerQuery.contains("expanded")

            val matchingItems = results.filter { item ->
                val title = if (isAlbum) item.collectionName else item.trackName
                ResolverUtils.isMatch(query, item.artistName, title)
            }

            if (matchingItems.size <= 1) {
                matchingItems.firstOrNull()
            } else {
                matchingItems.maxByOrNull { item ->
                    var s = 0
                    val candTitle = (if (isAlbum) item.collectionName else (item.trackName ?: item.collectionName)) ?: ""
                    val lowerCand = candTitle.lowercase()

                    val isCandRemix = Regex("""\b(?:remix|mix)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerCand)
                    val isCandLive = Regex("""\b(?:live)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerCand)
                    val isCandAcoustic = Regex("""\b(?:acoustic|unplugged)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerCand)
                    val isCandInstrumental = Regex("""\b(?:instrumental|karaoke)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerCand)

                    if (!wantsRemix && isCandRemix) s -= 100
                    if (wantsRemix && !isCandRemix) s -= 100

                    if (!wantsLive && isCandLive) s -= 100
                    if (wantsLive && !isCandLive) s -= 100

                    if (!wantsAcoustic && isCandAcoustic) s -= 80
                    if (wantsAcoustic && !isCandAcoustic) s -= 80

                    if (!wantsInstrumental && isCandInstrumental) s -= 80
                    if (wantsInstrumental && !isCandInstrumental) s -= 80

                    val strippedQuery = ResolverUtils.stripEditionSuffix(query).trim().lowercase()
                    val strippedCand = ResolverUtils.stripEditionSuffix(candTitle).trim().lowercase()
                    if (lowerCand == lowerQuery || strippedCand == strippedQuery) {
                        s += 100
                    } else if (lowerQuery.contains(strippedCand) || strippedQuery.contains(strippedCand)) {
                        s += 60
                    }

                    val artistName = item.artistName?.trim()?.lowercase()
                    if (!artistName.isNullOrEmpty() && lowerQuery.contains(artistName)) {
                        s += 20
                    }

                    if (wantsEdition && (lowerCand.contains("deluxe") || lowerCand.contains("bonus") || lowerCand.contains("expanded"))) {
                        s += 30
                    }

                    if (!isAlbum) {
                        s += ResolverUtils.computeDurationScoreDelta(expectedDurationMs, item.trackTimeMillis)
                    }

                    s
                }
            }
        }
        return if (isAlbum) validItem?.collectionViewUrl else validItem?.trackViewUrl
    }

    private suspend fun executeAppleMusicSearch(
        query: String,
        isAlbum: Boolean,
        audiophileMode: Boolean,
        expectedDurationMs: Long?
    ): String? {
        return try {
            val encoded = query.encodeURLParameter()
            val entity = if (isAlbum) "album" else "song"
            val limit = 10
            val country = getCountryCode()
            val resp = client.get("https://itunes.apple.com/search?term=$encoded&entity=$entity&limit=$limit&country=$country")
            if (resp.status.isSuccess()) {
                val parsed = json.decodeFromString<ITunesResponse>(resp.bodyAsText())
                val viewUrl = pickBestCandidateUrl(parsed.results, query, isAlbum, audiophileMode, expectedDurationMs)
                if (!viewUrl.isNullOrEmpty()) {
                    return viewUrl
                }
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    override suspend fun resolveArtist(artistName: String): String? {
        return resolveArtist(artistName, referenceTrackTitle = null)
    }

    override suspend fun resolveArtist(artistName: String, referenceTrackTitle: String?): String? {
        return try {
            val encoded = artistName.encodeURLParameter()
            val country = getCountryCode()
            val resp = client.get("https://itunes.apple.com/search?term=$encoded&entity=musicArtist&limit=25&country=$country")
            if (resp.status.isSuccess()) {
                val parsed = json.decodeFromString<ITunesResponse>(resp.bodyAsText())
                val matchingArtists = parsed.results.filter { item ->
                    ResolverUtils.isArtistNameMatch(item.artistName ?: "", artistName) &&
                        !(item.artistLinkUrl ?: item.artistViewUrl).isNullOrEmpty()
                }
                if (matchingArtists.size > 1 && !referenceTrackTitle.isNullOrBlank()) {
                    val refEncoded = "$artistName $referenceTrackTitle".encodeURLParameter()
                    val refResp = client.get("https://itunes.apple.com/search?term=$refEncoded&entity=song&limit=10&country=$country")
                    if (refResp.status.isSuccess()) {
                        val refParsed = json.decodeFromString<ITunesResponse>(refResp.bodyAsText())
                        val refSong = refParsed.results.firstOrNull { song ->
                            ResolverUtils.isArtistNameMatch(song.artistName ?: "", artistName) &&
                                (song.artistId != null || !song.artistViewUrl.isNullOrEmpty())
                        }
                        if (refSong != null) {
                            val disambiguated = matchingArtists.firstOrNull { cand ->
                                (refSong.artistId != null && cand.artistId == refSong.artistId) ||
                                    (!refSong.artistViewUrl.isNullOrEmpty() && (cand.artistLinkUrl == refSong.artistViewUrl || cand.artistViewUrl == refSong.artistViewUrl))
                            }
                            if (disambiguated != null) {
                                return disambiguated.artistLinkUrl ?: disambiguated.artistViewUrl
                            }
                            if (!refSong.artistViewUrl.isNullOrEmpty()) {
                                return refSong.artistViewUrl
                            }
                        }
                    }
                }
                val first = matchingArtists.firstOrNull()
                if (first != null) {
                    return first.artistLinkUrl ?: first.artistViewUrl
                }
            }
            null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            null
        }
    }

    suspend fun extractMetadata(url: String): String? {
        return try {
            val trackId = UrlUtils.extractAppleMusicTrackId(url)
            if (trackId != null) {
                val resp = client.get("https://itunes.apple.com/lookup?id=$trackId")
                if (resp.status.isSuccess()) {
                    val parsed = json.decodeFromString<ITunesResponse>(resp.bodyAsText())
                    val track = parsed.results.firstOrNull()
                    val trackName = track?.trackName ?: ""
                    val artistName = track?.artistName ?: ""
                    if (trackName.isNotEmpty()) {
                        return if (artistName.isNotEmpty()) "$artistName $trackName" else trackName
                    }
                }
            } else if (url.contains("/song/")) {
                val trackId = url.substringAfter("/song/").substringAfterLast("/").substringBefore("?").substringBefore("&").trim()
                if (trackId.isNotEmpty() && trackId.all { it.isDigit() }) {
                    val resp = client.get("https://itunes.apple.com/lookup?id=$trackId")
                    if (resp.status.isSuccess()) {
                        val parsed = json.decodeFromString<ITunesResponse>(resp.bodyAsText())
                        val track = parsed.results.firstOrNull()
                        val trackName = track?.trackName ?: ""
                        val artistName = track?.artistName ?: ""
                        if (trackName.isNotEmpty()) {
                            return if (artistName.isNotEmpty()) "$artistName $trackName" else trackName
                        }
                    }
                }
            } else if (url.contains("/album/")) {
                val albumId = url.substringAfter("/album/").substringAfterLast("/").substringBefore("?").substringBefore("&").trim()
                if (albumId.isNotEmpty() && albumId.all { it.isDigit() }) {
                    val resp = client.get("https://itunes.apple.com/lookup?id=$albumId&entity=album")
                    if (resp.status.isSuccess()) {
                        val parsed = json.decodeFromString<ITunesResponse>(resp.bodyAsText())
                        val album = parsed.results.firstOrNull()
                        val collectionName = album?.collectionName ?: ""
                        val artistName = album?.artistName ?: ""
                        if (collectionName.isNotEmpty()) {
                            return if (artistName.isNotEmpty()) "$artistName $collectionName" else collectionName
                        }
                    }
                }
            }
            UrlUtils.extractAppleMusicSlug(url)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            UrlUtils.extractAppleMusicSlug(url)
        }
    }
}
