package de.goork.songflip.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistGhostTrackFilterTest {

    @Test
    fun testGhostAndAiTrackDetection() {
        val aiTrack1 = PlaylistTrackItem(title = "Neon Dreams [Suno AI]", artist = "CyberMusician", matched = true)
        val aiTrack2 = PlaylistTrackItem(title = "Cybernetic Pulse", artist = "Udio Generative", matched = true)
        val aiTrack3 = PlaylistTrackItem(title = "Sunset Vibes (AI Generated)", artist = "SynthBot", matched = true)
        val realTrack1 = PlaylistTrackItem(title = "Bohemian Rhapsody", artist = "Queen", matched = true)
        val realTrack2 = PlaylistTrackItem(title = "Tamally Maak", artist = "Amr Diab", matched = true)
        val realStudioTrack = PlaylistTrackItem(title = "Live at Abbey Road Studios", artist = "Studio Killers", matched = true)
        val realAudioTrack = PlaylistTrackItem(title = "Show Me How to Live (Audio)", artist = "Audioslave", matched = true)
        val realClaudioTrack = PlaylistTrackItem(title = "Preludio", artist = "Claudio Abbado", matched = true)
        val spamGhostTrack = PlaylistTrackItem(title = "White Noise For Deep Sleep #482", artist = "Binaural Sleep Lab", matched = true)

        assertTrue(aiTrack1.isSuspectedAiOrGhostTrack())
        assertTrue(aiTrack2.isSuspectedAiOrGhostTrack())
        assertTrue(aiTrack3.isSuspectedAiOrGhostTrack())
        assertTrue(spamGhostTrack.isSuspectedAiOrGhostTrack())

        assertFalse(realTrack1.isSuspectedAiOrGhostTrack())
        assertFalse(realTrack2.isSuspectedAiOrGhostTrack())
        assertFalse(realStudioTrack.isSuspectedAiOrGhostTrack())
        assertFalse(realAudioTrack.isSuspectedAiOrGhostTrack())
        assertFalse(realClaudioTrack.isSuspectedAiOrGhostTrack())
    }

    @Test
    fun testFilterGhostAndAiTracksFromResult() {
        val tracks = listOf(
            PlaylistTrackItem(title = "Track 1", artist = "Real Artist", matched = true),
            PlaylistTrackItem(title = "AI Track [Suno]", artist = "Fake Bot", matched = true),
            PlaylistTrackItem(title = "Track 2", artist = "Real Band", matched = true),
            PlaylistTrackItem(title = "Sleep Sounds Part 12", artist = "White Noise 10 Hours", matched = true),
            PlaylistTrackItem(title = "Track 3", artist = "Another Artist", matched = true)
        )

        val initialResult = PlaylistConversionResult(
            tracks = tracks,
            totalTracks = 5,
            convertedTracks = 5,
            matchedCount = 5
        )

        val cleaned = initialResult.cleanGhostAndAiTracks()
        assertEquals(3, cleaned.tracks.size)
        assertEquals(2, cleaned.ghostTracksFiltered)
        assertEquals(3, cleaned.convertedTracks)
        assertEquals(3, cleaned.matchedCount)
        assertEquals("Track 1", cleaned.tracks[0].title)
        assertEquals("Track 2", cleaned.tracks[1].title)
        assertEquals("Track 3", cleaned.tracks[2].title)
    }

    @Test
    fun testDeduplicatedPreservesNonLatinScripts() {
        val tracks = listOf(
            PlaylistTrackItem(title = "تملي معاك", artist = "عمرو دياب", matched = true),
            PlaylistTrackItem(title = "نور العين", artist = "عمرو دياب", matched = true),
            PlaylistTrackItem(title = "봄날", artist = "방탄소년단", matched = true),
            PlaylistTrackItem(title = "Dynamite", artist = "방탄소년단", matched = true),
            PlaylistTrackItem(title = "تملي معاك", artist = "عمرو دياب", matched = true) // echtes Duplikat
        )
        val initialResult = PlaylistConversionResult(
            tracks = tracks,
            totalTracks = 5,
            convertedTracks = 5,
            matchedCount = 5
        )
        val deduped = initialResult.deduplicated()
        assertEquals(4, deduped.tracks.size)
        assertEquals(1, deduped.duplicateTracksRemoved)
    }

    @Test
    fun testAmbientGhostTrackDetectionAndOptInApplyGhostFilter() {
        val ambientSpam = PlaylistTrackItem(title = "Ambient Drone For Deep Sleep #19", artist = "Sleep Lab", matched = true)
        val binauralWaves = PlaylistTrackItem(title = "Binaural Sleep Waves", artist = "Focus Audio", matched = true)
        val brianEno = PlaylistTrackItem(title = "Ambient 1: Music for Airports", artist = "Brian Eno", matched = true)

        assertTrue(ambientSpam.isSuspectedAiOrGhostTrack())
        assertTrue(binauralWaves.isSuspectedAiOrGhostTrack())
        assertFalse(brianEno.isSuspectedAiOrGhostTrack())

        val result = PlaylistConversionResult(
            title = "Mix",
            targetPlatform = "youtubeMusic",
            totalTracks = 3,
            convertedTracks = 3,
            matchedCount = 3,
            zeroOAuthUrl = "https://music.youtube.com/watch_videos?video_ids=vid11111111,vid22222222,vid33333333",
            tracks = listOf(
                PlaylistTrackItem(title = "Real Song", artist = "Artist", matched = true, targetId = "vid11111111", targetUrl = "https://music.youtube.com/watch?v=vid11111111"),
                ambientSpam.copy(targetId = "vid22222222", targetUrl = "https://music.youtube.com/watch?v=vid22222222"),
                brianEno.copy(targetId = "vid33333333", targetUrl = "https://music.youtube.com/watch?v=vid33333333")
            )
        )

        assertEquals(1, result.suspectedGhostTrackCount)
        val unfiltered = result.applyGhostFilter(hideGhostTracks = false)
        assertEquals(3, unfiltered.tracks.size)

        val filtered = result.applyGhostFilter(hideGhostTracks = true, targetPlatformOverride = "youtubeMusic")
        assertEquals(2, filtered.tracks.size)
        assertEquals(1, filtered.ghostTracksFiltered)
        assertEquals(2, filtered.matchedCount)
        assertEquals(
            "https://music.youtube.com/watch_videos?video_ids=vid11111111,vid33333333",
            filtered.zeroOAuthUrl
        )
    }

    @Test
    fun testResolvedMatchConfidenceAndReplaceTrackMatch() {
        assertEquals(
            TrackMatchConfidence.ISRC,
            PlaylistTrackItem(title = "A", artist = "B", matched = true, matchConfidence = "isrc").resolvedMatchConfidence()
        )
        assertEquals(
            TrackMatchConfidence.TITLE,
            PlaylistTrackItem(title = "A", artist = "B", matched = true, matchConfidence = "title").resolvedMatchConfidence()
        )
        assertEquals(
            TrackMatchConfidence.SEARCH_FALLBACK,
            PlaylistTrackItem(title = "A", artist = "B", matched = true, matchConfidence = "search_fallback").resolvedMatchConfidence()
        )
        assertEquals(
            TrackMatchConfidence.SEARCH_FALLBACK,
            PlaylistTrackItem(title = "A", artist = "B", matched = false, targetUrl = "https://open.spotify.com/search/test").resolvedMatchConfidence()
        )
        assertEquals(
            TrackMatchConfidence.NONE,
            PlaylistTrackItem(title = "A", artist = "B", matched = false).resolvedMatchConfidence()
        )

        val initial = PlaylistConversionResult(
            title = "My Playlist",
            targetPlatform = "youtubeMusic",
            totalTracks = 2,
            convertedTracks = 2,
            matchedCount = 1,
            zeroOAuthUrl = "https://music.youtube.com/watch_videos?video_ids=OLDVID12345",
            tracks = listOf(
                PlaylistTrackItem(title = "First", artist = "Artist 1", matched = true, targetId = "OLDVID12345", targetUrl = "https://music.youtube.com/watch?v=OLDVID12345", matchConfidence = "isrc"),
                PlaylistTrackItem(title = "Second", artist = "Artist 2", matched = false, targetUrl = null, matchConfidence = "search_fallback")
            )
        )

        val updated = initial.replaceTrackMatch(
            index = 1,
            newTargetUrl = "https://music.youtube.com/watch?v=NEWVID12345",
            newTitle = "Second (Album Version)",
            newArtist = "Artist 2",
            newThumbnailUrl = null,
            targetPlatformOverride = "youtubeMusic"
        )
        assertEquals(2, updated.matchedCount)
        assertEquals("NEWVID12345", updated.tracks[1].targetId)
        assertEquals("title", updated.tracks[1].matchConfidence)
        assertEquals(
            "https://music.youtube.com/watch_videos?video_ids=OLDVID12345,NEWVID12345",
            updated.zeroOAuthUrl
        )
    }
}
