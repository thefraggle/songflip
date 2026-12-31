package de.goork.songflip.data

import android.content.Context
import android.content.pm.PackageManager

data class AppPlayerOption(
    val packageName: String,
    val appName: String,
    val isOfficial: Boolean
)

data class NativeSearchSpec(
    val targetPackage: String,
    val query: String
)

internal data class PlayerLaunchIntentSpec(
    val uriString: String,
    val targetPackage: String,
    val flags: Int,
    val includeBrowsableCategory: Boolean
)

internal sealed interface OrderedLaunchStep {
    data class ViewUri(val spec: PlayerLaunchIntentSpec) : OrderedLaunchStep
    data class PlayFromSearch(val spec: NativeSearchSpec) : OrderedLaunchStep
    data class InAppSearch(val spec: NativeSearchSpec) : OrderedLaunchStep
}

object PackageUtils {

    val packageMap = mapOf(
        "youtubeMusic" to "com.google.android.apps.youtube.music",
        "appleMusic" to "com.apple.android.music",
        "spotify" to "com.spotify.music",
        "tidal" to "com.aspiro.tidal",
        "deezer" to "deezer.android.app",
        "amazonMusic" to "com.amazon.mp3",
        "soundcloud" to "com.soundcloud.android",
        "bandcamp" to "com.bandcamp.android",
        "qobuz" to "com.qobuz.music",
        "beatport" to "com.beatport.mobile",
        "audiomack" to "com.audiomack",
        "idagio" to "com.idagio.app",
        "anghami" to "com.anghami"
    )

    val fallbackPackages = mapOf(
        "anghami" to listOf("com.anghami"),
        "youtubeMusic" to listOf(
            "app.morphe.android.apps.youtube.music",
            "app.morphe.android.youtube.music",
            "app.morphe.youtube.music",
            "app.morphe.music",
            "com.morphe.android.apps.youtube.music",
            "com.morphe.android.youtube.music",
            "com.morphe.youtube.music",
            "app.revanced.android.apps.youtube.music",
            "app.revanced.android.youtube.music",
            "app.rvx.android.apps.youtube.music",
            "app.rvx.android.youtube.music",
            "anddea.youtube.music",
            "app.anddea.youtube.music",
            "app.anddea.android.youtube.music",
            "com.anddea.youtube.music",
            "com.vanced.android.apps.youtube.music",
            "com.inotia00.youtube.music",
            "it.fast4x.rimusic",
            "it.vfsfitvnm.vimusic",
            "vimusic.app",
            "com.zionhuang.music",
            "com.metareal.innertune",
            "com.kashike.simpmusic",
            "com.maxrave.simpmusic",
            "com.github.brahmkshatriya.echo",
            "io.github.aleixrodriala.arc",
            "com.aleixrodriala.newtube",
            "com.craftworks.music",
            "com.music.bitchord",
            "com.dev.bitchord",
            "com.metrolist.music",
            "com.meld.app",
            "com.dd3boh.outertune",
            "me.knighthat.kreate",
            "com.anandnet.harmonymusic",
            "com.jhelum.gyawun",
            "com.github.vicanis.musify",
            "com.prism.music",
            "com.mochy.mochymusic",
            "com.mochy.mochymusic.fast",
            "com.lastwave.app",
            "com.vivi.vivimusic",
            "io.github.aedev.flow",
            "echo.music.iad1tya",
            "ls.bloomee.musicplayer",
            "re.muwmix.yumaplayer",
            "com.nikhil.yt",
            "com.opentune",
            "com.maloy.muzza",
            "it.fast4x.riplay",
            "com.google.android.apps.youtube.music"
        ),
        "spotify" to listOf(
            "com.spotify.music",
            "com.spotify.lite",
            "oss.krtirtho.spotube",
            "com.github.KRTirtho.Spotube",
            "dev.lelonio.square",
            "com.lastwave.app",
            "com.github.brahmkshatriya.echo"
        ),
        "appleMusic" to listOf(
            "com.apple.android.music",
            "sh.cider.cider",
            "org.cider.play"
        ),
        "tidal" to listOf(
            "com.aspiro.tidal",
            "com.eclipse.android",
            "com.extreamsd.usbaudioplayerpro",
            "com.bubblesoft.android.bubbleupnp",
            "com.github.brahmkshatriya.echo"
        ),
        "deezer" to listOf(
            "deezer.android.app",
            "com.badmanners.murglar2",
            "com.github.brahmkshatriya.echo"
        ),
        "amazonMusic" to listOf(
            "com.amazon.mp3",
            "com.amazon.mp3.galaxy"
        ),
        "qobuz" to listOf(
            "com.qobuz.music",
            "com.extreamsd.usbaudioplayerpro",
            "com.bubblesoft.android.bubbleupnp",
            "com.github.brahmkshatriya.echo"
        ),
        "podcast" to listOf(
            "de.danoeh.antennapod",
            "au.com.shiftyjelly.pocketcasts",
            "com.bambuna.podcastaddict",
            "com.google.android.apps.podcasts"
        ),
        "soundcloud" to listOf(
            "com.soundcloud.android",
            "org.schabi.newpipe",
            "org.polymorphicshade.tubular",
            "DualDual.PipePipe",
            "com.github.brahmkshatriya.echo"
        ),
        "bandcamp" to listOf(
            "com.bandcamp.android",
            "org.schabi.newpipe",
            "org.polymorphicshade.tubular",
            "DualDual.PipePipe"
        )
    )

