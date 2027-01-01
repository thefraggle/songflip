package de.goork.songflip.core.engine

import de.goork.songflip.core.util.PlatformLock
import de.goork.songflip.core.util.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import kotlinx.coroutines.CancellationException

/**
 * Resolves short links, tracking redirects, and canonical URLs across streaming services.
 */
class ShortLinkResolver(
    private val client: HttpClient,
    private val resolveShazam: suspend (String) -> String?
) {
    private val shortLinkResolutionCache = mutableMapOf<String, String>()
    private val shortLinkLock = PlatformLock()
    private val noRedirectClient: HttpClient by lazy {
        client.config { followRedirects = false }
    }

    private fun isAllowedRedirectTarget(targetUrl: String): Boolean {
        if (!targetUrl.startsWith("https://", ignoreCase = true)) return false
        val host = UrlUtils.extractDomain(targetUrl).lowercase()
        if (host.isBlank() || host == "unknown") return false
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
        if (host == "::1" || host == "[::1]" || host == "0.0.0.0" ||
            host.startsWith("127.") || host.startsWith("10.") ||
            host.startsWith("192.168.") || host.startsWith("169.254.")
        ) {
            return false
        }
        val parts = host.split(".")
        if (parts.size == 4 && parts[0] == "172") {
            val second = parts[1].toIntOrNull()
            if (second != null && second in 16..31) return false
        }
        return true
    }

    fun cacheResolvedShortLink(sourceUrl: String, resolvedUrl: String): String {
        if (!UrlUtils.isSafeTargetUrl(resolvedUrl) || UrlUtils.isShortLinkDomain(resolvedUrl)) {
            return if (UrlUtils.isSafeTargetUrl(resolvedUrl)) resolvedUrl else sourceUrl
        }
        shortLinkLock.withLock {
            if (shortLinkResolutionCache.size >= 500 && !shortLinkResolutionCache.containsKey(sourceUrl)) {
                shortLinkResolutionCache.keys.firstOrNull()?.let { shortLinkResolutionCache.remove(it) }
            }
            shortLinkResolutionCache[sourceUrl] = resolvedUrl
        }
        return resolvedUrl
    }

    internal fun getCachedUrl(url: String): String? {
        return shortLinkLock.withLock { shortLinkResolutionCache[url] }
    }

    internal fun extractStreamingSeedFromAggregatorHtml(html: String): String? {
        if (html.isBlank()) return null
        val unescaped = html.replace("\\/", "/").replace("&amp;", "&")
        val patterns = listOf(
            Regex("""https://open\.spotify\.com/(?:intl-[a-z-]+/)?(?:track|album|artist|episode|show)/[A-Za-z0-9]{15,30}""", RegexOption.IGNORE_CASE),
            Regex("""https://(?:geo\.)?music\.apple\.com/[a-z]{2}/(?:album|song|artist)/[^\s"'<>\\]+""", RegexOption.IGNORE_CASE),
            Regex("""https://(?:www\.)?deezer\.com/(?:[a-z]{2}/)?(?:track|album|artist)/\d+""", RegexOption.IGNORE_CASE),
            Regex("""https://(?:listen\.)?tidal\.com/(?:browse/)?(?:track|album|artist)/\d+""", RegexOption.IGNORE_CASE),
            Regex("""https://(?:open|play)\.qobuz\.com/(?:track|album|artist)/[A-Za-z0-9_-]+""", RegexOption.IGNORE_CASE),
            Regex("""https://music\.youtube\.com/watch\?v=[A-Za-z0-9_-]{11}""", RegexOption.IGNORE_CASE),
            Regex("""https://podcasts\.apple\.com/[^\s"'<>\\]+/id\d+""", RegexOption.IGNORE_CASE),
        )
        for (regex in patterns) {
            val candidate = regex.find(unescaped)?.value?.trim() ?: continue
            if (!UrlUtils.isSmartLinkAggregatorUrl(candidate) && isAllowedRedirectTarget(candidate)) {
                return UrlUtils.normalizeUrl(candidate)
            }
        }
        return null
    }

    /**
     * Extracts redirect targets embedded in HTML meta tags or canonical links
     * when shortlink hosts (e.g. on.soundcloud.com) serve an HTML landing page instead of HTTP 3xx.
     */
    internal fun extractCanonicalUrlFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val patterns = listOf(
            Regex("""<meta\s+[^>]*?(?:property|name)=["']og:url["'][^>]*?content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta\s+[^>]*?content=["']([^"']+)["'][^>]*?(?:property|name)=["']og:url["']""", RegexOption.IGNORE_CASE),
            Regex("""<link\s+[^>]*?rel=["']canonical["'][^>]*?href=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<link\s+[^>]*?href=["']([^"']+)["'][^>]*?rel=["']canonical["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta\s+[^>]*?http-equiv=["']refresh["'][^>]*?content=["'][^"']*?url=([^"';\s]+)""", RegexOption.IGNORE_CASE),
        )
        for (regex in patterns) {
            val match = regex.find(html)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank() && (match.startsWith("https://", ignoreCase = true) || match.startsWith("http://", ignoreCase = true))) {
                val cleaned = match.replace("&amp;", "&")
                if (UrlUtils.isSmartLinkAggregatorUrl(cleaned)) {
                    extractStreamingSeedFromAggregatorHtml(html)?.let { return it }
                }
                return cleaned
            }
        }
        return UrlUtils.extractEmbeddedBranchTarget(html) ?: extractStreamingSeedFromAggregatorHtml(html)
    }

    private suspend fun resolveViaGetHop(originalUrl: String, currentUrl: String): GetHopOutcome {
        if (!isAllowedRedirectTarget(currentUrl)) {
            return GetHopOutcome.Done(UrlUtils.normalizeUrl(originalUrl))
        }
        val getResp = noRedirectClient.get(currentUrl) {
            header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
        }
        val rawLocation = getResp.headers["Location"]
        if (!rawLocation.isNullOrBlank() && (rawLocation.startsWith("intent://", ignoreCase = true) || rawLocation.startsWith("ms-windows-store://", ignoreCase = true))) {
            val embedded = UrlUtils.extractEmbeddedBranchTarget(rawLocation)
            if (!embedded.isNullOrBlank() && isAllowedRedirectTarget(embedded)) {
                return GetHopOutcome.Done(cacheResolvedShortLink(originalUrl, UrlUtils.normalizeUrl(embedded)))
            }
        }
        var candidate = if (!rawLocation.isNullOrBlank()) {
            resolveRelativeUrl(currentUrl, rawLocation)
        } else {
            getResp.request.url.toString()
        }
        if (candidate == currentUrl || UrlUtils.isShortLinkDomain(candidate)) {
            val htmlCandidate = extractCanonicalUrlFromHtml(getResp.bodyAsText())
                ?.let { resolveRelativeUrl(currentUrl, it) }
            if (!htmlCandidate.isNullOrBlank() && isAllowedRedirectTarget(htmlCandidate)) {
                candidate = htmlCandidate
            }
        }
        val normalizedTarget = UrlUtils.normalizeUrl(candidate)
        if (!isAllowedRedirectTarget(normalizedTarget)) {
            return GetHopOutcome.Done(UrlUtils.normalizeUrl(originalUrl))
        }
        if (!UrlUtils.isShortLinkDomain(normalizedTarget)) {
            return GetHopOutcome.Done(cacheResolvedShortLink(originalUrl, normalizedTarget))
        }
        return if (normalizedTarget != UrlUtils.normalizeUrl(currentUrl)) {
            GetHopOutcome.NextHop(candidate)
        } else {
            GetHopOutcome.Done(normalizedTarget)
        }
    }

    private sealed interface GetHopOutcome {
        data class Done(val url: String) : GetHopOutcome
        data class NextHop(val nextUrl: String) : GetHopOutcome
    }

    @Throws(CancellationException::class, Throwable::class)
    suspend fun resolveCanonicalUrl(url: String): String {
        val cached = shortLinkLock.withLock { shortLinkResolutionCache[url] }
        if (cached != null) return cached

        UrlUtils.unwrapAggregatorDirectUrl(url)?.let { unwrapped ->
            if (isAllowedRedirectTarget(unwrapped)) {
                return cacheResolvedShortLink(url, UrlUtils.normalizeUrl(unwrapped))
            }
        }

        if (url.contains("shazam.com")) {
            val appleUrl = resolveShazam(url)
            if (appleUrl != null) return cacheResolvedShortLink(url, appleUrl)
        }

        val startedAtMs = getCurrentTimeMillis()
        var currentUrl = url
        for (hop in 0 until 5) {
            if (getCurrentTimeMillis() - startedAtMs > 4_500L) break
            val normalized = UrlUtils.normalizeUrl(currentUrl)
            if (normalized != currentUrl && !UrlUtils.isShortLinkDomain(normalized)) {
                return cacheResolvedShortLink(url, normalized)
            }

            if (!isAllowedRedirectTarget(currentUrl)) {
                return UrlUtils.normalizeUrl(url)
            }
            try {
                val resp = noRedirectClient.head(currentUrl) {
                    header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    if (client.pluginOrNull(HttpTimeout) != null) {
                        timeout {
                            requestTimeoutMillis = 2_500L
                            connectTimeoutMillis = 2_000L
                            socketTimeoutMillis = 2_500L
                        }
                    }
                }
                val finalHeadUrl = resp.request.url.toString()
                if (finalHeadUrl != currentUrl && !UrlUtils.isShortLinkDomain(finalHeadUrl)) {
                    val target = UrlUtils.normalizeUrl(finalHeadUrl)
                    return if (isAllowedRedirectTarget(target)) cacheResolvedShortLink(url, target) else UrlUtils.normalizeUrl(url)
                }

                val rawLocation = resp.headers["Location"]
                if (!rawLocation.isNullOrBlank()) {
                    if (rawLocation.startsWith("intent://", ignoreCase = true) || rawLocation.startsWith("ms-windows-store://", ignoreCase = true)) {
                        val embedded = UrlUtils.extractEmbeddedBranchTarget(rawLocation)
                        if (!embedded.isNullOrBlank() && isAllowedRedirectTarget(embedded)) {
                            return cacheResolvedShortLink(url, UrlUtils.normalizeUrl(embedded))
                        }
                    }
                    val nextUrl = resolveRelativeUrl(currentUrl, rawLocation)
                    if (!isAllowedRedirectTarget(nextUrl)) {
                        return UrlUtils.normalizeUrl(url)
                    }
                    currentUrl = nextUrl
                    val nextNormalized = UrlUtils.normalizeUrl(nextUrl)
                    if (nextNormalized != nextUrl && !UrlUtils.isShortLinkDomain(nextNormalized)) {
                        return cacheResolvedShortLink(url, nextNormalized)
                    }
                    if (!UrlUtils.isShortLinkDomain(nextUrl)) {
                        return cacheResolvedShortLink(url, nextUrl)
                    }
                } else {
                    val target = UrlUtils.normalizeUrl(finalHeadUrl)
                    if (!UrlUtils.isShortLinkDomain(target)) {
                        return if (isAllowedRedirectTarget(target)) cacheResolvedShortLink(url, target) else UrlUtils.normalizeUrl(url)
                    }
                    when (val outcome = resolveViaGetHop(url, currentUrl)) {
                        is GetHopOutcome.Done -> return outcome.url
                        is GetHopOutcome.NextHop -> currentUrl = outcome.nextUrl
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                try {
                    when (val outcome = resolveViaGetHop(url, currentUrl)) {
                        is GetHopOutcome.Done -> return outcome.url
                        is GetHopOutcome.NextHop -> currentUrl = outcome.nextUrl
                    }
                } catch (inner: Exception) {
                    if (inner is CancellationException) throw inner
                    // Audit #D8: Do not poison memory cache with unresolvable shortlinks on network failure/offline
                    return UrlUtils.normalizeUrl(currentUrl)
                }
            }
        }
        val target = UrlUtils.normalizeUrl(currentUrl)
        if (!isAllowedRedirectTarget(target)) return UrlUtils.normalizeUrl(url)
        if (!UrlUtils.isShortLinkDomain(target)) {
            return cacheResolvedShortLink(url, target)
        }
        return target
    }

    fun resolveRelativeUrl(base: String, location: String): String {
        return when {
            location.startsWith("http://") || location.startsWith("https://") -> location
            location.startsWith("//") -> "https:$location"
            location.startsWith("/") -> {
                val scheme = if (base.startsWith("http://")) "http://" else "https://"
                val domain = UrlUtils.extractDomain(base)
                "$scheme$domain$location"
            }
            else -> {
                val baseDir = base.substringBefore("?").substringBeforeLast("/", base)
                "$baseDir/$location"
            }
        }
    }
}
