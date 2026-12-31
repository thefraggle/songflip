package de.goork.songflip

import de.goork.songflip.data.NativeSearchSpec
import de.goork.songflip.data.OrderedLaunchStep
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.data.PlayerLaunchIntentSpec
import de.goork.songflip.ui.components.isSupportedMusicUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageUtilsTest {

    @Test
    fun testToNativeSpotifyUri_Track() {
        val webUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv?si=12345"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:track:4u7EnebtmKWzUH433cf5Qv", nativeUri)
    }

    @Test
    fun testToNativeSpotifyUri_Album() {
        val webUrl = "https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:album:1DFixLWuPkv3KT3TnV35m3", nativeUri)
    }

    @Test
    fun testToNativeSpotifyUri_Artist() {
        val webUrl = "https://open.spotify.com/artist/1dfeR4HaWDbWqFHLkxsg1d"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:artist:1dfeR4HaWDbWqFHLkxsg1d", nativeUri)
    }

    @Test
    fun testToNativeSpotifyUri_Playlist() {
        val webUrl = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", nativeUri)
    }

    @Test
    fun testToNativeSpotifyUri_Search() {
        val webUrl = "https://open.spotify.com/search/Queen%20Bohemian"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:search:Queen%20Bohemian", nativeUri)
    }

    @Test
    fun testToNativeSpotifyUri_AlreadyNative() {
        val nativeUrl = "spotify:track:4u7EnebtmKWzUH433cf5Qv"
        val result = PackageUtils.toNativeSpotifyUri(nativeUrl)
        assertEquals(nativeUrl, result)
    }

    @Test
    fun testToNativeSpotifyUri_Intl() {
        val webUrl = "https://open.spotify.com/intl-de/track/4u7EnebtmKWzUH433cf5Qv?si=12345"
        val nativeUri = PackageUtils.toNativeSpotifyUri(webUrl)
        assertEquals("spotify:track:4u7EnebtmKWzUH433cf5Qv", nativeUri)

        val webAlbum = "https://open.spotify.com/intl-es/album/1DFixLWuPkv3KT3TnV35m3"
        assertEquals("spotify:album:1DFixLWuPkv3KT3TnV35m3", PackageUtils.toNativeSpotifyUri(webAlbum))

        val webPrerelease = "https://open.spotify.com/intl-de/prerelease/1W89OcXOpDWuI5FQrmrHvt?si=938321d2091446c0"
        assertEquals("spotify:prerelease:1W89OcXOpDWuI5FQrmrHvt", PackageUtils.toNativeSpotifyUri(webPrerelease))
    }

    @Test
    fun testToNativeDeezerUri() {
        val webTrack = "https://www.deezer.com/track/9997018"
        assertEquals("deezer://www.deezer.com/track/9997018", PackageUtils.toNativeDeezerUri(webTrack))

        val localizedTrack = "https://www.deezer.com/de/track/9997018"
        assertEquals("deezer://www.deezer.com/track/9997018", PackageUtils.toNativeDeezerUri(localizedTrack))

        val webAlbum = "https://www.deezer.com/album/12345"
        assertEquals("deezer://www.deezer.com/album/12345", PackageUtils.toNativeDeezerUri(webAlbum))
    }

    @Test
    fun testToNativeTidalUri() {
        val webTrack = "https://listen.tidal.com/track/534050211"
        assertEquals("tidal://track/534050211", PackageUtils.toNativeTidalUri(webTrack))

        val browseTrack = "https://tidal.com/browse/track/534050211"
        assertEquals("tidal://track/534050211", PackageUtils.toNativeTidalUri(browseTrack))

        val localizedTrack = "https://tidal.com/de/browse/track/534050211"
        assertEquals("tidal://track/534050211", PackageUtils.toNativeTidalUri(localizedTrack))

        val webAlbum = "https://tidal.com/album/123456"
        assertEquals("tidal://album/123456", PackageUtils.toNativeTidalUri(webAlbum))
    }

    @Test
    fun testToNativeAppUri() {
        assertEquals("spotify:track:123", PackageUtils.toNativeAppUri("https://open.spotify.com/track/123", "spotify"))
        assertEquals("deezer://www.deezer.com/track/123", PackageUtils.toNativeAppUri("https://www.deezer.com/track/123", "deezer"))
        assertEquals("tidal://track/123", PackageUtils.toNativeAppUri("https://listen.tidal.com/track/123", "tidal"))
        assertEquals("https://music.youtube.com/watch?v=123", PackageUtils.toNativeAppUri("https://music.youtube.com/watch?v=123", "youtubeMusic"))
        assertEquals("https://music.youtube.com/watch?v=123", PackageUtils.toNativeAppUri("youtubemusic://music.youtube.com/watch?v=123", "youtubeMusic"))
        assertEquals("https://music.youtube.com/watch?v=123", PackageUtils.toNativeAppUri("https://www.youtube.com/watch?v=123", "youtubeMusic"))
        assertEquals("https://music.youtube.com/watch?v=123", PackageUtils.toNativeAppUri("https://youtu.be/123", "youtubeMusic"))
        assertEquals("https://soundcloud.com/vcl432/dark-light", PackageUtils.toNativeAppUri("https://soundcloud.com/vcl432/dark-light", "soundcloud"))
        assertEquals("https://soundcloud.com/vcl432/dark-light", PackageUtils.toNativeAppUri("soundcloud://tracks/vcl432/dark-light", "soundcloud"))
        assertEquals("https://soundcloud.com/search?q=Dark%20Light", PackageUtils.toNativeAppUri("soundcloud://search?q=Dark%20Light", "soundcloud"))
    }

    @Test
    fun testGetPlatformDisplayName() {
        assertEquals("YouTube Music", PackageUtils.getPlatformDisplayName("youtubeMusic"))
        assertEquals("Apple Music", PackageUtils.getPlatformDisplayName("appleMusic"))
        assertEquals("Spotify", PackageUtils.getPlatformDisplayName("spotify"))
        assertEquals("Tidal", PackageUtils.getPlatformDisplayName("tidal"))
        assertEquals("Deezer", PackageUtils.getPlatformDisplayName("deezer"))
        assertEquals("Amazon Music", PackageUtils.getPlatformDisplayName("amazonMusic"))
    }

    @Test
    fun testIsSupportedMusicUrlWithPrefixesAndRawUrls() {
        // Direct clean URLs
        assertTrue(isSupportedMusicUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(isSupportedMusicUrl("https://music.apple.com/us/album/cruel-summer/1468058165?i=1468058171"))
        assertTrue(isSupportedMusicUrl("https://music.youtube.com/watch?v=j09hpp3AxIE"))
        assertTrue(isSupportedMusicUrl("https://listen.tidal.com/track/196435445"))
        assertTrue(isSupportedMusicUrl("https://www.deezer.com/track/142393383"))
        assertTrue(isSupportedMusicUrl("https://music.amazon.com/albums/B0973J6KJT?trackAsin=B0973GPM1F"))
        assertTrue(isSupportedMusicUrl("https://soundcloud.com/artist/track-name"))
        assertTrue(isSupportedMusicUrl("https://on.soundcloud.com/abcd123"))
        assertTrue(isSupportedMusicUrl("https://radiohead.bandcamp.com/track/reckoner"))
        assertTrue(isSupportedMusicUrl("https://artist.bandcamp.com/album/greatest-hits"))

        // Raw copied clipboard texts with emojis and service labels
        assertTrue(isSupportedMusicUrl("🟢 Spotify (Queen): https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(isSupportedMusicUrl("🍎 Apple Music (Taylor Swift): https://music.apple.com/us/album/cruel-summer/1468058165?i=1468058171"))
        assertTrue(isSupportedMusicUrl("▶️ YouTube Music (Die Toten Hosen): https://music.youtube.com/watch?v=j09hpp3AxIE"))
        assertTrue(isSupportedMusicUrl("⬛ Tidal (Metallica): https://listen.tidal.com/track/196435445"))
        assertTrue(isSupportedMusicUrl("🟣 Deezer (Die Toten Hosen): https://www.deezer.com/track/142393383"))
        assertTrue(isSupportedMusicUrl("📦 Amazon Music (Metallica): https://music.amazon.com/albums/B0973J6KJT?trackAsin=B0973GPM1F"))
        assertTrue(isSupportedMusicUrl("🟠 SoundCloud: https://soundcloud.com/artist/track-name"))
        assertTrue(isSupportedMusicUrl("🔷 Bandcamp: https://radiohead.bandcamp.com/track/reckoner"))

        // Non-music texts
        assertFalse(isSupportedMusicUrl("Hier ist ein Text ohne Link"))
        assertFalse(isSupportedMusicUrl("https://google.com"))
        assertFalse(isSupportedMusicUrl("https://github.com/thefraggle/songflip"))
    }

    @Test
    fun testYouTubeMusicFallbackPackagesPriority() {
        val ytPackages = PackageUtils.fallbackPackages["youtubeMusic"]
        org.junit.Assert.assertNotNull(ytPackages)
        assertTrue((ytPackages?.size ?: 0) >= 7)
        // Verify Morphe and custom players are included
        assertTrue(ytPackages!!.contains("app.morphe.android.apps.youtube.music"))
        assertTrue(ytPackages.contains("app.morphe.youtube.music"))
        assertTrue(ytPackages.contains("app.morphe.music"))
        assertTrue(ytPackages.contains("it.fast4x.rimusic"))
        assertTrue(ytPackages.contains("it.vfsfitvnm.vimusic"))
        assertTrue(ytPackages.contains("vimusic.app"))
        assertTrue(ytPackages.contains("com.zionhuang.music"))
        assertTrue(ytPackages.contains("com.metareal.innertune"))
        assertTrue(ytPackages.contains("com.kashike.simpmusic"))
        assertTrue(ytPackages.contains("com.github.brahmkshatriya.echo"))
        // Verify RVX and Anddea YT Music packages are included
        assertTrue(ytPackages.contains("anddea.youtube.music"))
        assertTrue(ytPackages.contains("app.anddea.youtube.music"))
        assertTrue(ytPackages.contains("com.anddea.youtube.music"))
        assertTrue(ytPackages.contains("app.rvx.android.apps.youtube.music"))
        // Verify standard YouTube packages are NOT included
        assertFalse(ytPackages.contains("com.google.android.youtube"))
        assertFalse(ytPackages.contains("anddea.youtube"))
        assertFalse(ytPackages.contains("app.revanced.android.youtube"))
        assertFalse(ytPackages.contains("org.schabi.newpipe"))
        assertTrue(ytPackages.contains("com.aleixrodriala.newtube"))
        assertTrue(ytPackages.contains("io.github.aleixrodriala.arc"))
        assertTrue(ytPackages.contains("com.craftworks.music"))
        assertTrue(ytPackages.contains("com.music.bitchord"))
        assertTrue(ytPackages.contains("com.dev.bitchord"))
        assertTrue(ytPackages.contains("com.metrolist.music"))
        assertTrue(ytPackages.contains("com.meld.app"))
        assertTrue(PackageUtils.isKnownPlayerPackage("com.meld.app"))
        assertTrue(ytPackages.contains("com.dd3boh.outertune"))
        assertTrue(ytPackages.contains("me.knighthat.kreate"))
        assertTrue(ytPackages.contains("com.anandnet.harmonymusic"))
        assertTrue(ytPackages.contains("com.jhelum.gyawun"))
        // Verify custom players come before official YouTube Music package
        val officialIndex = ytPackages.indexOf("com.google.android.apps.youtube.music")
        val morpheIndex = ytPackages.indexOf("app.morphe.android.apps.youtube.music")
        val anddeaIndex = ytPackages.indexOf("anddea.youtube.music")
        val newtubeIndex = ytPackages.indexOf("io.github.aleixrodriala.arc")
        val bitchordIndex = ytPackages.indexOf("com.music.bitchord")
        val metrolistIndex = ytPackages.indexOf("com.metrolist.music")
        val meldIndex = ytPackages.indexOf("com.meld.app")
        val outertuneIndex = ytPackages.indexOf("com.dd3boh.outertune")
        assertTrue(officialIndex > morpheIndex)
        assertTrue(officialIndex > anddeaIndex)
        assertTrue(officialIndex > newtubeIndex)
        assertTrue(officialIndex > bitchordIndex)
        assertTrue(officialIndex > metrolistIndex)
        assertTrue(officialIndex > meldIndex)
        assertTrue(officialIndex > outertuneIndex)
    }

    @Test
    fun testMultiPlatformFallbackPackages() {
        val spotifyPackages = PackageUtils.fallbackPackages["spotify"]
        org.junit.Assert.assertNotNull(spotifyPackages)
        assertEquals("com.spotify.music", spotifyPackages!!.first())
        assertTrue(spotifyPackages.contains("oss.krtirtho.spotube"))

        val applePackages = PackageUtils.fallbackPackages["appleMusic"]
        org.junit.Assert.assertNotNull(applePackages)
        assertEquals("com.apple.android.music", applePackages!!.first())
        assertTrue(applePackages.contains("sh.cider.cider"))

        val soundCloudPackages = PackageUtils.fallbackPackages["soundcloud"]
        org.junit.Assert.assertNotNull(soundCloudPackages)
        assertEquals("com.soundcloud.android", soundCloudPackages!!.first())
        assertTrue(soundCloudPackages.contains("org.schabi.newpipe"))
    }

    @Test
    fun testTidalAndEclipseRouting() {
        val tidalPackages = PackageUtils.fallbackPackages["tidal"]
        org.junit.Assert.assertNotNull(tidalPackages)
        assertTrue(tidalPackages!!.contains("com.aspiro.tidal"))
        assertTrue(tidalPackages.contains("com.eclipse.android"))

        // Track URLs convert to debridmusic://play/tidal/<id> for Eclipse
        assertEquals(
            "debridmusic://play/tidal/534050211",
            PackageUtils.toEclipseTidalUri("https://listen.tidal.com/track/534050211")
        )
        assertEquals(
            "debridmusic://play/tidal/534050211",
            PackageUtils.toEclipseTidalUri("https://tidal.com/de/browse/track/534050211?u")
        )
        assertEquals(
            "debridmusic://play/tidal/534050211",
            PackageUtils.toEclipseTidalUri("tidal://track/534050211")
        )
        assertEquals(
            "debridmusic://play/tidal/534050211",
            PackageUtils.toNativeAppUri(
                "https://tidal.com/browse/track/534050211",
                "tidal",
                PackageUtils.ECLIPSE_PACKAGE
            )
        )

        // Album, artist, and playlist URLs are unsupported in Eclipse and return null from toEclipseTidalUri
        org.junit.Assert.assertNull(PackageUtils.toEclipseTidalUri("https://tidal.com/browse/album/123456"))
        org.junit.Assert.assertNull(PackageUtils.toEclipseTidalUri("https://tidal.com/browse/artist/789"))
        org.junit.Assert.assertNull(PackageUtils.toEclipseTidalUri("https://tidal.com/browse/playlist/abc-def"))
    }

    @Test
    fun testToWebFallbackUrl() {
        val ytMusicUrl = "https://music.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            PackageUtils.toWebFallbackUrl(ytMusicUrl, "youtubeMusic")
        )
        val spotifyUrl = "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"
        assertEquals(
            spotifyUrl,
            PackageUtils.toWebFallbackUrl(spotifyUrl, "spotify")
        )
    }

    @Test
    fun testAlternativeAndAudiophilePlayerSupport() {
        // Qobuz audiophile packages
        val qobuzPackages = PackageUtils.fallbackPackages["qobuz"]
        org.junit.Assert.assertNotNull(qobuzPackages)
        assertTrue(qobuzPackages!!.contains("com.qobuz.music"))
        assertTrue(qobuzPackages.contains(PackageUtils.UAPP_PACKAGE))
        assertTrue(qobuzPackages.contains(PackageUtils.BUBBLEUPNP_PACKAGE))

        // Tidal audiophile packages
        val tidalPackages = PackageUtils.fallbackPackages["tidal"]
        org.junit.Assert.assertNotNull(tidalPackages)
        assertTrue(tidalPackages!!.contains(PackageUtils.UAPP_PACKAGE))
        assertTrue(tidalPackages.contains(PackageUtils.BUBBLEUPNP_PACKAGE))

        // YouTube Music FOSS client
        val ytPackages = PackageUtils.fallbackPackages["youtubeMusic"]
        org.junit.Assert.assertNotNull(ytPackages)
        assertTrue(ytPackages!!.contains(PackageUtils.MUSIFY_PACKAGE))

        // Podcast packages
        val podcastPackages = PackageUtils.fallbackPackages["podcast"]
        org.junit.Assert.assertNotNull(podcastPackages)
        assertTrue(podcastPackages!!.contains(PackageUtils.ANTENNAPOD_PACKAGE))
        assertTrue(podcastPackages.contains(PackageUtils.POCKETCASTS_PACKAGE))
        assertTrue(podcastPackages.contains(PackageUtils.PODCAST_ADDICT_PACKAGE))
    }

    @Test
    fun testIsGenericBrowser_OEMAndThirdPartyBrowsers() {
        // Standard browsers
        assertTrue(PackageUtils.isGenericBrowser("com.android.chrome"))
        assertTrue(PackageUtils.isGenericBrowser("org.mozilla.firefox"))
        assertTrue(PackageUtils.isGenericBrowser("com.sec.android.app.sbrowser"))

        // OEM browsers (Xiaomi, Oppo, Realme, OnePlus, Vivo)
        assertTrue(PackageUtils.isGenericBrowser("com.heytap.browser"))
        assertTrue(PackageUtils.isGenericBrowser("com.coloros.browser"))
        assertTrue(PackageUtils.isGenericBrowser("com.oppo.browser"))
        assertTrue(PackageUtils.isGenericBrowser("com.vivo.browser"))
        assertTrue(PackageUtils.isGenericBrowser("com.miui.browser"))
        assertTrue(PackageUtils.isGenericBrowser("com.mi.globalbrowser"))

        // Alternative browsers without "browser" in package name
        assertTrue(PackageUtils.isGenericBrowser("ru.yandex.searchplugin"))
        assertTrue(PackageUtils.isGenericBrowser("com.UCMobile.intl"))
        assertTrue(PackageUtils.isGenericBrowser("org.bromite.chromium"))
        assertTrue(PackageUtils.isGenericBrowser("org.cromite.cromite"))
        assertTrue(PackageUtils.isGenericBrowser("org.mozilla.focus"))
        assertTrue(PackageUtils.isGenericBrowser("org.mozilla.klar"))

        // Music players must NEVER be classified as generic browsers
        assertFalse(PackageUtils.isGenericBrowser("com.spotify.music"))
        assertFalse(PackageUtils.isGenericBrowser("com.spotify.lite"))
        assertFalse(PackageUtils.isGenericBrowser("oss.krtirtho.spotube"))
        assertFalse(PackageUtils.isGenericBrowser("com.google.android.apps.youtube.music"))
        assertFalse(PackageUtils.isGenericBrowser("com.aspiro.tidal"))
        assertFalse(PackageUtils.isGenericBrowser("deezer.android.app"))
        assertFalse(PackageUtils.isGenericBrowser("com.apple.android.music"))
    }

    @Test
    fun testGetProbeUrls_StrictSchemeSeparation() {
        val spotifyProbes = PackageUtils.getProbeUrls("spotify")
        // Spotify must ONLY probe spotify: schemes to avoid false positives with web browsers
        assertTrue(spotifyProbes.isNotEmpty())
        assertTrue(spotifyProbes.all { it.startsWith("spotify:") })
        assertFalse(spotifyProbes.any { it.startsWith("http://") || it.startsWith("https://") })

        val appleMusicProbes = PackageUtils.getProbeUrls("appleMusic")
        assertTrue(appleMusicProbes.all { it.startsWith("music://") })

        val deezerProbes = PackageUtils.getProbeUrls("deezer")
        assertTrue(deezerProbes.all { it.startsWith("deezer://") })

        val tidalProbes = PackageUtils.getProbeUrls("tidal")
        assertTrue(tidalProbes.all { it.startsWith("tidal://") || it.startsWith("debridmusic://") })
    }

    @Test
    fun testCacheInvalidation() {
        PackageUtils.invalidateCache()
        // Ensure invalidateCache runs without exceptions
        assertTrue(true)
    }

    @Test
    fun testExtractNativeSearchSpecForTidalSearchFallback() {
        val spec = PackageUtils.extractNativeSearchSpec(
            targetUrl = "https://listen.tidal.com/search?q=Dawid%20Podsiad%C5%82o",
            targetPackage = "com.aspiro.tidal"
        )
        org.junit.Assert.assertNotNull(spec)
        assertEquals("com.aspiro.tidal", spec!!.targetPackage)
        assertEquals("Dawid Podsiadło", spec.query)

        val directSpec = PackageUtils.extractNativeSearchSpec(
            targetUrl = "https://tidal.com/browse/track/12345",
            targetPackage = "com.aspiro.tidal"
        )
        org.junit.Assert.assertNull(directSpec)
    }

    @Test
    fun testBuildPreferredLaunchUrisPrioritizesHttpsAppLinkForOfficialTidal() {
        assertEquals(
            listOf("https://tidal.com/track/40213783", "tidal://track/40213783", "https://listen.tidal.com/track/40213783"),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://listen.tidal.com/track/40213783",
                effectiveUri = "tidal://track/40213783",
                targetPackage = "com.aspiro.tidal"
            )
        )
        assertEquals(
            listOf("https://tidal.com/track/40213783", "tidal://track/40213783", "https://tidal.com/browse/track/40213783"),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://tidal.com/browse/track/40213783",
                effectiveUri = "tidal://track/40213783",
                targetPackage = "com.aspiro.tidal"
            )
        )
        assertEquals(
            listOf("debridmusic://play/tidal/40213783", "https://tidal.com/browse/track/40213783"),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://tidal.com/browse/track/40213783",
                effectiveUri = "debridmusic://play/tidal/40213783",
                targetPackage = "com.eclipse.android"
            )
        )
        assertEquals(
            listOf("spotify:track:123", "https://open.spotify.com/track/123"),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://open.spotify.com/track/123",
                effectiveUri = "spotify:track:123",
                targetPackage = "com.spotify.music"
            )
        )
    }

    @Test
    fun testToCanonicalTidalAppLinkStripsLegacyBrowseAndLocale() {
        assertEquals(
            "https://tidal.com/track/534050211",
            PackageUtils.toCanonicalTidalAppLink("https://tidal.com/browse/track/534050211")
        )
        assertEquals(
            "https://tidal.com/album/12345",
            PackageUtils.toCanonicalTidalAppLink("https://tidal.com/pl/browse/album/12345?u=1")
        )
        assertEquals(
            "https://tidal.com/artist/8992",
            PackageUtils.toCanonicalTidalAppLink("https://listen.tidal.com/artist/8992")
        )
        assertEquals(
            "https://tidal.com/track/534050211",
            PackageUtils.toCanonicalTidalAppLink("tidal://track/534050211")
        )
    }

    @Test
    fun testBuildPlayerLaunchIntentSpecUsesCleanNewTaskWithoutClearTopAndBrowsableForHttps() {
        val tidalSpec = PackageUtils.buildPlayerLaunchIntentSpec(
            candidateUri = "https://tidal.com/track/40213783",
            targetPackage = "com.aspiro.tidal"
        )
        assertEquals(android.content.Intent.FLAG_ACTIVITY_NEW_TASK, tidalSpec.flags)
        assertEquals(0, tidalSpec.flags and android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
        assertTrue(tidalSpec.includeBrowsableCategory)

        val spotifySpec = PackageUtils.buildPlayerLaunchIntentSpec(
            candidateUri = "spotify:track:123",
            targetPackage = "com.spotify.music"
        )
        assertEquals(android.content.Intent.FLAG_ACTIVITY_NEW_TASK, spotifySpec.flags)
        assertFalse(spotifySpec.includeBrowsableCategory)
    }

    @Test
    fun testAmazonMusicAndroidHandoffDirectHttpsAndSearchFallbacksAndGalaxyPackage() {
        // 1. Samsung Galaxy Store Amazon Music package must be registered alongside Play Store package (#306)
        val amazonFallbacks = PackageUtils.fallbackPackages["amazonMusic"].orEmpty()
        assertTrue(amazonFallbacks.contains("com.amazon.mp3"))
        assertTrue(amazonFallbacks.contains("com.amazon.mp3.galaxy"))

        // 2. PackageUtils.toNativeAppUri delegates amazonMusic search & direct links consistently
        assertEquals(
            "https://music.amazon.com/search/Kosheen%20Hide%20U",
            PackageUtils.toNativeAppUri("https://music.amazon.com/search/Kosheen%20Hide%20U", "amazonMusic")
        )
        assertEquals(
            "https://music.amazon.com/search/Kosheen%20Hide%20U",
            PackageUtils.toNativeAppUri("amznmp3://music.amazon.com/search/Kosheen%20Hide%20U", "amazonMusic")
        )

        // 3. Direct track/album links prioritize HTTPS App Links (preserving trackAsin) ahead of legacy amznmp3://
        assertEquals(
            listOf(
                "https://music.amazon.de/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                "https://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                "amznmp3://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS"
            ),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://music.amazon.de/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                effectiveUri = "amznmp3://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                targetPackage = "com.amazon.mp3"
            )
        )
        assertEquals(
            listOf(
                "https://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                "amznmp3://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS"
            ),
            PackageUtils.buildPreferredLaunchUris(
                targetUrl = "https://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                effectiveUri = "amznmp3://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
                targetPackage = "com.amazon.mp3.galaxy"
            )
        )

        // 4. Amazon Music search fallbacks prioritize MEDIA_PLAY_FROM_SEARCH & ACTION_SEARCH before ACTION_VIEW
        val amazonSearchSteps = PackageUtils.buildOrderedLaunchSteps(
            targetUrl = "https://music.amazon.com/search/Kosheen%20Hide%20U",
            effectiveUri = "https://music.amazon.com/search/Kosheen%20Hide%20U",
            targetPackage = "com.amazon.mp3"
        )
        assertEquals(
            listOf(
                OrderedLaunchStep.PlayFromSearch(NativeSearchSpec("com.amazon.mp3", "Kosheen Hide U")),
                OrderedLaunchStep.InAppSearch(NativeSearchSpec("com.amazon.mp3", "Kosheen Hide U")),
                OrderedLaunchStep.ViewUri(
                    PlayerLaunchIntentSpec(
                        uriString = "https://music.amazon.com/search/Kosheen%20Hide%20U",
                        targetPackage = "com.amazon.mp3",
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK,
                        includeBrowsableCategory = true
                    )
                )
            ),
            amazonSearchSteps
        )

        val spotifySearchSteps = PackageUtils.buildOrderedLaunchSteps(
            targetUrl = "https://open.spotify.com/search/Kosheen",
            effectiveUri = "spotify:search:Kosheen",
            targetPackage = "com.spotify.music"
        )
        assertTrue(spotifySearchSteps.first() is OrderedLaunchStep.ViewUri)

        // 5. RedirectActivity and PackageUtils.launchTargetOrFallback share buildOrderedPlayerLaunchIntents
        val cwd = java.io.File(System.getProperty("user.dir") ?: ".")
        val redirectFile = listOf(
            java.io.File(cwd, "app/src/main/java/de/goork/songflip/ui/RedirectActivity.kt"),
            java.io.File(cwd, "src/main/java/de/goork/songflip/ui/RedirectActivity.kt")
        ).first { it.exists() }
        assertTrue(redirectFile.readText().contains("PackageUtils.buildOrderedPlayerLaunchIntents"))

        // 6. AndroidManifest.xml <queries> includes Galaxy package + MEDIA_PLAY_FROM_SEARCH + ACTION_SEARCH
        val manifestFile = listOf(
            java.io.File(cwd, "app/src/main/AndroidManifest.xml"),
            java.io.File(cwd, "src/main/AndroidManifest.xml")
        ).first { it.exists() }
        val manifestXml = manifestFile.readText()
        assertTrue(manifestXml.contains("com.amazon.mp3.galaxy"))
        assertTrue(manifestXml.contains("android.media.action.MEDIA_PLAY_FROM_SEARCH"))
        assertTrue(manifestXml.contains("android.intent.action.SEARCH"))
        assertTrue(manifestXml.contains("android:host=\"music.amazon.com\""))
    }

    @Test
    fun `2026 FOSS YT Music and Spotify clients are registered before stock and present in manifest`() {
        val ytmFallbacks = PackageUtils.fallbackPackages["youtubeMusic"].orEmpty()
        val stockYtmIdx = ytmFallbacks.indexOf("com.google.android.apps.youtube.music")
        assertTrue("Stock YTM must be in fallbackPackages", stockYtmIdx > 0)

        val newYtmClients = listOf(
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
            "it.fast4x.riplay"
        )
        for (pkg in newYtmClients) {
            val idx = ytmFallbacks.indexOf(pkg)
            assertTrue("Missing $pkg in youtubeMusic fallbackPackages", idx in 0 until stockYtmIdx)
        }

        val spotifyFallbacks = PackageUtils.fallbackPackages["spotify"].orEmpty()
        assertTrue(spotifyFallbacks.contains("dev.lelonio.square"))
        assertTrue(spotifyFallbacks.contains("com.lastwave.app"))

        val cwd = java.io.File(System.getProperty("user.dir") ?: ".")
        val manifestFile = listOf(
            java.io.File(cwd, "app/src/main/AndroidManifest.xml"),
            java.io.File(cwd, "src/main/AndroidManifest.xml")
        ).first { it.exists() }
        val manifestXml = manifestFile.readText()
        for (pkg in newYtmClients + listOf("dev.lelonio.square")) {
            assertTrue("Missing <package android:name=\"$pkg\" /> in AndroidManifest.xml", manifestXml.contains(pkg))
        }
    }

    @Test
    fun `wildcard host FOSS players are recognized as known player packages`() {
        assertTrue(PackageUtils.isKnownPlayerPackage("com.lastwave.app"))
        assertTrue(PackageUtils.isKnownPlayerPackage("ls.bloomee.musicplayer"))
        assertTrue(PackageUtils.isKnownPlayerPackage("com.music.bitchord"))
        assertFalse(PackageUtils.isKnownPlayerPackage("com.example.randombrowser"))
    }

    @Test
    fun `dynamic non-stock youtubeMusic client is preferred over preinstalled stock YTM`() {
        assertEquals(
            "org.example.newfossytm",
            PackageUtils.selectResolvedPackage(
                cleanKey = "youtubeMusic",
                staticMatch = "com.google.android.apps.youtube.music",
                dynamicMatch = "org.example.newfossytm"
            )
        )
        assertEquals(
            "com.prism.music",
            PackageUtils.selectResolvedPackage(
                cleanKey = "youtubeMusic",
                staticMatch = "com.prism.music",
                dynamicMatch = "org.example.newfossytm"
            )
        )
        assertEquals(
            "com.google.android.apps.youtube.music",
            PackageUtils.selectResolvedPackage(
                cleanKey = "youtubeMusic",
                staticMatch = "com.google.android.apps.youtube.music",
                dynamicMatch = null
            )
        )
    }

    @Test
    fun redirectActivityIsolatesTaskAffinityAndHoldsFinishAcrossOpaqueTrampolineOnStop() {
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldFinishOnRestartAfterExternalLaunch(
                hasLaunchedExternalTarget = false,
                isFinishing = false
            )
        )
        assertTrue(
            de.goork.songflip.ui.RedirectActivity.shouldFinishOnRestartAfterExternalLaunch(
                hasLaunchedExternalTarget = true,
                isFinishing = false
            )
        )
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldFinishOnRestartAfterExternalLaunch(
                hasLaunchedExternalTarget = true,
                isFinishing = true
            )
        )
        assertTrue(
            de.goork.songflip.ui.RedirectActivity.EXTERNAL_LAUNCH_FINISH_TIMEOUT_MS in 1200L..2500L
        )

        val cwd = java.io.File(System.getProperty("user.dir") ?: ".")
        val redirectFile = listOf(
            java.io.File(cwd, "app/src/main/java/de/goork/songflip/ui/RedirectActivity.kt"),
            java.io.File(cwd, "src/main/java/de/goork/songflip/ui/RedirectActivity.kt")
        ).first { it.exists() }
        val content = redirectFile.readText()
        assertTrue(content.contains("override fun onRestart()"))
        assertTrue(content.contains("finishEphemeralRedirect()"))
        assertFalse(content.contains("shouldFinishOnStopAfterExternalLaunch"))
        val launchStart = content.indexOf("is RedirectUiState.LaunchTarget ->")
        val launchEnd = content.indexOf("is RedirectUiState.OpenPlaylistInMain ->", startIndex = launchStart)
        assertTrue(launchStart != -1 && launchEnd > launchStart)
        val launchBlock = content.substring(launchStart, launchEnd)
        assertTrue(launchBlock.contains("scheduleFinishAfterExternalLaunch()"))

        val manifestFile = listOf(
            java.io.File(cwd, "app/src/main/AndroidManifest.xml"),
            java.io.File(cwd, "src/main/AndroidManifest.xml")
        ).first { it.exists() }
        val manifestXml = manifestFile.readText()
        val activityIdx = manifestXml.indexOf("android:name=\".ui.RedirectActivity\"")
        assertTrue(activityIdx != -1)
        val tagStart = manifestXml.lastIndexOf("<activity", startIndex = activityIdx)
        val tagEnd = manifestXml.indexOf(">", startIndex = activityIdx)
        assertTrue(tagStart != -1 && tagEnd > tagStart)
        val redirectTag = manifestXml.substring(tagStart, tagEnd + 1)
        assertTrue(redirectTag.contains("android:taskAffinity=\"\""))
        assertTrue(redirectTag.contains("android:excludeFromRecents=\"true\""))
        assertFalse(redirectTag.contains("android:noHistory=\"true\""))
    }

    @Test
    fun extractTidalTrackIdParsesSupportedTrackFormatsAndIgnoresNonTracks() {
        assertEquals("134880322", PackageUtils.extractTidalTrackId("https://tidal.com/track/134880322"))
        assertEquals("134880322", PackageUtils.extractTidalTrackId("https://tidal.com/browse/track/134880322"))
        assertEquals("134880322", PackageUtils.extractTidalTrackId("https://listen.tidal.com/track/134880322"))
        assertEquals("134880322", PackageUtils.extractTidalTrackId("https://tidal.com/de/track/134880322/u?foo=1"))
        assertEquals("134880322", PackageUtils.extractTidalTrackId("tidal://track/134880322"))

        assertNull(PackageUtils.extractTidalTrackId("https://tidal.com/album/134880318"))
        assertNull(PackageUtils.extractTidalTrackId("https://tidal.com/artist/3664855"))
        assertNull(PackageUtils.extractTidalTrackId("https://listen.tidal.com/search?q=Currents"))
        assertNull(PackageUtils.extractTidalTrackId("https://open.spotify.com/track/134880322"))
    }

    @Test
    fun extractTidalAlbumUrlFromTrackHtmlExtractsInAlbumJsonLdAndMetaFallback() {
        val albumTrackHtml = """
            <html><head>
            <script type="application/ld+json">{"@context":"https://schema.org","@type":"MusicRecording","url":"https://tidal.com/track/134880322","inAlbum":{"@id":"https://tidal.com/album/the-way-it-ends/134880318","@type":"MusicAlbum","name":"The Way It Ends","url":"https://tidal.com/album/the-way-it-ends/134880318"}}</script>
            </head><body><a href="https://tidal.com/album/other/999">Other</a></body></html>
        """.trimIndent()
        assertEquals("https://tidal.com/album/134880318", PackageUtils.extractTidalAlbumUrlFromTrackHtml(albumTrackHtml))

        val singleTrackHtml = """
            <html><head>
            <script type="application/ld+json">{"@type":"MusicRecording","inAlbum":{"@id":"https://tidal.com/album/girl-so-confusing-featuring-lorde/370590406","@type":"MusicAlbum"}}</script>
            </head></html>
        """.trimIndent()
        assertEquals("https://tidal.com/album/370590406", PackageUtils.extractTidalAlbumUrlFromTrackHtml(singleTrackHtml))

        val metaFallbackHtml = """
            <html><head>
            <meta name="al:android:url" content="tidal://album/478162551">
            </head></html>
        """.trimIndent()
        assertEquals("https://tidal.com/album/478162551", PackageUtils.extractTidalAlbumUrlFromTrackHtml(metaFallbackHtml))

        assertNull(PackageUtils.extractTidalAlbumUrlFromTrackHtml("<html><head><title>Nothing</title></head></html>"))
    }

    @Test
    fun fetchTidalParentAlbumAppLinkQueriesTrackPageAndHandlesHttpErrors() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """<html><head><script type="application/ld+json">{"@type":"MusicRecording","inAlbum":{"url":"https://tidal.com/album/the-way-it-ends/134880318"}}</script></head></html>"""
                    )
            )
            val baseUrl = server.url("").toString().trimEnd('/')
            val albumUrl = PackageUtils.fetchTidalParentAlbumAppLink(
                trackId = "134880322",
                baseUrl = baseUrl,
                useCache = false
            )
            assertEquals("https://tidal.com/album/134880318", albumUrl)
            val recorded = server.takeRequest()
            assertEquals("/track/134880322", recorded.path)

            server.enqueue(MockResponse().setResponseCode(500))
            val failedUrl = PackageUtils.fetchTidalParentAlbumAppLink(
                trackId = "999999999",
                baseUrl = baseUrl,
                useCache = false
            )
            assertNull(failedUrl)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun redirectActivityArmsOneShotTidalColdStartRecoveryWithinBounceWindow() {
        assertTrue(
            de.goork.songflip.ui.RedirectActivity.shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = true,
                isFinishing = false,
                pendingTidalTrackId = "134880322",
                hasAttemptedRecovery = false,
                elapsedSinceLaunchMs = 850L
            )
        )
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = true,
                isFinishing = false,
                pendingTidalTrackId = "134880322",
                hasAttemptedRecovery = true,
                elapsedSinceLaunchMs = 850L
            )
        )
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = true,
                isFinishing = false,
                pendingTidalTrackId = null,
                hasAttemptedRecovery = false,
                elapsedSinceLaunchMs = 850L
            )
        )
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = true,
                isFinishing = true,
                pendingTidalTrackId = "134880322",
                hasAttemptedRecovery = false,
                elapsedSinceLaunchMs = 850L
            )
        )
        assertFalse(
            de.goork.songflip.ui.RedirectActivity.shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = true,
                isFinishing = false,
                pendingTidalTrackId = "134880322",
                hasAttemptedRecovery = false,
                elapsedSinceLaunchMs = 5_000L
            )
        )
        assertTrue(
            de.goork.songflip.ui.RedirectActivity.TIDAL_TRACK_LAUNCH_FINISH_TIMEOUT_MS >
                de.goork.songflip.ui.RedirectActivity.TIDAL_COLD_START_BOUNCE_WINDOW_MS
        )

        val cwd = java.io.File(System.getProperty("user.dir") ?: ".")
        val redirectFile = listOf(
            java.io.File(cwd, "app/src/main/java/de/goork/songflip/ui/RedirectActivity.kt"),
            java.io.File(cwd, "src/main/java/de/goork/songflip/ui/RedirectActivity.kt")
        ).first { it.exists() }
        val content = redirectFile.readText()
        assertTrue(content.contains("armTidalColdStartRecovery"))
        assertTrue(content.contains("shouldAttemptTidalColdStartRecovery"))
    }
}