    const val ECLIPSE_PACKAGE = "com.eclipse.android"
    const val OFFICIAL_TIDAL_PACKAGE = "com.aspiro.tidal"
    val OFFICIAL_AMAZON_PACKAGES = setOf("com.amazon.mp3", "com.amazon.mp3.galaxy")
    const val UAPP_PACKAGE = "com.extreamsd.usbaudioplayerpro"
    const val BUBBLEUPNP_PACKAGE = "com.bubblesoft.android.bubbleupnp"
    const val MUSIFY_PACKAGE = "com.github.vicanis.musify"
    const val ANTENNAPOD_PACKAGE = "de.danoeh.antennapod"
    const val POCKETCASTS_PACKAGE = "au.com.shiftyjelly.pocketcasts"
    const val PODCAST_ADDICT_PACKAGE = "com.bambuna.podcastaddict"

    val genericBrowserPackages = setOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.touch",
        "com.opera.gx",
        "com.brave.browser",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "org.torproject.torbrowser",
        "org.torproject.android",
        "com.android.browser",
        "mark.via.gp",
        "com.kiwibrowser.browser",
        "com.mi.globalbrowser",
        "com.miui.browser",
        "com.heytap.browser",
        "com.coloros.browser",
        "com.oppo.browser",
        "com.vivo.browser",
        "com.huawei.browser",
        "com.google.android.webview",
        "com.android.webview",
        "xyz.pavelpopov.interceptor",
        "fe.linksheet",
        "com.trianguloy.urlcheck",
        "ru.yandex.searchplugin",
        "com.yandex.browser",
        "com.ucmobile.intl",
        "org.bromite.chromium",
        "org.cromite.cromite",
        "org.mozilla.focus",
        "org.mozilla.klar",
        "com.alohamobile.browser",
        "com.transsion.phoenix",
        "com.ecosia.android",
        "app.vanadium.browser",
        "org.lineageos.jelly",
        "acr.browser.barebones"
    )

    fun isGenericBrowser(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return genericBrowserPackages.contains(lower) ||
                lower.contains("browser") ||
                lower.contains("webview") ||
                lower.contains("interceptor") ||
                lower.contains("chromium") ||
                lower.contains("firefox")
    }

    private val knownPlayerPackages: Set<String> by lazy {
        fallbackPackages.values.flatten().toSet() + packageMap.values
    }

    internal fun isKnownPlayerPackage(packageName: String): Boolean {
        return packageName in knownPlayerPackages
    }

    /**
     * Checks if a package can handle generic web pages (e.g. google.com).
     * Any app that handles generic HTTPS queries is a web browser or link dispatcher,
     * and must NEVER be treated as a dedicated music player (unless explicitly known in fallbackPackages).
     */
    fun isGenericWebHandler(context: Context, packageName: String): Boolean {
        if (isGenericBrowser(packageName)) return true
        if (isKnownPlayerPackage(packageName)) return false
        return try {
            val googleIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")).apply {
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                setPackage(packageName)
            }
            context.packageManager.resolveActivity(googleIntent, 0) != null
        } catch (_: Exception) {
            false
        }
    }

    private const val NOT_INSTALLED_SENTINEL = "__SF_NOT_INSTALLED__"
    private val packageCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val tidalTrackToAlbumCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun invalidateCache() {
        packageCache.clear()
    }

    fun getInstalledPackage(context: Context, platformKey: String): String? {
        val cleanKey = platformKey.substringBefore("_")
        val cached = packageCache[cleanKey]
        if (cached != null) {
            return if (cached == NOT_INSTALLED_SENTINEL) null else cached
        }

        val resolved = resolveInstalledPackageInternal(context, cleanKey)
        packageCache[cleanKey] = resolved ?: NOT_INSTALLED_SENTINEL
        return resolved
    }

    internal fun getProbeUrls(cleanKey: String): List<String> {
        return when (cleanKey) {
            "youtubeMusic" -> listOf(
                "vnd.youtube.music://watch?v=dQw4w9WgXcQ",
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ"
            )
            "spotify" -> listOf(
                "spotify:track:4u7EnebtmKWzUH433cf5Qv"
            )
            "appleMusic" -> listOf(
                "music://music.apple.com/song/1761770183"
            )
            "deezer" -> listOf(
                "deezer://www.deezer.com/track/12345"
            )
            "tidal" -> listOf(
                "tidal://track/12345",
                "debridmusic://play/tidal/12345"
            )
            "amazonMusic" -> listOf(
                "amznmp3://music.amazon.com/albums/B000000000"
            )
            "soundcloud" -> listOf(
                "https://soundcloud.com/artist/track",
                "soundcloud://tracks:12345"
            )
            "bandcamp" -> listOf("https://artist.bandcamp.com/track/song")
            "qobuz" -> listOf(
                "qobuzapp://track/1068442",
                "qobuz://track/1068442"
            )
            "beatport" -> listOf("https://www.beatport.com/track/song/12345")
            "audiomack" -> listOf("https://audiomack.com/artist/song/track")
            "idagio" -> listOf("https://app.idagio.com/recordings/12345")
            "anghami" -> listOf("https://play.anghami.com/song/12345")
            "podcast" -> listOf(
                "antennapod://feed/12345"
            )
            else -> emptyList()
        }
    }

    fun getInstalledPlayersForPlatform(context: Context, platformKey: String): List<AppPlayerOption> {
        val cleanKey = platformKey.substringBefore("_")
        val candidates = fallbackPackages[cleanKey] ?: listOfNotNull(packageMap[cleanKey])
        val result = mutableListOf<AppPlayerOption>()
        val pm = context.packageManager
        val seen = mutableSetOf<String>()

        for (pkg in candidates) {
            if (!seen.add(pkg)) continue
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString()
                val isOfficial = (pkg == packageMap[cleanKey])
                result.add(AppPlayerOption(packageName = pkg, appName = label, isOfficial = isOfficial))
            } catch (_: PackageManager.NameNotFoundException) {}
        }

        // Dynamic intent discovery so newly released mods/clients appear automatically (#139)
        try {
            for (probeUrl in getProbeUrls(cleanKey)) {
                val browsableIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(probeUrl)).apply {
                    addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                }
                val resolveInfos = pm.queryIntentActivities(browsableIntent, 0)
                for (info in resolveInfos) {
                    val pkg = info.activityInfo.packageName
                    if (pkg != context.packageName && !isGenericWebHandler(context, pkg) && seen.add(pkg)) {
                        val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                        val isOfficial = (pkg == packageMap[cleanKey])
                        result.add(AppPlayerOption(packageName = pkg, appName = label, isOfficial = isOfficial))
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.d("PackageUtils", "Dynamic player list probe failed: ${e.message}")
        }

        return result
    }

    internal fun selectResolvedPackage(
        cleanKey: String,
        staticMatch: String?,
        dynamicMatch: String?
    ): String? {
        val officialPkg = packageMap[cleanKey]
        return if (staticMatch != null && staticMatch == officialPkg && dynamicMatch != null && dynamicMatch != officialPkg) {
            dynamicMatch
        } else {
            staticMatch ?: dynamicMatch
        }
    }

    private fun discoverDynamicPlayerPackage(context: Context, cleanKey: String): String? {
        val officialPkg = packageMap[cleanKey]
        try {
            var stockFallback: String? = null
            for (probeUrl in getProbeUrls(cleanKey)) {
                val browsableIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(probeUrl)).apply {
                    addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                }
                val resolveInfos = context.packageManager.queryIntentActivities(browsableIntent, 0)
                for (info in resolveInfos) {
                    val pkg = info.activityInfo.packageName
                    if (pkg != context.packageName && !isGenericWebHandler(context, pkg)) {
                        if (pkg != officialPkg) return pkg
                        if (stockFallback == null) stockFallback = pkg
                    }
                }
            }
            return stockFallback
        } catch (e: Exception) {
            android.util.Log.d("PackageUtils", "Dynamic player probe failed: ${e.message}")
            return null
        }
    }

    private fun resolveInstalledPackageInternal(context: Context, cleanKey: String): String? {
        val preferred = SettingsRepository(context).getPreferredPlayerPackage(cleanKey)
        if (!preferred.isNullOrBlank()) {
            try {
                context.packageManager.getPackageInfo(preferred, 0)
                return preferred
            } catch (_: PackageManager.NameNotFoundException) {}
        }

        val candidates = fallbackPackages[cleanKey] ?: listOfNotNull(packageMap[cleanKey])
        var staticMatch: String? = null
        for (pkg in candidates) {
            try {
                context.packageManager.getPackageInfo(pkg, 0)
                staticMatch = pkg
                break
            } catch (_: PackageManager.NameNotFoundException) {}
        }

        val officialPkg = packageMap[cleanKey]
        if (staticMatch != null && staticMatch != officialPkg) {
            return staticMatch
        }

        val dynamicMatch = discoverDynamicPlayerPackage(context, cleanKey)
        return selectResolvedPackage(cleanKey, staticMatch, dynamicMatch)
    }

    fun isAppInstalled(context: Context, platformKey: String): Boolean {
        return getInstalledPackage(context, platformKey) != null
    }

    /**
     * Converts a platform URL into a safe web/universal fallback URL when the native app is not installed.
     * E.g. converts music.youtube.com URLs to youtube.com URLs so non-Premium mobile web users
     * land directly on the playable song rather than the YouTube Music subscription paywall.
     */
    fun toWebFallbackUrl(url: String, platformKey: String): String {
        return de.goork.songflip.core.util.UrlUtils.toWebFallbackUrl(url, platformKey)
    }

    /**
     * Converts standard web URLs into native app URIs (Spotify, Deezer, Tidal)
     * for instant direct launch without browser intent filtering.
     */
    fun toNativeAppUri(url: String, platformKey: String, targetPackage: String? = null): String {
        val cleanKey = platformKey.substringBefore("_")
        if (targetPackage == ECLIPSE_PACKAGE) {
            return toEclipseTidalUri(url) ?: toNativeTidalUri(url)
        }
        return when (cleanKey) {
            "spotify" -> toNativeSpotifyUri(url)
            "deezer" -> toNativeDeezerUri(url)
            "tidal" -> toNativeTidalUri(url)
            "qobuz" -> de.goork.songflip.core.util.UrlUtils.toNativeQobuzUri(url)
            "soundcloud" -> de.goork.songflip.core.util.UrlUtils.toNativeSoundCloudUri(url)
            "amazonMusic" -> de.goork.songflip.core.util.UrlUtils.toNativeAmazonMusicUri(url)
            "youtubeMusic" -> normalizeAndroidYouTubeMusicUri(url)
            else -> url
        }
    }

    /**
     * Normalizes YouTube Music URLs for Android player intents (#136).
     * Android YouTube Music players (official app, BitChord, InnerTune, RiMusic, etc.) register
     * HTTPS intent filters for `https://music.youtube.com/...` rather than the iOS-only `youtubemusic://` scheme.
     */
    fun normalizeAndroidYouTubeMusicUri(url: String): String {
        var clean = url.trim()
        if (clean.startsWith("youtubemusic://")) {
            clean = clean.replaceFirst("youtubemusic://", "https://")
        } else if (clean.startsWith("vnd.youtube.music://")) {
            clean = clean.replaceFirst("vnd.youtube.music://", "https://music.youtube.com/")
        }
        if (clean.contains("music.music.youtube.com")) {
            clean = clean.replace("music.music.youtube.com", "music.youtube.com")
        }
        return de.goork.songflip.core.util.UrlUtils.formatTargetUrl(clean, "youtubeMusic")
    }

    /**
     * Converts a Tidal track URL or native tidal://track/<id> URI into Eclipse Music's
     * deep-link scheme (`debridmusic://play/tidal/<id>`).
     * Returns null if the URL represents an album, artist, playlist, or search query
     * (since Eclipse only registers track-level playback via `debridmusic://play/tidal/<id>`).
     */
    fun toEclipseTidalUri(url: String): String? {
        val clean = url.trim().substringBefore("?")
        if (clean.startsWith("debridmusic://play/tidal/")) return clean
        if (clean.startsWith("tidal://track/")) {
            val id = clean.substringAfter("tidal://track/").substringBefore("/").trim()
            if (id.isNotEmpty()) return "debridmusic://play/tidal/$id"
        }
        val match = Regex("tidal\\.com(?:/[a-zA-Z-]+)?(?:/browse)?/track/([0-9a-zA-Z-]+)").find(clean)
        if (match != null) {
            val id = match.groupValues[1]
            if (id.isNotEmpty()) return "debridmusic://play/tidal/$id"
        }
        return null
    }

    /**
     * Resolves the effective target package and URI when launching a music URL.
     * If Eclipse (`com.eclipse.android`) is selected for Tidal, track links are converted to
     * `debridmusic://play/tidal/<id>`, whereas albums/artists/playlists gracefully fall back
     * to the official Tidal app (`com.aspiro.tidal`) if installed, or null (web browser).
     */
    fun resolveEffectiveLaunchTarget(
        context: Context,
        url: String,
        platformKey: String,
        candidateNativeUri: String? = null
    ): Pair<String?, String> {
        val cleanKey = platformKey.substringBefore("_")
        val targetPackage = getInstalledPackage(context, cleanKey)
        if (targetPackage == ECLIPSE_PACKAGE) {
            val eclipseUri = toEclipseTidalUri(url) ?: candidateNativeUri?.let { toEclipseTidalUri(it) }
            if (eclipseUri != null) {
                return ECLIPSE_PACKAGE to eclipseUri
            }
            // Non-track entity (album, artist, playlist, search): fall back to official Tidal app if installed, else browser
            val officialInstalled = try {
                context.packageManager.getPackageInfo(OFFICIAL_TIDAL_PACKAGE, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            return if (officialInstalled) {
                OFFICIAL_TIDAL_PACKAGE to (candidateNativeUri ?: toNativeTidalUri(url))
            } else {
                null to url
            }
        }
        if (targetPackage == UAPP_PACKAGE || targetPackage == BUBBLEUPNP_PACKAGE) {
            return targetPackage to url
        }
        if (cleanKey == "podcast") {
            if (targetPackage != null && (targetPackage == ANTENNAPOD_PACKAGE ||
                        targetPackage == POCKETCASTS_PACKAGE ||
                        targetPackage == PODCAST_ADDICT_PACKAGE)) {
                return targetPackage to url
            }
        }
        if (cleanKey == "youtubeMusic") {
            val chosen = if (!candidateNativeUri.isNullOrBlank() && !candidateNativeUri.startsWith("youtubemusic://")) {
                candidateNativeUri
            } else {
                url
            }
            // 3rd-party YouTube players like NewTube, Arc, NewPipe, Tubular, Musify, ReVanced do not register music.youtube.com intent filters.
            // When targeted, convert to universal https://www.youtube.com/... web URL (#151, #204).
            if (targetPackage != null && (targetPackage == "com.aleixrodriala.newtube" ||
                        targetPackage == "io.github.aleixrodriala.arc" ||
                        targetPackage == "org.schabi.newpipe" ||
                        targetPackage == "org.schabi.newpipelegacy" ||
                        targetPackage == "org.polymorphicshade.tubular" ||
                        targetPackage == "DualDual.PipePipe" ||
                        targetPackage == MUSIFY_PACKAGE ||
                        targetPackage == "app.revanced.android.apps.youtube" ||
                        targetPackage == "app.rvx.android.apps.youtube" ||
                        targetPackage == "com.google.android.youtube")) {
                val ytUrl = de.goork.songflip.core.util.UrlUtils.toWebFallbackUrl(chosen, "youtubeMusic")
                return targetPackage to ytUrl
            }
            return targetPackage to normalizeAndroidYouTubeMusicUri(chosen)
        }
        val normalizedCandidate = when {
            cleanKey == "soundcloud" && !candidateNativeUri.isNullOrBlank() ->
                de.goork.songflip.core.util.UrlUtils.toNativeSoundCloudUri(candidateNativeUri)
            cleanKey == "amazonMusic" && !candidateNativeUri.isNullOrBlank() ->
                de.goork.songflip.core.util.UrlUtils.toNativeAmazonMusicUri(candidateNativeUri)
            else -> candidateNativeUri
        }
        val effectiveUri = normalizedCandidate ?: toNativeAppUri(url, cleanKey, targetPackage)
        // If the selected client (3rd-party or official) only handles https:// links rather than a custom scheme,
        // fall back to the HTTPS URL on that same package before falling back to an external browser (#139)
        if (targetPackage != null && effectiveUri != url && !effectiveUri.startsWith("http")) {
            val handlesCustomScheme = try {
                val checkIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(effectiveUri)).apply {
                    setPackage(targetPackage)
                }
                context.packageManager.resolveActivity(checkIntent, 0) != null
            } catch (_: Exception) {
                false
            }
            if (!handlesCustomScheme) {
                return targetPackage to url
            }
        }
        return targetPackage to effectiveUri
    }

    /**
     * Converts standard Spotify web URLs into native Spotify URIs (spotify:track:ID, spotify:album:ID, spotify:search:query)
     * Handles /intl-<lang>/ prefixes reliably.
     */
    fun toNativeSpotifyUri(url: String): String {
        if (url.startsWith("spotify:")) return url
        val clean = url.trim().substringBefore("?")
        val match = Regex("open\\.spotify\\.com(?:/intl-[a-zA-Z-]+)?/(track|album|artist|playlist|prerelease)/([a-zA-Z0-9]+)").find(clean)
        if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            return "spotify:$type:$id"
        }
        if (clean.contains("open.spotify.com/search/")) {
            val query = clean.substringAfter("open.spotify.com/search/").substringBefore("?").trim()
            if (query.isNotEmpty()) return "spotify:search:$query"
        }
        return url
    }

    /**
     * Converts Deezer web URLs into native deezer:// URIs
     * Handles regional language prefixes (/de/, /fr/, etc.) reliably.
     */
    fun toNativeDeezerUri(url: String): String {
        if (url.startsWith("deezer://")) return url
        val clean = url.trim().substringBefore("?")
        if (!clean.contains("deezer.com")) return url
        val match = Regex("deezer\\.com(?:/[a-zA-Z-]+)?/(track|album|artist)/(\\d+)").find(clean)
        return if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            "deezer://www.deezer.com/$type/$id"
        } else {
            url
        }
    }

    /**
     * Converts Tidal web URLs into native tidal:// URIs
     * Handles /browse/ and localized paths reliably.
     */
    fun toNativeTidalUri(url: String): String {
        if (url.startsWith("tidal://")) return url
        val clean = url.trim().substringBefore("?")
        if (!clean.contains("tidal.com")) return url
        val match = Regex("tidal\\.com(?:/[a-zA-Z-]+)?(?:/browse)?/(track|album|artist)/([0-9a-zA-Z-]+)").find(clean)
        return if (match != null) {
            val type = match.groupValues[1]
            val id = match.groupValues[2]
            "tidal://$type/$id"
        } else {
            url
        }
    }

    fun getPlatformDisplayName(platformKey: String): String {
        val cleanKey = platformKey.substringBefore("_")
        return when (cleanKey) {
            "youtubeMusic" -> "YouTube Music"
            "appleMusic" -> "Apple Music"
            "spotify" -> "Spotify"
            "tidal" -> "Tidal"
            "deezer" -> "Deezer"
            "amazonMusic" -> "Amazon Music"
            "soundcloud" -> "SoundCloud"
            "bandcamp" -> "Bandcamp"
            "qobuz" -> "Qobuz"
            "beatport" -> "Beatport"
            "audiomack" -> "Audiomack"
            "idagio" -> "Idagio"
            "anghami" -> "Anghami"
            "universal" -> "Universal Link"
            "shazam" -> "Shazam"
            else -> cleanKey.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    fun detectPlatformFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("spotify.com") || lower.contains("spotify.link") || lower.contains("spotify.app.link") || lower.contains("spoti.fi") || lower.startsWith("spotify:") -> "spotify"
            lower.contains("apple.com") || lower.contains("itunes.apple.com") || lower.contains("apple.co") || lower.contains("itun.es") -> "appleMusic"
            lower.contains("music.youtube.com") -> "youtubeMusic"
            lower.contains("youtube.com") || lower.contains("youtu.be") -> "youtubeMusic"
            lower.contains("tidal.com") || lower.contains("tidal.link") || lower.startsWith("tidal:") -> "tidal"
            lower.contains("deezer.com") || lower.contains("deezer.page.link") || lower.contains("link.deezer.com") || lower.startsWith("deezer:") -> "deezer"
            lower.contains("amazon.") || lower.contains("amzn.to") || lower.contains("amzn.eu") || lower.contains("amzn.asia") || lower.contains("a.co") -> "amazonMusic"
            lower.contains("soundcloud.com") || lower.contains("on.soundcloud.com") || lower.startsWith("soundcloud:") -> "soundcloud"
            lower.contains("bandcamp.com") || lower.startsWith("bandcamp:") -> "bandcamp"
            lower.contains("qobuz.com") || lower.startsWith("qobuz:") || lower.startsWith("qobuzapp:") -> "qobuz"
            lower.contains("beatport.com") || lower.startsWith("beatport:") -> "beatport"
            lower.contains("audiomack.com") || lower.startsWith("audiomack:") -> "audiomack"
            lower.contains("idagio.com") || lower.startsWith("idagio:") -> "idagio"
            lower.contains("anghami.com") || lower.startsWith("anghami:") -> "anghami"
            lower.contains("shazam.com") -> "shazam"
            else -> ""
        }
    }

    /**
     * Opens Android System Settings directly to "Open by default" for a specific app package.
     */
    fun openAppOpenByDefaultSettings(context: Context, packageName: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            try {
                val intent = android.content.Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS).apply {
                    data = android.net.Uri.parse("package:$packageName")
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                android.util.Log.d("PackageUtils", "Open by default settings intent not supported: ${e.message}")
            }
        }
        try {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.parse("package:$packageName")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("PackageUtils", "Application details settings intent failed: ${e.message}")
        }
    }

    /**
     * Opens a web fallback URL safely:
     * - Priority 2: Chrome Custom Tabs (keeps user in context, prevents intent interception loops).
     * - Priority 3: System Browser chooser, strictly excluding SongFlip from target candidates.
     */
    fun openWebFallback(context: Context, fallbackUrl: String): Boolean {
        if (!de.goork.songflip.core.util.UrlUtils.isSafeTargetUrl(fallbackUrl)) {
            android.util.Log.w("PackageUtils", "Blocked unsafe fallback URL: $fallbackUrl")
            return false
        }
        val uri = try {
            android.net.Uri.parse(fallbackUrl)
        } catch (_: Exception) {
            return false
        }
        return launchInCustomTabsOrBrowser(context, uri, preferActivityTask = false)
    }

    /**
     * Opens a validated OAuth / Apple MusicKit Web-Bridge URL in Chrome Custom Tabs (or system browser).
     * Validates against `UrlUtils.isSafeOAuthAuthorizeUrl` so `songflip.link` remains blocked from `isSafeTargetUrl`.
     */
    fun openOAuthBrowser(context: Context, authUrl: String): Boolean {
        if (!de.goork.songflip.core.util.UrlUtils.isSafeOAuthAuthorizeUrl(authUrl)) {
            android.util.Log.w("PackageUtils", "Blocked unsafe OAuth URL: $authUrl")
            return false
        }
        val uri = try {
            android.net.Uri.parse(authUrl)
        } catch (_: Exception) {
            return false
        }
        return launchInCustomTabsOrBrowser(context, uri, preferActivityTask = true)
    }

    private fun launchInCustomTabsOrBrowser(
        context: Context,
        uri: android.net.Uri,
        preferActivityTask: Boolean
    ): Boolean {
        val hostActivity = if (preferActivityTask) {
            generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>()
                .firstOrNull()
        } else {
            null
        }
        val launchContext = hostActivity ?: context

        // Prio 2: Chrome Custom Tabs (ONLY when an external custom tabs provider is available)
        try {
            val customTabsPackage = try {
                androidx.browser.customtabs.CustomTabsClient.getPackageName(launchContext, null)
            } catch (_: Exception) {
                null
            }

            if (!customTabsPackage.isNullOrBlank() && customTabsPackage != launchContext.packageName) {
                val customTabsIntent = androidx.browser.customtabs.CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build()

                customTabsIntent.intent.apply {
                    if (hostActivity == null) {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                    setPackage(customTabsPackage)
                }

                customTabsIntent.launchUrl(launchContext, uri)
                return true
            }
        } catch (e: Exception) {
            android.util.Log.d("PackageUtils", "Custom tabs launch failed: ${e.message}, falling back to system browser")
        }

        // Prio 3: System Browser (explicitly targeting a browser package other than SongFlip to avoid loops)
        try {
            val genericWebIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")).apply {
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
            }

            val browserPackage = launchContext.packageManager.queryIntentActivities(genericWebIntent, 0)
                .map { it.activityInfo.packageName }
                .firstOrNull { it != launchContext.packageName }

            if (browserPackage != null) {
                val targetIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                    addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                    setPackage(browserPackage)
                    putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                    putExtra(android.provider.Browser.EXTRA_APPLICATION_ID, browserPackage)
                    if (hostActivity == null) {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                launchContext.startActivity(targetIntent)
                return true
            }

            val selectorIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                addCategory(android.content.Intent.CATEGORY_APP_BROWSER)
            }
            val browserIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                selector = selectorIntent
                putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                if (hostActivity == null) {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            launchContext.startActivity(browserIntent)
            return true
        } catch (e: Exception) {
            android.util.Log.e("PackageUtils", "Failed to launch system browser fallback for $uri: ${e.message}", e)
            return false
        }
    }

    fun extractNativeSearchSpec(targetUrl: String, targetPackage: String): NativeSearchSpec? {
        if (targetPackage.isBlank() || !de.goork.songflip.core.util.UrlUtils.isSearchUrl(targetUrl)) {
            return null
        }
        val query = de.goork.songflip.core.util.UrlUtils.extractSearchQuery(targetUrl)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return NativeSearchSpec(targetPackage = targetPackage, query = query)
    }

    internal fun buildNativeSearchIntents(targetUrl: String, targetPackage: String): List<android.content.Intent> {
        val spec = extractNativeSearchSpec(targetUrl, targetPackage) ?: return emptyList()
        return listOf(
            android.content.Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(spec.targetPackage)
                putExtra(android.app.SearchManager.QUERY, spec.query)
                putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            },
            android.content.Intent(android.content.Intent.ACTION_SEARCH).apply {
                setPackage(spec.targetPackage)
                putExtra(android.app.SearchManager.QUERY, spec.query)
                putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            }
        )
    }

    /**
     * Converts any Tidal web URL or custom `tidal://` URI into Tidal's canonical App Link
     * (`https://tidal.com/<type>/<id>` without `/browse/` or locale prefixes), which `com.aspiro.tidal`
     * handles directly without a 301 redirect.
     */
    fun toCanonicalTidalAppLink(url: String): String {
        val clean = url.trim().substringBefore("?").substringBefore("#")
        if (clean.startsWith("tidal://", ignoreCase = true)) {
            val schemeMatch = Regex("^tidal://(track|album|artist|playlist)/([0-9a-zA-Z-]+)", RegexOption.IGNORE_CASE).find(clean)
            if (schemeMatch != null) {
                val type = schemeMatch.groupValues[1].lowercase()
                val id = schemeMatch.groupValues[2]
                return "https://tidal.com/$type/$id"
            }
        }
        val webMatch = Regex("(?:www\\.|listen\\.)?tidal\\.com(?:/[a-zA-Z]{2}(?:-[a-zA-Z]{2})?)?(?:/browse)?/(track|album|artist|playlist)/([0-9a-zA-Z-]+)", RegexOption.IGNORE_CASE).find(clean)
        if (webMatch != null) {
            val type = webMatch.groupValues[1].lowercase()
            val id = webMatch.groupValues[2]
            return "https://tidal.com/$type/$id"
        }
        return url.trim()
    }

    /**
     * Extracts a numeric Tidal track ID from a Tidal track URL or custom `tidal://track/<id>` URI.
     * Returns null for albums, artists, playlists, search URLs, or non-Tidal links.
     */
    fun extractTidalTrackId(url: String): String? {
        val clean = url.trim().substringBefore("?").substringBefore("#")
        if (clean.startsWith("tidal://", ignoreCase = true)) {
            val m = Regex("^tidal://track/(\\d+)(?:/|$)", RegexOption.IGNORE_CASE).find(clean)
            return m?.groupValues?.get(1)
        }
        val webMatch = Regex(
            "^https?://(?:www\\.|listen\\.)?tidal\\.com(?:/[a-zA-Z]{2}(?:-[a-zA-Z]{2})?)?(?:/browse)?/track/(\\d+)(?:/u)?/?$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        return webMatch?.groupValues?.get(1)
    }

    /**
     * Extracts the canonical parent album App Link (`https://tidal.com/album/<albumId>`) from
     * Tidal track SSR HTML (`<head>` JSON-LD `inAlbum`, or `tidal://album/<id>` meta fallback).
     */
    fun extractTidalAlbumUrlFromTrackHtml(html: String): String? {
        val inAlbumMatch = Regex(
            "\"inAlbum\"\\s*:\\s*\\{[^}]*?tidal\\.com(?:/[a-zA-Z]{2}(?:-[a-zA-Z]{2})?)?(?:/browse)?/album/(?:[^/\"'?#]+/)?(\\d+)",
            RegexOption.IGNORE_CASE
        ).find(html)
        if (inAlbumMatch != null) {
            return "https://tidal.com/album/${inAlbumMatch.groupValues[1]}"
        }
        val metaFallback = Regex(
            "<meta[^>]+tidal://album/(\\d+)",
            RegexOption.IGNORE_CASE
        ).find(html)
        if (metaFallback != null) {
            return "https://tidal.com/album/${metaFallback.groupValues[1]}"
        }
        return null
    }

    /**
     * Fetches the parent album App Link (`https://tidal.com/album/<albumId>`) from Tidal's
     * lightweight SSR `<head>` for a given numeric track ID, used to recover from Tidal Android's
     * cold-start `/track/` trampoline bounce (#317).
     */
    fun fetchTidalParentAlbumAppLink(
        trackId: String,
        baseUrl: String = "https://tidal.com",
        timeoutMs: Int = 1_500,
        useCache: Boolean = true
    ): String? {
        if (trackId.isEmpty() || !trackId.all { it.isDigit() }) return null
        if (useCache) {
            tidalTrackToAlbumCache[trackId]?.let { return it }
        }
        var connection: java.net.HttpURLConnection? = null
        return try {
            val endpoint = "${baseUrl.trimEnd('/')}/track/$trackId"
            connection = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36")
                setRequestProperty("Accept", "text/html")
                setRequestProperty("Range", "bytes=0-24575")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                runCatching { android.util.Log.d("PackageUtils", "Tidal parent album lookup HTTP $code for $trackId") }
                return null
            }
            val sb = StringBuilder(8192)
            val buf = CharArray(2048)
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (sb.length < 24_576) {
                    val read = reader.read(buf, 0, minOf(buf.size, 24_576 - sb.length))
                    if (read == -1) break
                    sb.append(buf, 0, read)
                    val current = sb.toString()
                    if (current.contains("</head>", ignoreCase = true) ||
                        (current.contains("\"inAlbum\"") && current.indexOf('}', current.indexOf("\"inAlbum\"")) != -1)
                    ) {
                        break
                    }
                }
            }
            val albumUrl = extractTidalAlbumUrlFromTrackHtml(sb.toString())
            if (albumUrl != null && useCache) {
                if (tidalTrackToAlbumCache.size >= 64) {
                    tidalTrackToAlbumCache.clear()
                }
                tidalTrackToAlbumCache[trackId] = albumUrl
            }
            albumUrl
        } catch (e: Exception) {
            runCatching { android.util.Log.d("PackageUtils", "Tidal parent album lookup failed for $trackId: ${e.message}") }
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Normalizes an Amazon Music web URL or custom `amznmp3://` URI into the canonical
     * `https://music.amazon.com/...` App Link (verified in `music.amazon.com/.well-known/assetlinks.json`
     * for both `com.amazon.mp3` and `com.amazon.mp3.galaxy`), preserving `?trackAsin=` query parameters (#306).
     */
    fun toCanonicalAmazonAppLink(url: String): String {
        val trimmed = url.trim()
        if (trimmed.startsWith("amznmp3://", ignoreCase = true)) {
            val rest = trimmed.substring("amznmp3://".length)
            val normalizedRest = rest.replaceFirst(Regex("^music\\.amazon\\.[a-z.]+", RegexOption.IGNORE_CASE), "music.amazon.com")
            return "https://$normalizedRest"
        }
        val amazonDomainRegex = Regex("^https?://music\\.amazon\\.[a-z.]+", RegexOption.IGNORE_CASE)
        return if (amazonDomainRegex.containsMatchIn(trimmed)) {
            trimmed.replaceFirst(amazonDomainRegex, "https://music.amazon.com")
        } else {
            trimmed
        }
    }

    /**
     * Orders launch URI candidates for a resolved target app package.
     * Official Tidal (`com.aspiro.tidal`) and official Amazon Music (`com.amazon.mp3` / `com.amazon.mp3.galaxy`)
     * handle verified HTTPS App Links reliably (preserving `trackAsin` on Amazon Music), whereas custom
     * `tidal://` / `amznmp3://` URIs can drop deep-link context or stall on consecutive launches.
     */
    fun buildPreferredLaunchUris(
        targetUrl: String,
        effectiveUri: String,
        targetPackage: String
    ): List<String> {
        if (targetPackage == OFFICIAL_TIDAL_PACKAGE &&
            (targetUrl.contains("tidal.com", ignoreCase = true) || effectiveUri.startsWith("tidal://", ignoreCase = true)) &&
            !de.goork.songflip.core.util.UrlUtils.isSearchUrl(targetUrl)
        ) {
            val canonicalHttps = toCanonicalTidalAppLink(targetUrl.ifBlank { effectiveUri })
            return listOf(canonicalHttps, effectiveUri, targetUrl)
                .filter { it.isNotBlank() }
                .distinct()
        }
        if (targetPackage in OFFICIAL_AMAZON_PACKAGES &&
            (targetUrl.contains("amazon.", ignoreCase = true) || effectiveUri.startsWith("amznmp3://", ignoreCase = true)) &&
            !de.goork.songflip.core.util.UrlUtils.isSearchUrl(targetUrl)
        ) {
            val regionalHttps = targetUrl.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()
            val canonicalHttps = toCanonicalAmazonAppLink(targetUrl.ifBlank { effectiveUri })
            return listOf(regionalHttps, canonicalHttps, effectiveUri)
                .filter { it.isNotBlank() }
                .distinct()
        }
        return listOf(effectiveUri, targetUrl)
            .filter { it.isNotBlank() }
            .distinct()
    }

    /**
     * Builds the ordered, pure-Kotlin launch sequence for a resolved target player (#306).
     * Because official Amazon Music packages register generic `https://music.amazon.com` `ACTION_VIEW`
     * filters that swallow `/search/...` links without starting playback, Amazon Music search fallbacks
     * prioritize `MEDIA_PLAY_FROM_SEARCH` (auto-play) and `ACTION_SEARCH` ahead of `ACTION_VIEW`.
     */
    internal fun buildOrderedLaunchSteps(
        targetUrl: String,
        effectiveUri: String,
        targetPackage: String
    ): List<OrderedLaunchStep> {
        val viewSteps = buildPreferredLaunchUris(targetUrl, effectiveUri, targetPackage)
            .map { OrderedLaunchStep.ViewUri(buildPlayerLaunchIntentSpec(it, targetPackage)) }
        val searchSteps = extractNativeSearchSpec(targetUrl, targetPackage)
            ?.let { listOf(OrderedLaunchStep.PlayFromSearch(it), OrderedLaunchStep.InAppSearch(it)) }
            .orEmpty()
        return if (targetPackage in OFFICIAL_AMAZON_PACKAGES && searchSteps.isNotEmpty()) {
            searchSteps + viewSteps
        } else {
            viewSteps + searchSteps
        }
    }

    internal fun buildOrderedPlayerLaunchIntents(
        targetUrl: String,
        effectiveUri: String,
        targetPackage: String
    ): List<android.content.Intent> {
        return buildOrderedLaunchSteps(targetUrl, effectiveUri, targetPackage).map { step ->
            when (step) {
                is OrderedLaunchStep.ViewUri ->
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(step.spec.uriString)).apply {
                        flags = step.spec.flags
                        if (step.spec.includeBrowsableCategory) {
                            addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                        }
                        setPackage(step.spec.targetPackage)
                        putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                    }
                is OrderedLaunchStep.PlayFromSearch ->
                    android.content.Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        setPackage(step.spec.targetPackage)
                        putExtra(android.app.SearchManager.QUERY, step.spec.query)
                        putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                is OrderedLaunchStep.InAppSearch ->
                    android.content.Intent(android.content.Intent.ACTION_SEARCH).apply {
                        setPackage(step.spec.targetPackage)
                        putExtra(android.app.SearchManager.QUERY, step.spec.query)
                        putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    }
            }
        }
    }

    /**
     * Pure-Kotlin spec for launching an external music player.
     * Uses `FLAG_ACTIVITY_NEW_TASK` without `FLAG_ACTIVITY_CLEAR_TOP` so cold-start App Link
     * trampolines (such as Tidal's) are never torn down mid-launch, and attaches `CATEGORY_BROWSABLE`
     * for HTTP(S) App Links.
     */
    internal fun buildPlayerLaunchIntentSpec(
        candidateUri: String,
        targetPackage: String
    ): PlayerLaunchIntentSpec {
        val isHttp = candidateUri.startsWith("https://", ignoreCase = true) ||
            candidateUri.startsWith("http://", ignoreCase = true)
        return PlayerLaunchIntentSpec(
            uriString = candidateUri,
            targetPackage = targetPackage,
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK,
            includeBrowsableCategory = isHttp
        )
    }

    internal fun buildExplicitPlayerLaunchIntent(
        candidateUri: String,
        targetPackage: String
    ): android.content.Intent {
        val spec = buildPlayerLaunchIntentSpec(candidateUri, targetPackage)
        return android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(spec.uriString)).apply {
            flags = spec.flags
            if (spec.includeBrowsableCategory) {
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
            }
            setPackage(spec.targetPackage)
            putExtra("de.goork.songflip.FORWARDED_FROM_SONGFLIP", true)
        }
    }

    /**
     * Launches native player app if installed; otherwise opens web fallback safely.
     */
    fun launchTargetOrFallback(
        context: Context,
        rawTargetUrl: String,
        platformKey: String,
        nativeAppUri: String? = null
    ): Boolean {
        val targetUrl = rawTargetUrl.replace("music.music.youtube.com", "music.youtube.com")
        if (!de.goork.songflip.core.util.UrlUtils.isSafeTargetUrl(targetUrl)) {
            android.util.Log.w("PackageUtils", "Blocked unsafe target URL: $targetUrl")
            return false
        }
        val (targetPackage, uriStr) = resolveEffectiveLaunchTarget(context, targetUrl, platformKey, nativeAppUri)
        if (targetPackage != null) {
            try {
                for (candidateIntent in buildOrderedPlayerLaunchIntents(targetUrl, uriStr, targetPackage)) {
                    val canResolve = try {
                        context.packageManager.resolveActivity(candidateIntent, 0) != null
                    } catch (_: Exception) {
                        false
                    }
                    if (canResolve) {
                        context.startActivity(candidateIntent)
                        return true
                    }
                }
                android.util.Log.w("PackageUtils", "Target package $targetPackage cannot resolve $uriStr or $targetUrl, falling back to web")
            } catch (e: Exception) {
                android.util.Log.w("PackageUtils", "Direct player launch failed for $targetPackage ($uriStr): ${e.message}")
            }
        }

        val fallbackUrl = toWebFallbackUrl(targetUrl, platformKey)
        return openWebFallback(context, fallbackUrl)
    }
}
