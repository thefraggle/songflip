package de.goork.songflip.core.util

import de.goork.songflip.core.model.MusicEntityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UrlUtilsTest {

    @Test
    fun testSpotifyUrlNormalization() {
        val dirtyUrl = "https://open.spotify.com/track/7JRnqsOyndSyuafJxCwDXJ?si=gyfVOye7SoSdgLod0PJAew&utm_source=whatsapp&context=spotify%3Aplaylist%3A37i9dQZF1F5p3rmiWPIYgZ&rowId=d5bd0eafe40e9b29b1d3"
        val normalized = UrlUtils.normalizeUrl(dirtyUrl)
        assertEquals("https://open.spotify.com/track/7JRnqsOyndSyuafJxCwDXJ", normalized)

        val intlUrl = "https://open.spotify.com/intl-de/album/12345?si=abc"
        assertEquals("https://open.spotify.com/album/12345", UrlUtils.normalizeUrl(intlUrl))

        val artistUrl = "https://open.spotify.com/artist/0OdUWJ0sBjDrqHygGUXeCF?si=xyz"
        assertEquals("https://open.spotify.com/artist/0OdUWJ0sBjDrqHygGUXeCF", UrlUtils.normalizeUrl(artistUrl))

        val prereleaseUrl = "https://open.spotify.com/intl-de/prerelease/1W89OcXOpDWuI5FQrmrHvt?si=938321d2091446c0"
        assertEquals("https://open.spotify.com/prerelease/1W89OcXOpDWuI5FQrmrHvt", UrlUtils.normalizeUrl(prereleaseUrl))
    }

    @Test
    fun testAppleMusicUrlNormalization() {
        val dirtyTrack = "https://music.apple.com/de/album/letzter-tanz-feat-bibiza/1761769878?i=1761770183&uo=4&at=123"
        assertEquals("https://music.apple.com/de/album/letzter-tanz-feat-bibiza/1761769878?i=1761770183", UrlUtils.normalizeUrl(dirtyTrack))

        val dirtyAlbum = "https://music.apple.com/de/album/bohemian-rhapsody/1440650428?uo=4&app=music"
        assertEquals("https://music.apple.com/de/album/bohemian-rhapsody/1440650428", UrlUtils.normalizeUrl(dirtyAlbum))

        val songUrl = "https://music.apple.com/de/song/cruel-summer/1468058171?uo=4"
        assertEquals("https://music.apple.com/de/song/cruel-summer/1468058171", UrlUtils.normalizeUrl(songUrl))
    }

    @Test
    fun testAppleMusicStrictParameterParsing() {
        // Audit #L11: Ensure parameters like ?api= or ?multi= are not mistaken for track id ?i=
        val trackUrl = "https://music.apple.com/us/album/test/12345?i=987654"
        val nonTrackUrl = "https://music.apple.com/us/album/test/12345?api=987654&multi=true"

        assertEquals("987654", UrlUtils.extractAppleMusicTrackId(trackUrl))
        assertNull(UrlUtils.extractAppleMusicTrackId(nonTrackUrl))
        assertTrue(UrlUtils.hasAppleMusicTrackId(trackUrl))
        assertFalse(UrlUtils.hasAppleMusicTrackId(nonTrackUrl))

        // Normalization must strip ?api=... on album URL instead of appending it as ?i=
        assertEquals("https://music.apple.com/us/album/test/12345", UrlUtils.normalizeUrl(nonTrackUrl))
        assertFalse(UrlUtils.isAlbumUrl(trackUrl))
        assertTrue(UrlUtils.isAlbumUrl(nonTrackUrl))
    }

    @Test
    fun testYouTubeUrlNormalization() {
        val dirtyYt = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=123&feature=shared"
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", UrlUtils.normalizeUrl(dirtyYt))

        val dirtyYtMusic = "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=123"
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", UrlUtils.normalizeUrl(dirtyYtMusic))

        val dirtyShort = "https://youtu.be/dQw4w9WgXcQ?si=123"
        assertEquals("https://youtu.be/dQw4w9WgXcQ", UrlUtils.normalizeUrl(dirtyShort))
    }

    @Test
    fun testDeezerUrlNormalization() {
        val dirtyDeezer = "https://www.deezer.com/de/track/3506388961?utm_source=whatsapp"
        assertEquals("https://www.deezer.com/track/3506388961", UrlUtils.normalizeUrl(dirtyDeezer))

        val dirtyAlbum = "https://www.deezer.com/en/album/123456?utm_campaign=share"
        assertEquals("https://www.deezer.com/album/123456", UrlUtils.normalizeUrl(dirtyAlbum))

        val smartlinkTrack = "https://link.deezer.com/?awf=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0&dest=https%3A%2F%2Fwww.deezer.com%2Ftrack%2F590411542%3Fhost%3D0"
        assertEquals("https://www.deezer.com/track/590411542", UrlUtils.normalizeUrl(smartlinkTrack))

        val smartlinkAlbum = "https://link.deezer.com/?dest=https%3A%2F%2Fwww.deezer.com%2Falbum%2F79444862"
        assertEquals("https://www.deezer.com/album/79444862", UrlUtils.normalizeUrl(smartlinkAlbum))

        val smartlinkPlaylist = "https://link.deezer.com/?dest=https%3A%2F%2Fwww.deezer.com%2Fplaylist%2F9876543"
        assertEquals("https://www.deezer.com/playlist/9876543", UrlUtils.normalizeUrl(smartlinkPlaylist))
    }

    @Test
    fun testAmazonAndTidalUrlNormalization() {
        val dirtyAmazonTrack = "https://music.amazon.de/albums/B004G92QE4?trackAsin=B004G8Z8UO&ref=dm_sh_cp"
        assertEquals("https://music.amazon.de/albums/B004G92QE4?trackAsin=B004G8Z8UO", UrlUtils.normalizeUrl(dirtyAmazonTrack))

        val dirtyAmazonCaTrack = "https://music.amazon.ca/albums/B004G92QE4?trackAsin=B004G8Z8UO&ref=dm_sh_cp"
        assertEquals("https://music.amazon.ca/albums/B004G92QE4?trackAsin=B004G8Z8UO", UrlUtils.normalizeUrl(dirtyAmazonCaTrack))

        val dirtyAmazonAlbum = "https://music.amazon.de/albums/B004G92QE4?ref=dm_sh_cp"
        assertEquals("https://music.amazon.de/albums/B004G92QE4", UrlUtils.normalizeUrl(dirtyAmazonAlbum))

        val dirtyTidal = "https://listen.tidal.com/track/196435445?ref=share"
        assertEquals("https://tidal.com/browse/track/196435445", UrlUtils.normalizeUrl(dirtyTidal))

        val dirtyTidalWww = "https://www.tidal.com/browse/track/196435445?ref=share"
        assertEquals("https://tidal.com/browse/track/196435445", UrlUtils.normalizeUrl(dirtyTidalWww))
    }

    @Test
    fun testSoundCloudAndBandcampUrlNormalization() {
        val dirtySoundCloud = "https://soundcloud.com/octobersveryown/drake-gods-plan?si=12345&utm_source=clipboard"
        assertEquals("https://soundcloud.com/octobersveryown/drake-gods-plan", UrlUtils.normalizeUrl(dirtySoundCloud))

        val dirtySoundCloudSet = "https://soundcloud.com/octobersveryown/sets/more-life?si=67890&utm_source=clipboard"
        assertEquals("https://soundcloud.com/octobersveryown/sets/more-life", UrlUtils.normalizeUrl(dirtySoundCloudSet))
        assertTrue(UrlUtils.isPlaylistUrl(UrlUtils.normalizeUrl(dirtySoundCloudSet)))

        val dirtyBandcampTrack = "https://radiohead.bandcamp.com/track/reckoner?from=search&search_item_id=123"
        assertEquals("https://radiohead.bandcamp.com/track/reckoner", UrlUtils.normalizeUrl(dirtyBandcampTrack))

        val dirtyBandcampAlbum = "https://artist.bandcamp.com/album/greatest-hits?from=fanpub_fb"
        assertEquals("https://artist.bandcamp.com/album/greatest-hits", UrlUtils.normalizeUrl(dirtyBandcampAlbum))
    }

    @Test
    fun testCleanSearchQuery() {
        assertEquals("Bohemian Rhapsody", UrlUtils.cleanSearchQuery("Bohemian Rhapsody - 2011 Remaster"))
        assertEquals("Hotel California", UrlUtils.cleanSearchQuery("Hotel California (Remastered 2013)"))
        assertEquals("Billie Jean", UrlUtils.cleanSearchQuery("Billie Jean [Single Version]"))
        assertEquals("Letzter Tanz", UrlUtils.cleanSearchQuery("Letzter Tanz (Live at Rock am Ring)"))
        assertEquals("Wenn du dumm bist", UrlUtils.cleanSearchQuery("Wenn du dumm bist"))
        assertEquals("In The End", UrlUtils.cleanSearchQuery("In The End (Album Version)"))
        assertEquals("Du Hast", UrlUtils.cleanSearchQuery("Du Hast - Radio Edit"))
        assertEquals("Lanz Precht", UrlUtils.cleanSearchQuery("Lanz + Precht"))
        assertEquals("Fest Flauschig", UrlUtils.cleanSearchQuery("Fest & Flauschig"))
        assertEquals("Folge 1 Titel", UrlUtils.cleanSearchQuery("Folge 1: \"Titel\""))
        assertEquals("Huberman Lab 124", UrlUtils.cleanSearchQuery("🎙️ Huberman Lab #124 🔥"))
        assertEquals("Huberman Lab", UrlUtils.cleanSearchQuery("🎙️ Huberman Lab 🔥"))
    }

    @Test
    fun testExtractCleanUrl() {
        assertEquals(
            "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            UrlUtils.extractCleanUrl("Hör dir das an: https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv! Voll gut!")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.extractCleanUrl("(Link: https://music.youtube.com/watch?v=dQw4w9WgXcQ)")
        )
        assertEquals(
            "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            UrlUtils.extractCleanUrl("<https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv>")
        )
        assertNull(UrlUtils.extractCleanUrl("Hier ist kein Link vorhanden"))
    }

    @Test
    fun testShortLinkDetection() {
        assertTrue(UrlUtils.isShortLinkDomain("https://spotify.link/AbCdEf"))
        assertTrue(UrlUtils.isShortLinkDomain("https://spotify.app.link/AbCdEf"))
        assertTrue(UrlUtils.isShortLinkDomain("https://spoti.fi/3abc"))
        assertTrue(UrlUtils.isShortLinkDomain("https://amzn.to/12345"))
        assertTrue(UrlUtils.isShortLinkDomain("https://amzn.eu/d/12345"))
        assertTrue(UrlUtils.isShortLinkDomain("https://amzn.asia/d/12345"))
        assertTrue(UrlUtils.isShortLinkDomain("https://a.co/d/12345"))
        assertTrue(UrlUtils.isShortLinkDomain("https://deezer.page.link/xyz"))
        assertTrue(UrlUtils.isShortLinkDomain("https://tidal.link/12345"))
        assertTrue(UrlUtils.isShortLinkDomain("https://apple.co/abc"))
        assertTrue(UrlUtils.isShortLinkDomain("https://on.soundcloud.com/xyz123"))
        assertTrue(UrlUtils.isShortLinkDomain("https://soundcloud.app.goo.gl/xyz"))
        assertEquals(
            "https://soundcloud.com/forss/flickermood",
            UrlUtils.unwrapSocialRedirectUrl("https://soundcloud.app.goo.gl/?link=https%3A%2F%2Fsoundcloud.com%2Fforss%2Fflickermood&apn=com.soundcloud.android")
        )
        assertTrue(UrlUtils.isShortLinkDomain("https://www.shazam.com/track/558906383/stay"))
        assertTrue(UrlUtils.isShortLinkDomain("https://shazam.com/track/123"))
        assertFalse(UrlUtils.isShortLinkDomain("https://open.spotify.com/track/123"))
        assertFalse(UrlUtils.isShortLinkDomain("https://music.youtube.com/watch?v=123"))
    }

    @Test
    fun testContentTypeDetection() {
        assertTrue(UrlUtils.isPlaylistUrl("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertTrue(UrlUtils.isPlaylistUrl("https://open.spotify.com/intl-de/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertTrue(UrlUtils.isPlaylistUrl("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertTrue(UrlUtils.isPlaylistUrl("https://music.apple.com/de/playlist/heavy-metal/pl.u-12345"))
        assertTrue(UrlUtils.isPlaylistUrl("https://music.youtube.com/playlist?list=PL12345"))
        assertTrue(UrlUtils.isPlaylistUrl("https://www.youtube.com/playlist?list=PL12345"))
        assertTrue(UrlUtils.isPlaylistUrl("https://www.deezer.com/playlist/123456789"))
        assertTrue(UrlUtils.isPlaylistUrl("https://link.deezer.com/playlist/123456789"))
        assertFalse(UrlUtils.isPlaylistUrl("https://link.deezer.com/s/abcdef"))
        assertFalse(UrlUtils.isPlaylistUrl("https://deezer.page.link/12345"))
        assertTrue(UrlUtils.isPlaylistUrl("https://tidal.com/browse/playlist/abc-123"))
        assertTrue(UrlUtils.isPlaylistUrl("https://music.amazon.com/playlists/B07XYZ"))
        assertTrue(UrlUtils.isPlaylistUrl("https://soundcloud.com/octobersveryown/sets/more-life"))
        assertFalse(UrlUtils.isPlaylistUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertFalse(UrlUtils.isPlaylistUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL12345"))

        assertTrue(UrlUtils.isPodcastUrl("https://open.spotify.com/episode/512ZrAYQURlzyRs99vS24C"))
        assertTrue(UrlUtils.isPodcastUrl("https://open.spotify.com/show/4rOoJ6Egrf8K2IrywzwOMk"))
        assertTrue(UrlUtils.isPodcastUrl("https://open.spotify.com/intl-de/episode/512ZrAYQURlzyRs99vS24C"))
        assertTrue(UrlUtils.isPodcastUrl("spotify:episode:512ZrAYQURlzyRs99vS24C"))
        assertTrue(UrlUtils.isPodcastUrl("https://podcasts.apple.com/us/podcast/huberman-lab/id1545953110"))
        assertTrue(UrlUtils.isPodcastUrl("https://music.amazon.com/podcasts/b08jj8jkvx"))
        assertTrue(UrlUtils.isPodcastUrl("https://www.deezer.com/show/123456"))
        assertTrue(UrlUtils.isPodcastUrl("https://www.deezer.com/episode/987654"))
        assertTrue(UrlUtils.isPodcastUrl("https://music.youtube.com/podcast/12345"))
        assertTrue(UrlUtils.isPodcastUrl("https://pca.st/episode/12345"))
        assertTrue(UrlUtils.isPodcastUrl("https://pca.st/12345"))

        assertTrue(UrlUtils.isAudiobookUrl("https://open.spotify.com/audiobook/74G4N4aA6f1GqWwZpW2J8D"))
        assertTrue(UrlUtils.isAudiobookUrl("spotify:audiobook:74G4N4aA6f1GqWwZpW2J8D"))
        assertTrue(UrlUtils.isAudiobookUrl("https://books.apple.com/us/audiobook/atomic-habits/id1440842065"))
        assertTrue(UrlUtils.isAudiobookUrl("https://www.audible.com/pd/Atomic-Habits-Audiobook/B07RFSSYBH"))
        assertTrue(UrlUtils.isAudiobookUrl("https://www.audible.de/pd/12345"))

        assertTrue(UrlUtils.isPodcastOrAudiobookUrl("https://open.spotify.com/episode/123"))
        assertTrue(UrlUtils.isPodcastOrAudiobookUrl("https://open.spotify.com/audiobook/123"))
        assertFalse(UrlUtils.isPodcastOrAudiobookUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))

        assertEquals(de.goork.songflip.core.model.MusicEntityType.PODCAST, UrlUtils.detectEntityType("https://open.spotify.com/episode/512ZrAYQURlzyRs99vS24C"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.AUDIOBOOK, UrlUtils.detectEntityType("https://open.spotify.com/audiobook/74G4N4aA6f1GqWwZpW2J8D"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.PLAYLIST, UrlUtils.detectEntityType("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.TRACK, UrlUtils.detectEntityType("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.ALBUM, UrlUtils.detectEntityType("https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3"))
        assertTrue(UrlUtils.isPreReleaseUrl("https://open.spotify.com/prerelease/1W89OcXOpDWuI5FQrmrHvt?si=123"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.PRE_RELEASE, UrlUtils.detectEntityType("https://open.spotify.com/prerelease/1W89OcXOpDWuI5FQrmrHvt"))

        assertEquals(de.goork.songflip.core.model.MusicPlatform.SPOTIFY, UrlUtils.detectPlatform("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.APPLE_MUSIC, UrlUtils.detectPlatform("https://music.apple.com/de/playlist/heavy-metal/pl.u-12345"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.YOUTUBE_MUSIC, UrlUtils.detectPlatform("https://music.youtube.com/playlist?list=PL12345"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.AUDIOMACK, UrlUtils.detectPlatform("https://audiomack.com/eminem/song/houdini"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.IDAGIO, UrlUtils.detectPlatform("https://app.idagio.com/recordings/12345"))

        assertTrue(UrlUtils.isAlbumUrl("https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3"))
        assertTrue(UrlUtils.isAlbumUrl("https://music.apple.com/de/album/a-night-at-the-opera/1440650428"))
        assertTrue(UrlUtils.isAlbumUrl("https://artist.bandcamp.com/album/in-rainbows"))
        assertTrue(UrlUtils.isAlbumUrl("https://www.beatport.com/release/some-techno-ep/43210"))
        assertFalse(UrlUtils.isAlbumUrl("https://music.apple.com/de/album/a-night-at-the-opera/1440650428?i=1440650711"))
        assertFalse(UrlUtils.isAlbumUrl("https://example.com/album-reviews/queen"))
        assertFalse(UrlUtils.isAlbumUrl("https://example.com/albumart.jpg"))

        assertTrue(UrlUtils.isSearchUrl("https://open.spotify.com/search/Queen"))
        assertTrue(UrlUtils.isSearchUrl("https://music.apple.com/de/search?term=queen"))
        assertTrue(UrlUtils.isSearchUrl("https://soundcloud.com/search?q=skrillex"))
        assertTrue(UrlUtils.isSearchUrl("https://bandcamp.com/search?q=radiohead"))

        // Strict domain matching (Issue #57 M3)
        assertNull(UrlUtils.detectPlatform("https://notspotify.com/track/123"))
        assertNull(UrlUtils.detectPlatform("https://fake-apple.com/album/123"))
        assertNull(UrlUtils.detectPlatform("https://evil-deezer.com/track/123"))
        assertFalse(UrlUtils.isSearchUrl("https://evil-spotify.com/search/queen"))
    }

    @Test
    fun testSearchQueryExtractionAndBuilding() {
        val spotifySearch = UrlUtils.extractSearchQuery("https://open.spotify.com/search/Queen%20Bohemian%20Rhapsody")
        assertEquals("Queen Bohemian Rhapsody", spotifySearch)

        val utf8UmlautSearch = UrlUtils.extractSearchQuery("https://open.spotify.com/search/%C3%84rzte%20Schrei%20nach%20Liebe")
        assertEquals("Ärzte Schrei nach Liebe", utf8UmlautSearch)

        val appleSearch = UrlUtils.extractSearchQuery("https://music.apple.com/de/search?term=Queen%20Bohemian")
        assertEquals("Queen Bohemian", appleSearch)

        val soundCloudSearch = UrlUtils.extractSearchQuery("https://soundcloud.com/search?q=Skrillex%20Rumble")
        assertEquals("Skrillex Rumble", soundCloudSearch)

        val bandcampSearch = UrlUtils.extractSearchQuery("https://bandcamp.com/search?q=Radiohead%20Reckoner")
        assertEquals("Radiohead Reckoner", bandcampSearch)

        val builtYt = UrlUtils.buildSearchUrl("Queen Bohemian", "youtubeMusic")
        assertEquals("https://music.youtube.com/search?q=Queen%20Bohemian", builtYt)

        val builtSpotify = UrlUtils.buildSearchUrl("Queen Bohemian", "spotify")
        assertEquals("https://open.spotify.com/search/Queen%20Bohemian", builtSpotify)

        val builtSoundCloud = UrlUtils.buildSearchUrl("Skrillex Rumble", "soundcloud")
        assertEquals("https://soundcloud.com/search?q=Skrillex%20Rumble", builtSoundCloud)

        val builtBandcamp = UrlUtils.buildSearchUrl("Radiohead Reckoner", "bandcamp")
        assertEquals("https://bandcamp.com/search?q=Radiohead%20Reckoner", builtBandcamp)

        val builtAudiomack = UrlUtils.buildSearchUrl("Eminem Houdini", "audiomack")
        assertEquals("https://audiomack.com/search?q=Eminem%20Houdini", builtAudiomack)

        val builtIdagio = UrlUtils.buildSearchUrl("Beethoven Symphony No. 5", "idagio")
        assertEquals("https://app.idagio.com/search?q=Beethoven%20Symphony%20No.%205", builtIdagio)

        val builtQobuz = UrlUtils.buildSearchUrl("Romare The Blues", "qobuz")
        assertEquals("https://play.qobuz.com/search?q=Romare%20The%20Blues", builtQobuz)
    }

    @Test
    fun testNativeAppUriConversion() {
        // Spotify
        assertEquals("spotify:track:4u7EnebtmKWzUH433cf5Qv", UrlUtils.toNativeAppUri("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv", "spotify"))
        assertEquals("spotify:track:4u7EnebtmKWzUH433cf5Qv", UrlUtils.toNativeAppUri("https://open.spotify.com/intl-de/track/4u7EnebtmKWzUH433cf5Qv?si=123", "spotify"))
        assertEquals("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M", UrlUtils.toNativeAppUri("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", "spotify"))
        assertEquals("spotify:prerelease:1W89OcXOpDWuI5FQrmrHvt", UrlUtils.toNativeAppUri("https://open.spotify.com/prerelease/1W89OcXOpDWuI5FQrmrHvt?si=123", "spotify"))

        // Deezer
        assertEquals("deezer://www.deezer.com/track/12345", UrlUtils.toNativeAppUri("https://www.deezer.com/track/12345", "deezer"))
        assertEquals("deezer://www.deezer.com/track/12345", UrlUtils.toNativeAppUri("https://www.deezer.com/de/track/12345?utm_source=test", "deezer"))
        assertEquals("deezer://www.deezer.com/album/67890", UrlUtils.toNativeAppUri("https://www.deezer.com/fr/album/67890", "deezer"))

        // Tidal
        assertEquals("tidal://track/12345", UrlUtils.toNativeAppUri("https://listen.tidal.com/track/12345", "tidal"))
        assertEquals("tidal://track/12345", UrlUtils.toNativeAppUri("https://tidal.com/browse/track/12345", "tidal"))
        assertEquals("tidal://track/12345", UrlUtils.toNativeAppUri("https://tidal.com/de/browse/track/12345", "tidal"))

        // Apple Music
        assertEquals("music://music.apple.com/de/album/test/123", UrlUtils.toNativeAppUri("https://music.apple.com/de/album/test/123", "appleMusic"))
        assertEquals("music://music.apple.com/de/album/test/123", UrlUtils.toNativeAppUri("https://geo.music.apple.com/de/album/test/123", "appleMusic"))

        // Amazon Music: custom scheme for direct catalog entities; keep HTTPS for search fallbacks & self-heal legacy cached amznmp3:// search URIs (#306)
        assertEquals("amznmp3://music.amazon.com/albums/B004G92QE4", UrlUtils.toNativeAppUri("https://music.amazon.de/albums/B004G92QE4", "amazonMusic"))
        assertEquals("amznmp3://music.amazon.com/albums/B004G92QE4", UrlUtils.toNativeAppUri("https://music.amazon.co.uk/albums/B004G92QE4", "amazonMusic"))
        assertEquals("amznmp3://music.amazon.com/albums/B004G92QE4", UrlUtils.toNativeAppUri("https://music.amazon.ca/albums/B004G92QE4", "amazonMusic"))
        assertEquals(
            "amznmp3://music.amazon.com/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS",
            UrlUtils.toNativeAppUri("https://music.amazon.de/albums/B0DZTQLXGX?trackAsin=B0DZTSF3YS", "amazonMusic")
        )
        assertEquals(
            "https://music.amazon.com/search/Kosheen%20Hide%20U",
            UrlUtils.toNativeAppUri("https://music.amazon.com/search/Kosheen%20Hide%20U", "amazonMusic")
        )
        assertEquals(
            "https://music.amazon.de/search/Kosheen%20Hide%20U",
            UrlUtils.toNativeAppUri("https://music.amazon.de/search/Kosheen%20Hide%20U", "amazonMusic")
        )
        assertEquals(
            "https://music.amazon.com/search/Kosheen%20Hide%20U",
            UrlUtils.toNativeAppUri("amznmp3://music.amazon.com/search/Kosheen%20Hide%20U", "amazonMusic")
        )

        // YouTube Music
        assertEquals("youtubemusic://music.youtube.com/watch?v=dQw4w9WgXcQ", UrlUtils.toNativeAppUri("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic"))
        assertEquals("youtubemusic://music.youtube.com/watch?v=dQw4w9WgXcQ", UrlUtils.toNativeAppUri("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic"))
        assertEquals("youtubemusic://music.youtube.com/watch?v=dQw4w9WgXcQ", UrlUtils.toNativeAppUri("https://music.music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic"))

        // SoundCloud: HTTPS App Links for text slugs/search; preserve numeric custom-scheme IDs; self-heal legacy slug schemes
        assertEquals("https://soundcloud.com/octobersveryown/drake-gods-plan", UrlUtils.toNativeAppUri("https://soundcloud.com/octobersveryown/drake-gods-plan", "soundcloud"))
        assertEquals("https://soundcloud.com/octobersveryown/drake-gods-plan", UrlUtils.toNativeAppUri("https://m.soundcloud.com/octobersveryown/drake-gods-plan?utm_source=clipboard", "soundcloud"))
        assertEquals("https://soundcloud.com/search?q=Skrillex%20Rumble", UrlUtils.toNativeAppUri("https://soundcloud.com/search?q=Skrillex%20Rumble", "soundcloud"))
        assertEquals("https://soundcloud.com/octobersveryown/drake-gods-plan", UrlUtils.toNativeAppUri("soundcloud://tracks/octobersveryown/drake-gods-plan", "soundcloud"))
        assertEquals("https://soundcloud.com/search?q=Skrillex%20Rumble", UrlUtils.toNativeAppUri("soundcloud://search?q=Skrillex%20Rumble", "soundcloud"))
        assertEquals("soundcloud://tracks:725908549", UrlUtils.toNativeAppUri("soundcloud://tracks:725908549", "soundcloud"))
        assertEquals("soundcloud://sounds:725908549", UrlUtils.toNativeAppUri("soundcloud://sounds:725908549", "soundcloud"))

        // Qobuz with optional slug (uses official qobuzapp:// native scheme and self-heals legacy qobuz://)
        assertEquals("qobuzapp://track/123456", UrlUtils.toNativeAppUri("https://www.qobuz.com/de-de/track/bohemian-rhapsody/123456", "qobuz"))
        assertEquals("qobuzapp://album/abc123", UrlUtils.toNativeAppUri("https://open.qobuz.com/album/some-slug/abc123", "qobuz"))
        assertEquals("qobuzapp://artist/43821", UrlUtils.toNativeAppUri("https://open.qobuz.com/artist/43821", "qobuz"))
        assertEquals("qobuzapp://playlist/999888", UrlUtils.toNativeAppUri("https://open.qobuz.com/playlist/999888", "qobuz"))
        assertEquals("qobuzapp://track/123456", UrlUtils.toNativeAppUri("qobuz://track/123456", "qobuz"))
        assertEquals("https://play.qobuz.com/search?q=Queen", UrlUtils.formatTargetUrl("https://www.qobuz.com/us-en/search/tracks?q=Queen", "qobuz"))
        assertEquals("https://play.qobuz.com/search?q=Queen", UrlUtils.toWebFallbackUrl("https://www.qobuz.com/us-en/search/tracks?q=Queen", "qobuz"))
    }

    @Test
    fun testFormatTargetUrlYouTubeMusic() {
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://music.music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.formatTargetUrl("https://youtu.be/dQw4w9WgXcQ", "youtubeMusic")
        )
        assertEquals(
            "https://music.youtube.com/playlist?list=PL123",
            UrlUtils.formatTargetUrl("https://www.youtube.com/playlist?list=PL123", "youtubeMusic")
        )
    }

    @Test
    fun testNormalizeToSongLinkDirectUrl() {
        assertEquals(
            "https://album.link/https://music.amazon.com/albums/B004G92QE4",
            UrlUtils.normalizeToSongLinkDirectUrl("https://music.amazon.ca/albums/B004G92QE4")
        )
        assertEquals(
            "https://album.link/https://music.amazon.com/albums/B004G92QE4",
            UrlUtils.normalizeToSongLinkDirectUrl("https://music.amazon.de/albums/B004G92QE4")
        )
    }

    @Test
    fun testSocialSessionDetection() {
        assertTrue(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/blend/closedinvite?blendId=123"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/jam/join/abc1234"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("spotify:blend:123"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("spotify:jam:abc"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/live/123"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/user/spotify_fan"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("spotify:user:12345"))
        assertTrue(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/collection/tracks"))

        assertFalse(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertFalse(UrlUtils.isSocialOrSessionUrl("https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3"))

        assertEquals(
            de.goork.songflip.core.model.MusicEntityType.SOCIAL_SESSION,
            UrlUtils.detectEntityType("https://open.spotify.com/blend/closedinvite?blendId=123")
        )
    }

    @Test
    fun testYouTubeShortsSupport() {
        val shortsUrl = "https://www.youtube.com/shorts/dQw4w9WgXcQ?feature=share"
        val normalized = UrlUtils.normalizeUrl(shortsUrl)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", normalized)

        val direct = UrlUtils.normalizeToSongLinkDirectUrl(shortsUrl)
        assertEquals("https://song.link/y/dQw4w9WgXcQ", direct)

        assertEquals(
            de.goork.songflip.core.model.MusicEntityType.TRACK,
            UrlUtils.detectEntityType(shortsUrl)
        )
    }

    @Test
    fun testExtractDomain() {
        assertEquals("open.spotify.com", UrlUtils.extractDomain("https://open.spotify.com/track/123?si=abc"))
        assertEquals("music.apple.com", UrlUtils.extractDomain("https://music.apple.com/album/456"))
        assertEquals("youtu.be", UrlUtils.extractDomain("http://youtu.be/abc"))
        assertEquals("deezer.page.link", UrlUtils.extractDomain("https://deezer.page.link/xyz"))
        assertEquals("unknown", UrlUtils.extractDomain(""))
        // Security: Reject userinfo (@) host-spoofing / phishing bypass (#213)
        assertEquals("unknown", UrlUtils.extractDomain("https://open.spotify.com:x@evil.com/track/123"))
        assertEquals("unknown", UrlUtils.extractDomain("https://music.apple.com@evil.com/album/456"))
    }

    @Test
    fun testToWebFallbackUrl() {
        // YouTube Music watch link converted to non-paywalled standard YouTube
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.toWebFallbackUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        // YouTube Music playlist link converted to standard YouTube playlist
        assertEquals(
            "https://www.youtube.com/playlist?list=PL12345",
            UrlUtils.toWebFallbackUrl("https://music.youtube.com/playlist?list=PL12345", "youtubeMusic")
        )
        // YouTube Music search converted to standard YouTube results
        assertEquals(
            "https://www.youtube.com/results?search_query=Queen%20Bohemian",
            UrlUtils.toWebFallbackUrl("https://music.youtube.com/search?q=Queen%20Bohemian", "youtubeMusic")
        )
        // YouTube Music queue / zeroOAuth link converted to standard YouTube
        assertEquals(
            "https://www.youtube.com/watch_videos?video_ids=vid1,vid2",
            UrlUtils.toWebFallbackUrl("https://music.youtube.com/watch_videos?video_ids=vid1,vid2", "youtubeMusic")
        )
        // Native scheme converted to standard YouTube web
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.toWebFallbackUrl("youtubemusic://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic")
        )
        // Other platforms remain untouched
        assertEquals(
            "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            UrlUtils.toWebFallbackUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv", "spotify")
        )
    }

    @Test
    fun testPodcastUrlBuilders() {
        val searchUrl = UrlUtils.buildPodcastSearchUrl("Huberman Lab Strength", "spotify")
        assertEquals("https://open.spotify.com/search/Huberman%20Lab%20Strength", searchUrl)

        val appleSearch = UrlUtils.buildPodcastSearchUrl("Huberman Lab Strength", "appleMusic")
        assertEquals("https://podcasts.apple.com/search?term=Huberman%20Lab%20Strength", appleSearch)

        val pocketCastsSearch = UrlUtils.buildPodcastSearchUrl("Huberman Lab", "pocketCasts")
        assertEquals("https://play.pocketcasts.com/podcasts/search?q=Huberman%20Lab", pocketCastsSearch)

        val pocketCastsWithSpecialChars = UrlUtils.buildPodcastSearchUrl("Lanz + Precht", "pocketCasts")
        assertEquals("https://play.pocketcasts.com/podcasts/search?q=Lanz%20Precht", pocketCastsWithSpecialChars)

        val spotifyNative = UrlUtils.toPodcastNativeAppUri("spotify", "Huberman Lab")
        assertEquals("spotify:search:Huberman%20Lab", spotifyNative)

        val appleNative = UrlUtils.toPodcastNativeAppUri("applePodcasts", "Huberman Lab")
        assertEquals("podcast://podcasts.apple.com/search?term=Huberman%20Lab", appleNative)

        val pcNative = UrlUtils.toPodcastNativeAppUri("pocketCasts", "Huberman Lab")
        assertEquals("pocketcasts://search?q=Huberman%20Lab", pcNative)
    }

    @Test
    fun testIsSongFlipUrl() {
        assertTrue(UrlUtils.isSongFlipUrl("https://download.songflip.link"))
        assertTrue(UrlUtils.isSongFlipUrl("https://download.songflip.link/promo"))
        assertTrue(UrlUtils.isSongFlipUrl("https://songflip.link/s/abc123def456"))
        assertTrue(UrlUtils.isSongFlipUrl("https://share.songflip.link/abc"))
        assertTrue(UrlUtils.isSongFlipUrl("http://songflip.de"))
        assertTrue(UrlUtils.isSongFlipUrl("https://songflip.app/terms"))
        assertTrue(UrlUtils.isSongFlipUrl("https://songflip-web.web.app/redeemPromoCode"))
        assertTrue(UrlUtils.isSongFlipUrl("https://songflip-web.firebaseapp.com"))

        assertFalse(UrlUtils.isSongFlipUrl("https://open.spotify.com/track/123"))
        assertFalse(UrlUtils.isSongFlipUrl("https://music.apple.com/album/123"))
        assertFalse(UrlUtils.isSongFlipUrl("https://youtube.com/watch?v=123"))
        assertFalse(UrlUtils.isSongFlipUrl("https://google.com"))
        assertFalse(UrlUtils.isSongFlipUrl(""))
    }

    @Test
    fun testIsSupportedMusicOrAggregatorUrl() {
        // Supported music & podcast platforms
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://music.apple.com/de/album/test/123?i=456"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.deezer.com/track/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://tidal.com/browse/track/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://music.amazon.de/albums/B001"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://soundcloud.com/artist/track"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://artist.bandcamp.com/track/song"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://open.qobuz.com/track/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.beatport.com/track/slug/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://pca.st/episode/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.audible.de/pd/B001"))

        // Supported music aggregators & discovery links
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://song.link/s/4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://album.link/i/123456"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://odesli.co/s/123"))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.shazam.com/track/12345/song"))

        // Foreign / unsupported social video & generic web links (#132)
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://vm.tiktok.com/ZGe12345/"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.tiktok.com/@user/video/123456"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.instagram.com/reel/C123456/"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://musiccloud.io/track/123"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://www.reddit.com/r/music/comments/123"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl(""))

        // Security checks: userinfo bypass, subdomains and generic page.link (#213)
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://open.spotify.com:x@evil.com/track/123"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://music.amazon.evil.com/albums/B001"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://evil.page.link/abc"))
    }

    @Test
    fun testIsSafeTargetUrlSecurity() {
        assertTrue(UrlUtils.isSafeTargetUrl("https://open.spotify.com/track/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://music.amazon.de/albums/B001"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://music.amazon.co.uk/albums/B001"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://deezer.page.link/xyz"))

        // Reject plain HTTP (#213)
        assertFalse(UrlUtils.isSafeTargetUrl("http://open.spotify.com/track/123"))

        // Reject Userinfo spoofing attacks (#213)
        assertFalse(UrlUtils.isSafeTargetUrl("https://open.spotify.com:password@attacker.com/track/123"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://open.spotify.com@attacker.com/track/123"))

        // Reject fake Amazon subdomains
        assertFalse(UrlUtils.isSafeTargetUrl("https://music.amazon.attacker.com/albums/123"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://amazon.attacker.com/albums/123"))

        // Reject generic page.link (unresolved dynamic links)
        assertFalse(UrlUtils.isSafeTargetUrl("https://attacker.page.link/phishing"))
    }

    @Test
    fun testYouTubeMusicAlbumClassification() {
        val mprebUrl = "https://music.youtube.com/browse/MPREb_abc123XYZ"
        val olakUrl = "https://music.youtube.com/playlist?list=OLAK5uy_k1234567890abcdef"
        val regularPlaylistUrl = "https://music.youtube.com/playlist?list=PL1234567890abcdef"

        assertTrue(UrlUtils.isAlbumUrl(mprebUrl))
        assertFalse(UrlUtils.isPlaylistUrl(mprebUrl))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.ALBUM, UrlUtils.detectEntityType(mprebUrl))

        assertTrue(UrlUtils.isAlbumUrl(olakUrl))
        assertFalse(UrlUtils.isPlaylistUrl(olakUrl))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.ALBUM, UrlUtils.detectEntityType(olakUrl))

        assertFalse(UrlUtils.isAlbumUrl(regularPlaylistUrl))
        assertTrue(UrlUtils.isPlaylistUrl(regularPlaylistUrl))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.PLAYLIST, UrlUtils.detectEntityType(regularPlaylistUrl))
    }

    @Test
    fun testAlternativeClientUriConversion() {
        // Eclipse Music (Tidal single tracks -> debridmusic://, non-tracks -> null)
        assertEquals(
            "debridmusic://play/tidal/123456",
            UrlUtils.toAlternativeClientUri("https://tidal.com/browse/track/123456", "tidal", "com.eclipse.android")
        )
        assertNull(
            UrlUtils.toAlternativeClientUri("https://tidal.com/browse/album/123456", "tidal", "com.eclipse.android")
        )

        // Demus (YouTube Music on iOS -> demus://?url=https://www.youtube.com/watch?v=...)
        assertEquals(
            "demus://?url=https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.toAlternativeClientUri("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic", "demus")
        )

        // Yattee (YouTube Music on iOS -> yattee://watch?v=...)
        assertEquals(
            "yattee://watch?v=dQw4w9WgXcQ",
            UrlUtils.toAlternativeClientUri("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "youtubeMusic", "yattee")
        )

        // Marvis Pro (Apple Music on iOS -> marvispro://search?term=...&source=applemusic)
        assertEquals(
            "marvispro://search?term=Daft%20Punk%20Veridis%20Quo&source=applemusic",
            UrlUtils.toAlternativeClientUri(
                "https://music.apple.com/us/album/veridis-quo/697194953?i=697195787",
                "appleMusic",
                "marvispro",
                "Veridis Quo",
                "Daft Punk"
            )
        )

        // Joi Tunes (Apple Music on iOS -> joitunes://music.apple.com/...)
        assertEquals(
            "joitunes://music.apple.com/us/album/veridis-quo/697194953?i=697195787",
            UrlUtils.toAlternativeClientUri(
                "https://music.apple.com/us/album/veridis-quo/697194953?i=697195787",
                "appleMusic",
                "joitunes"
            )
        )
    }

    @Test
    fun testIsSafeTargetUrlAndNativeAppUri() {
        // Safe target URLs
        assertTrue(UrlUtils.isSafeTargetUrl("https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://music.apple.com/de/album/test/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://listen.tidal.com/track/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://www.deezer.com/track/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://music.amazon.de/albums/B001"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://play.qobuz.com/track/123"))

        // Malicious or invalid target URLs
        assertFalse(UrlUtils.isSafeTargetUrl("javascript:alert(1)"))
        assertFalse(UrlUtils.isSafeTargetUrl("file:///etc/passwd"))
        assertFalse(UrlUtils.isSafeTargetUrl("content://media/external/images"))
        assertFalse(UrlUtils.isSafeTargetUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://evil-attacker.com/steal"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://evil.com/audiobook/x"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://evil.com/?q=audible.com"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://evil.amazon.evil.com/show/123"))
        assertFalse(UrlUtils.isSafeTargetUrl("https://evil.amazon.evil.com/playlists/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://open.spotify.com/audiobook/123"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://www.audible.de/pd/Test/B012345"))
        assertFalse(UrlUtils.isSafeTargetUrl(""))

        // Safe native URIs
        assertTrue(UrlUtils.isSafeNativeAppUri("spotify:track:4u7EnebtmKWzUH433cf5Qv"))
        assertTrue(UrlUtils.isSafeNativeAppUri("tidal://track/123"))
        assertTrue(UrlUtils.isSafeNativeAppUri("deezer://track/123"))
        assertTrue(UrlUtils.isSafeNativeAppUri("qobuz://track/123"))
        assertTrue(UrlUtils.isSafeNativeAppUri("anghami://song/12345"))
        assertTrue(UrlUtils.isSafeNativeAppUri("podcast://podcasts.apple.com/search?term=test"))
        assertTrue(UrlUtils.isSafeNativeAppUri("https://music.youtube.com/watch?v=123"))

        // Malicious native URIs
        assertFalse(UrlUtils.isSafeNativeAppUri("javascript:alert(1)"))
        assertFalse(UrlUtils.isSafeNativeAppUri("file:///android_asset/something"))
        assertFalse(UrlUtils.isSafeNativeAppUri("content://com.android.providers.telephony"))
        assertFalse(UrlUtils.isSafeNativeAppUri("intent:#Intent;action=android.intent.action.VIEW;end"))
        assertFalse(UrlUtils.isSafeNativeAppUri("chrome://flags"))
        assertFalse(UrlUtils.isSafeNativeAppUri(""))
    }

    @Test
    fun testAnghamiUrlHandling() {
        // Platform detection
        assertEquals(de.goork.songflip.core.model.MusicPlatform.ANGHAMI, UrlUtils.detectPlatform("https://play.anghami.com/song/12345678"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.ANGHAMI, UrlUtils.detectPlatform("https://play.anghami.com/album/987654"))
        assertEquals(de.goork.songflip.core.model.MusicPlatform.ANGHAMI, UrlUtils.detectPlatform("https://anghami.com/song/12345678"))

        // Normalization
        assertEquals("https://play.anghami.com/song/12345678", UrlUtils.normalizeUrl("https://play.anghami.com/song/12345678?branch=xyz&referrer=abc"))
        assertEquals("https://play.anghami.com/album/987654", UrlUtils.normalizeUrl("https://play.anghami.com/album/987654?utm_source=share"))

        // Entity types
        assertEquals(de.goork.songflip.core.model.MusicEntityType.TRACK, UrlUtils.detectEntityType("https://play.anghami.com/song/12345678"))
        assertEquals(de.goork.songflip.core.model.MusicEntityType.ALBUM, UrlUtils.detectEntityType("https://play.anghami.com/album/987654"))

        // Supported check
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl("https://play.anghami.com/song/12345678"))
        assertTrue(UrlUtils.isSafeTargetUrl("https://play.anghami.com/song/12345678"))

        // Search URL builder
        val searchUrl = UrlUtils.buildSearchUrl("Amr Diab Tamally Maak", "anghami")
        assertTrue(searchUrl.contains("play.anghami.com/search"))
        assertTrue(searchUrl.contains("Amr") || searchUrl.contains("Amr%20Diab"))

        // Native URI
        assertEquals("anghami://song/12345678", UrlUtils.toNativeAppUri("https://play.anghami.com/song/12345678", "anghami"))
    }

    @Test
    fun testAllSupportedPlatformsEndToEndInvariants() {
        val sampleTrackUrls = mapOf(
            "youtubeMusic" to "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "appleMusic" to "https://music.apple.com/de/album/veridis-quo/697194953?i=697195787",
            "spotify" to "https://open.spotify.com/track/4u7EnebtmKWzUH433cf5Qv",
            "tidal" to "https://tidal.com/browse/track/196435445",
            "deezer" to "https://www.deezer.com/track/3506388961",
            "amazonMusic" to "https://music.amazon.com/albums/B004G92QE4?trackAsin=B004G8Z8UO",
            "soundcloud" to "https://soundcloud.com/octobersveryown/drake-gods-plan",
            "bandcamp" to "https://radiohead.bandcamp.com/track/reckoner",
            "qobuz" to "https://open.qobuz.com/track/1068442",
            "beatport" to "https://www.beatport.com/track/some-song/12345",
            "audiomack" to "https://audiomack.com/eminem/song/houdini",
            "idagio" to "https://app.idagio.com/recordings/12345",
            "anghami" to "https://play.anghami.com/song/12345678"
        )

        for (platform in de.goork.songflip.core.model.MusicPlatform.entries) {
            val key = platform.key
            val trackUrl = sampleTrackUrls[key]
            assertNotNull(trackUrl, "Missing sample track URL for $key")

            // 1. Search URL must be a valid, safe HTTPS URL recognized as search & belonging to the platform
            val searchUrl = UrlUtils.buildSearchUrl("Daft Punk Veridis Quo", key)
            assertTrue(searchUrl.startsWith("https://"), "Search URL for $key must start with https://: $searchUrl")
            assertTrue(UrlUtils.isSafeTargetUrl(searchUrl), "Search URL for $key must pass isSafeTargetUrl: $searchUrl")
            assertTrue(UrlUtils.isSearchUrl(searchUrl), "Search URL for $key must pass isSearchUrl: $searchUrl")
            assertEquals(platform, UrlUtils.detectPlatform(searchUrl), "Search URL for $key must map back to $platform")

            // 2. Direct track URL must pass normalization, platform detection, and safety checks
            val normalized = UrlUtils.normalizeUrl(trackUrl)
            assertTrue(UrlUtils.isSafeTargetUrl(normalized), "Normalized track URL for $key must pass isSafeTargetUrl: $normalized")
            assertEquals(platform, UrlUtils.detectPlatform(normalized), "Normalized track URL for $key must map to $platform")

            // 3. Native URI conversion must pass isSafeNativeAppUri
            val nativeUri = UrlUtils.toNativeAppUri(normalized, key)
            assertTrue(UrlUtils.isSafeNativeAppUri(nativeUri), "Native URI for $key must pass isSafeNativeAppUri: $nativeUri")

            // 4. Web fallback conversion must pass isSafeTargetUrl
            val webFallback = UrlUtils.toWebFallbackUrl(normalized, key)
            assertTrue(UrlUtils.isSafeTargetUrl(webFallback), "Web fallback URL for $key must pass isSafeTargetUrl: $webFallback")
        }
    }

    @Test
    fun testDetectUnsupportedKnownMusicService() {
        assertEquals("JioSaavn", UrlUtils.detectUnsupportedKnownMusicService("https://www.jiosaavn.com/song/tum-hi-ho/123"))
        assertEquals("Gaana", UrlUtils.detectUnsupportedKnownMusicService("https://gaana.com/song/tum-hi-ho"))
        assertEquals("Wynk Music", UrlUtils.detectUnsupportedKnownMusicService("https://wynk.in/music/song/tum-hi-ho/123"))
        assertEquals("KKBOX", UrlUtils.detectUnsupportedKnownMusicService("https://www.kkbox.com/tw/en/song/123"))
        assertNull(UrlUtils.detectUnsupportedKnownMusicService("https://open.spotify.com/track/123"))
        assertNull(UrlUtils.detectUnsupportedKnownMusicService("https://www.tiktok.com/@user/video/123"))
    }

    @Test
    fun testLastFmSourceOnlyParsing() {
        val trackUrl = "https://www.last.fm/music/Daft+Punk/_/Around+the+World"
        assertTrue(UrlUtils.isLastFmUrl(trackUrl))
        assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl(trackUrl))
        assertNull(UrlUtils.detectPlatform(trackUrl)) // Source-only, not a target platform
        assertFalse(UrlUtils.isAlbumUrl(trackUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "Daft Punk", title = "Around the World", isAlbum = false),
            UrlUtils.parseLastFmUrl(trackUrl)
        )

        val localizedTrackUrl = "https://www.last.fm/ja/music/YOASOBI/_/%E3%82%A2%E3%82%A4%E3%83%89%E3%83%AB"
        assertTrue(UrlUtils.isLastFmUrl(localizedTrackUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "YOASOBI", title = "アイドル", isAlbum = false),
            UrlUtils.parseLastFmUrl(localizedTrackUrl)
        )

        val albumScopedTrackUrl = "https://www.last.fm/de/music/Die+Toten+Hosen/Tage+Wie+Diese/Tage+wie+diese"
        assertFalse(UrlUtils.isAlbumUrl(albumScopedTrackUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "Die Toten Hosen", title = "Tage wie diese", isAlbum = false),
            UrlUtils.parseLastFmUrl(albumScopedTrackUrl)
        )

        val albumScopedDifferentTrackUrl = "https://www.last.fm/music/Radiohead/In+Rainbows/Nude"
        assertFalse(UrlUtils.isAlbumUrl(albumScopedDifferentTrackUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "Radiohead", title = "Nude", isAlbum = false),
            UrlUtils.parseLastFmUrl(albumScopedDifferentTrackUrl)
        )

        val albumWithWikiUrl = "https://www.last.fm/music/Radiohead/In+Rainbows/+wiki"
        assertTrue(UrlUtils.isAlbumUrl(albumWithWikiUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "Radiohead", title = "In Rainbows", isAlbum = true),
            UrlUtils.parseLastFmUrl(albumWithWikiUrl)
        )

        val albumUrl = "https://www.last.fm/music/Radiohead/In+Rainbows"
        assertTrue(UrlUtils.isAlbumUrl(albumUrl))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "Radiohead", title = "In Rainbows", isAlbum = true),
            UrlUtils.parseLastFmUrl(albumUrl)
        )

        assertNull(UrlUtils.parseLastFmUrl("https://www.last.fm/music/Radiohead/+tracks"))
        assertEquals(
            UrlUtils.LastFmMetadata(artist = "MINAKO YOSHIDA", title = "YUME DE AETARA", isAlbum = false),
            UrlUtils.parseLastFmUrl("https://www.last.fm/music/+noredirect/MINAKO+YOSHIDA/_/YUME+DE+AETARA")
        )
        assertFalse(UrlUtils.isLastFmUrl("https://evil-last.fm/music/Daft+Punk/_/Around+the+World"))
    }

    @Test
    fun testUnwrapSocialRedirectUrls() {
        val wrapped = "https://www.youtube.com/redirect?event=comments&q=https%3A%2F%2Fmusic.apple.com%2Fgb%2Fplaylist%2Fgolden-brown%2Fpl.u-kv9lq75uJMpWYX3"
        assertEquals(
            "https://music.apple.com/gb/playlist/golden-brown/pl.u-kv9lq75uJMpWYX3",
            UrlUtils.normalizeUrl(wrapped)
        )
        assertTrue(UrlUtils.isPlaylistUrl(wrapped))
    }

    @Test
    fun testShazamSongUrlNormalizationAndTelemetrySource() {
        assertEquals(
            "https://www.shazam.com/song/1836226731/loser",
            UrlUtils.normalizeUrl("https://www.shazam.com/de-de/song/1836226731/loser?referrer=shazam")
        )
        assertEquals(
            "https://www.shazam.com/song/6768755477",
            UrlUtils.normalizeUrl("https://www.shazam.com/song/6768755477?u=1")
        )
        assertEquals(
            "https://www.shazam.com/track/5970570",
            UrlUtils.normalizeUrl("https://www.shazam.com/de/track/5970570?referrer=shazam")
        )
        assertEquals("shazam", UrlUtils.detectTelemetrySourceKey("https://www.shazam.com/song/1836226731/loser"))
    }

    @Test
    fun testQobuzInterpreterArtistNormalizationAndEntityType() {
        val url = "https://www.qobuz.com/us-en/interpreter/massive-attack-1/53293?ref=share"
        assertEquals("https://open.qobuz.com/artist/53293", UrlUtils.normalizeUrl(url))
        assertEquals(MusicEntityType.ARTIST, UrlUtils.detectEntityType(url))
        assertEquals(MusicEntityType.ARTIST, UrlUtils.detectEntityType("https://open.qobuz.com/artist/53293"))
    }

    @Test
    fun testQobuzPlayWebPlayerRoutingAndTrackQueryCanonicalization() {
        val albumWithTrack = "https://play.qobuz.com/album/aidvdgb4vd4u9?track=463624949"
        assertEquals("https://open.qobuz.com/track/463624949", UrlUtils.normalizeUrl(albumWithTrack))
        assertEquals("https://open.qobuz.com/album/aidvdgb4vd4u9", UrlUtils.normalizeUrl("https://play.qobuz.com/album/aidvdgb4vd4u9"))
        assertFalse(UrlUtils.isAlbumUrl(albumWithTrack))
        assertEquals(MusicEntityType.TRACK, UrlUtils.detectEntityType(albumWithTrack))
        assertTrue(UrlUtils.isPlaylistUrl("https://play.qobuz.com/playlist/12345"))
        assertTrue(UrlUtils.isPlaylistUrl("https://open.qobuz.com/playlist/12345"))
        assertEquals("qobuzapp://track/463624949", UrlUtils.toNativeQobuzUri(albumWithTrack))
        assertEquals("https://play.qobuz.com/track/463624949", UrlUtils.toWebFallbackUrl("https://open.qobuz.com/track/463624949", "qobuz"))
        assertEquals("https://play.qobuz.com/album/aidvdgb4vd4u9", UrlUtils.toWebFallbackUrl("https://open.qobuz.com/album/aidvdgb4vd4u9", "qobuz"))
        assertEquals("https://play.qobuz.com/track/463624949", UrlUtils.toWebFallbackUrl("qobuzapp://track/463624949", "qobuz"))
        assertEquals("https://play.qobuz.com/track/463624949", UrlUtils.toWebFallbackUrl(albumWithTrack, "qobuz"))
    }

    @Test
    fun testShortLinkDomainIncludesDzrPageLink() {
        assertTrue(UrlUtils.isShortLinkDomain("https://dzr.page.link/abc123"))
        assertTrue(UrlUtils.isShortLinkDomain("https://link.deezer.com/s/31xyz987"))
    }

    @Test
    fun buildPlaylistWebShareUrl_matchesBackendLowercase16CharHashAndStripsTrackingParams() {
        val spotifyBap = "https://open.spotify.com/playlist/0ZadDIUj0EIEnuHeo35Rz9"
        val appleShare = UrlUtils.buildPlaylistWebShareUrl(spotifyBap, "appleMusic")
        assertEquals("https://songflip.link/p/81cc6d51c646a20e", appleShare)
        assertFalse(appleShare.contains("799ecc9e91"))

        val withTracking = "$spotifyBap?si=abc123&utm_source=copy&fbclid=xyz"
        assertEquals(
            "https://songflip.link/p/81cc6d51c646a20e",
            UrlUtils.buildPlaylistWebShareUrl(withTracking, "appleMusic_playlist")
        )

        assertEquals(
            "https://songflip.link/p/52d0ebc5bd3b3905",
            UrlUtils.buildPlaylistWebShareUrl(spotifyBap, "youtubeMusic")
        )

        val ytClean = UrlUtils.stripPlaylistTrackingParams(
            "https://www.youtube.com/playlist?list=PLxyz&si=123&feature=shared"
        )
        assertEquals("https://www.youtube.com/playlist?list=PLxyz", ytClean)

        assertEquals(
            "https://songflip.link/p/0a198a58e3542061",
            UrlUtils.buildPlaylistWebShareUrl("https://songflip.link/file-import/0a198a58e3542061", "spotify")
        )
        assertEquals(
            "https://songflip.link/p/0a198a58e3542061",
            UrlUtils.buildPlaylistWebShareUrl("https://songflip.link/p/0a198a58e3542061", "spotify")
        )
    }

    @Test
    fun isSafeOAuthAuthorizeUrl_allowsOnlyHttpsAuthEndpointsAndKeepsSongFlipOutOfMusicDetector() {
        assertTrue(
            UrlUtils.isSafeOAuthAuthorizeUrl(
                "https://cache.songflip.link/auth/apple-music.html?lang=de#dev_token=abc&state=xyz"
            )
        )
        assertTrue(UrlUtils.isSafeOAuthAuthorizeUrl("https://login.tidal.com/authorize?client_id=123"))
        assertTrue(UrlUtils.isSafeOAuthAuthorizeUrl("https://auth.tidal.com/v1/oauth2/token"))
        assertFalse(UrlUtils.isSafeOAuthAuthorizeUrl("http://cache.songflip.link/auth/apple-music.html"))
        assertFalse(UrlUtils.isSafeOAuthAuthorizeUrl("https://cache.songflip.link/resolve"))
        assertFalse(UrlUtils.isSafeOAuthAuthorizeUrl("https://evil.example/auth/apple-music.html"))
        assertFalse(UrlUtils.isSupportedMusicOrAggregatorUrl("https://songflip.link/p/81cc6d51c646a20e"))
    }

    @Test
    fun toWebFallbackUrl_convertsAppleMusicCustomSchemesToHttps() {
        val converted = UrlUtils.toWebFallbackUrl("music://music.apple.com/library/playlist/p.123", "appleMusic")
        assertEquals("https://music.apple.com/library/playlist/p.123", converted)
        assertTrue(UrlUtils.isSafeTargetUrl(converted))

        val convertedPlural = UrlUtils.toWebFallbackUrl("musics://music.apple.com/de/album/test/123", "appleMusic")
        assertEquals("https://music.apple.com/de/album/test/123", convertedPlural)
        assertTrue(UrlUtils.isSafeTargetUrl(convertedPlural))
    }

    @Test
    fun branchSpotifyAppLinkUnwrappingAndNonEntityNavigationGuards() {
        assertEquals(
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            UrlUtils.unwrapSocialRedirectUrl(
                "https://spotify.app.link/?product=open&%24full_url=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F4PTG3Z6ehGkBFwjybzWkR8"
            )
        )
        assertEquals(
            "https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3",
            UrlUtils.unwrapSocialRedirectUrl(
                "https://spotify-alternate.app.link/?__branch_flow_type=viewapp&%24canonical_url=https%3A%2F%2Fopen.spotify.com%2Falbum%2F1DFixLWuPkv3KT3TnV35m3"
            )
        )
        assertEquals(
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            UrlUtils.unwrapSocialRedirectUrl(
                "https://spotify.app.link/?%24deeplink_path=track%2F4PTG3Z6ehGkBFwjybzWkR8"
            )
        )
        assertEquals(
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            UrlUtils.unwrapSocialRedirectUrl(
                "https://spotify.link/?%24deeplink_path=spotify%3Atrack%3A4PTG3Z6ehGkBFwjybzWkR8"
            )
        )
        // Store links must never be unwrapped as target music URLs
        val storeFallback = "https://spotify.app.link/?%24fallback_url=https%3A%2F%2Fplay.google.com%2Fstore%2Fapps%2Fdetails%3Fid%3Dcom.spotify.music"
        assertEquals(storeFallback, UrlUtils.unwrapSocialRedirectUrl(storeFallback))

        assertTrue(UrlUtils.isShortLinkDomain("https://spotify-alternate.app.link/abc"))
        assertEquals(
            de.goork.songflip.core.model.MusicPlatform.SPOTIFY,
            UrlUtils.detectPlatform("https://spotify-alternate.app.link/abc")
        )

        // Bare /search without query must return null
        assertEquals(null, UrlUtils.extractSearchQuery("https://open.spotify.com/search"))
        assertEquals(null, UrlUtils.extractSearchQuery("https://open.spotify.com/search/"))
        assertEquals(null, UrlUtils.extractSearchQuery("https://music.apple.com/de/search"))
        assertEquals(null, UrlUtils.extractSearchQuery("https://www.deezer.com/search"))
        assertEquals(null, UrlUtils.extractSearchQuery("https://tidal.com/search"))
        assertEquals("Nirvana", UrlUtils.extractSearchQuery("https://open.spotify.com/search/Nirvana"))
        assertEquals("Nirvana", UrlUtils.extractSearchQuery("https://open.spotify.com/search?q=Nirvana"))

        // Non-entity Spotify navigation URLs
        val nonEntityUrls = listOf(
            "https://open.spotify.com",
            "https://open.spotify.com/",
            "https://open.spotify.com/intl-de",
            "https://open.spotify.com/intl-de/",
            "https://open.spotify.com/wrapped",
            "https://open.spotify.com/wrapped/2026",
            "https://open.spotify.com/home",
            "https://open.spotify.com/download",
            "https://open.spotify.com/concert/12345",
            "https://open.spotify.com/concerts",
            "https://open.spotify.com/genre/0JQ5DAqbMKFHOzuVTgTizF",
            "https://open.spotify.com/section/0JQ5DAob0JCuWaGLU6ntFY",
            "https://open.spotify.com/account",
            "https://open.spotify.com/preferences",
            "https://open.spotify.com/settings",
            "https://open.spotify.com/notifications",
            "https://open.spotify.com/content-feed",
            "https://open.spotify.com/search"
        )
        for (url in nonEntityUrls) {
            assertTrue(UrlUtils.isNonConvertiblePlatformNavigationUrl(url), "Expected true for $url")
        }

        val validSpotifyUrls = listOf(
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            "https://open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3",
            "https://open.spotify.com/artist/6olE6TJLqED3rqDCT0FyPh",
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
            "https://open.spotify.com/show/4XPl3uEEL9hvqMkoZrzbx5",
            "https://open.spotify.com/episode/12345",
            "https://open.spotify.com/prerelease/12345",
            "https://open.spotify.com/search/Nirvana",
            "https://open.spotify.com/search?q=Nirvana"
        )
        for (url in validSpotifyUrls) {
            assertFalse(UrlUtils.isNonConvertiblePlatformNavigationUrl(url), "Expected false for $url")
        }
    }

    @Test
    fun testSmartLinkAggregatorsAndOdesliDirectUnwrap() {
        val hubUrls = listOf(
            "https://lnk.to/abc",
            "https://umg.lnk.to/new-single",
            "https://ffm.to/track",
            "https://orcd.co/release",
            "https://bfan.link/song",
            "https://hyperfollow.com/artist",
            "https://distrokid.com/hyperfollow/artist/track",
            "https://odesli.co/s/123",
            "https://song.link/s/4PTG3Z6ehGkBFwjybzWkR8"
        )
        for (url in hubUrls) {
            assertTrue(UrlUtils.isSmartLinkAggregatorUrl(url), "Expected isSmartLinkAggregatorUrl=true for $url")
            assertTrue(UrlUtils.isShortLinkDomain(url), "Expected isShortLinkDomain=true for $url")
            assertTrue(UrlUtils.isSupportedMusicOrAggregatorUrl(url), "Expected isSupportedMusicOrAggregatorUrl=true for $url")
        }

        assertFalse(UrlUtils.isSmartLinkAggregatorUrl("https://distrokid.com/pricing"))
        assertFalse(UrlUtils.isSmartLinkAggregatorUrl("https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8"))

        assertEquals(
            "https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8",
            UrlUtils.unwrapAggregatorDirectUrl("https://song.link/s/4PTG3Z6ehGkBFwjybzWkR8")
        )
        assertEquals(
            "https://music.apple.com/song/1440857781",
            UrlUtils.unwrapAggregatorDirectUrl("https://song.link/i/1440857781")
        )
        assertEquals(
            "https://www.deezer.com/album/302127",
            UrlUtils.unwrapAggregatorDirectUrl("https://album.link/d/302127")
        )
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            UrlUtils.unwrapAggregatorDirectUrl("https://song.link/y/dQw4w9WgXcQ")
        )
    }
}


