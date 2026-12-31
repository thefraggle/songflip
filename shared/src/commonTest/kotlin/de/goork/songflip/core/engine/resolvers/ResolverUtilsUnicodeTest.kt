package de.goork.songflip.core.engine.resolvers

import de.goork.songflip.core.engine.CatalogSearchEngine
import de.goork.songflip.core.model.PlaylistConversionResult
import de.goork.songflip.core.model.PlaylistTrackItem
import de.goork.songflip.core.model.deduplicated
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResolverUtilsUnicodeTest {

    @Test
    fun keepUnicodeAlphanumericPreservesLettersDigitsAndStripsPunctuation() {
        assertEquals("宇多田ヒカル24k", ResolverUtils.keepUnicodeAlphanumeric("宇多田ヒカル - 24k!"))
        assertEquals("aepfel99", ResolverUtils.keepUnicodeAlphanumeric("aepfel-99 []()"))
        assertEquals("кириллицаالعربية", ResolverUtils.keepUnicodeAlphanumeric("кириллица & العربية"))
    }

    @Test
    fun replaceNonAlphanumericKeepSpacesPreservesUnicodeAndSpaces() {
        assertEquals(
            "宇多田ヒカル   24k  99 ",
            ResolverUtils.replaceNonAlphanumericKeepSpaces("宇多田ヒカル - 24k (99)")
        )
        assertEquals(
            "äöüß   кириллица   العربية ",
            ResolverUtils.replaceNonAlphanumericKeepSpaces("äöüß!@#кириллица$%^العربية&")
        )
    }

    @Test
    fun normalizeTokensHandlesInternationalTitlesAndNumerals() {
        val tokens = ResolverUtils.normalizeTokens("Die Ärzte - 24k (宇多田ヒカル Remix!)")
        assertTrue(tokens.contains("die"))
        assertTrue(tokens.contains("aerzte"))
        assertTrue(tokens.contains("24k"))
        assertTrue(tokens.contains("宇多田ヒカル"))
        assertTrue(tokens.contains("remix"))
    }

    @Test
    fun isArtistNameMatchHandlesUnicodeUmlautsAndCollaborations() {
        assertTrue(ResolverUtils.isArtistNameMatch("Die Ärzte", "Die Aerzte"))
        assertTrue(ResolverUtils.isArtistNameMatch("宇多田ヒカル", "宇多田ヒカル"))
        assertTrue(ResolverUtils.isArtistNameMatch("Gang Starr", "Gang Starr, Big Shug"))
        assertFalse(ResolverUtils.isArtistNameMatch("AZALI", "Daft Punk"))
    }

    @Test
    fun playlistDeduplicatedUsesUnicodeAlphanumericNormalization() {
        val result = PlaylistConversionResult(
            tracks = listOf(
                PlaylistTrackItem(title = "24k Magic!", artist = "Bruno Mars", matched = true),
                PlaylistTrackItem(title = "24k Magic", artist = "Bruno-Mars", matched = false),
                PlaylistTrackItem(title = "宇多田ヒカル 99", artist = "BÖ", matched = true)
            ),
            totalTracks = 3,
            convertedTracks = 3,
            matchedCount = 2
        ).deduplicated()

        assertEquals(2, result.tracks.size)
        assertEquals(1, result.duplicateTracksRemoved)
    }

    @Test
    fun catalogSearchNormalizeDedupKeyPreservesUnicodeAndDigits() {
        assertEquals(
            "宇多田ヒカル|firstlove99",
            CatalogSearchEngine.normalizeDedupKey("宇多田ヒカル", "First Love (99)!")
        )
    }

    @Test
    fun isTransliterationTokenMatchHandlesCommonRomanizationVariantsOnly() {
        // Positive phonetic romanization variants
        assertTrue(ResolverUtils.isTransliterationTokenMatch("gabhru", "gabru"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("bhangra", "bangra"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("kesariya", "kesaria"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("duniya", "dunia"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("qawwali", "qawali"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("muhammad", "muhamad"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("mehbooba", "mahbooba"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("sohneya", "sohniya"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("kudiye", "kudiya"))
        assertTrue(ResolverUtils.isTransliterationTokenMatch("sergey", "sergei"))

        // Exact matches & short/numeric/roman/different-word guards must return false
        assertFalse(ResolverUtils.isTransliterationTokenMatch("gabhru", "gabhru"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("love", "live"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("night", "light"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("black", "blank"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("heart", "heard"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("woman", "women"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("breath", "breathe"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("dreams", "dream"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("track1", "track2"))
        assertFalse(ResolverUtils.isTransliterationTokenMatch("remaster2011", "remaster2021"))
    }

    @Test
    fun isMatchSupportsTransliterationWithArtistAndNumberGuards() {
        assertTrue(ResolverUtils.isMatch("Karan Aujla Gabhru", "Karan Aujla", "Gabru"))
        assertTrue(ResolverUtils.isMatch("Arijit Singh Kesariya", "Arijit Singh", "Kesaria"))
        assertTrue(ResolverUtils.isMatch("Mehbooba", "KGF", "Mahbooba"))

        // Cross-artist guard when query specifies artist + transliterated title
        assertFalse(ResolverUtils.isMatch("Karan Aujla Gabhru", "Totally Different Artist", "Gabru"))

        // Numbered tracks, years, Roman numerals, and distinct English words must never cross-match
        assertFalse(ResolverUtils.isMatch("Symphony No 1", "Mahler", "Symphony No 2"))
        assertFalse(ResolverUtils.isMatch("Track 01", "Artist", "Track 02"))
        assertFalse(ResolverUtils.isMatch("Remaster 2011", "Artist", "Remaster 2021"))
        assertFalse(ResolverUtils.isMatch("Part VII", "Artist", "Part VIII"))
        assertFalse(ResolverUtils.isMatch("Night", "Artist", "Light"))
        assertFalse(ResolverUtils.isMatch("Breath", "Breaking Benjamin", "Breathe"))
    }

    @Test
    fun findBestCandidatePrefersExactOverTransliterationAndProtectsAgainstRemix() {
        data class Cand(val artist: String, val title: String)

        val candidatesWithExact = listOf(
            Cand("Karan Aujla", "Gabru"),
            Cand("Karan Aujla", "Gabhru")
        )
        val bestExact = ResolverUtils.findBestCandidate(
            candidates = candidatesWithExact,
            query = "Karan Aujla Gabhru",
            getArtist = { it.artist },
            getTitle = { it.title }
        )
        assertEquals("Gabhru", bestExact?.title)

        val candidatesTranslitAndRemix = listOf(
            Cand("Karan Aujla", "Gabru (DJ Remix)"),
            Cand("Karan Aujla", "Gabru")
        )
        val bestStudio = ResolverUtils.findBestCandidate(
            candidates = candidatesTranslitAndRemix,
            query = "Karan Aujla Gabhru",
            getArtist = { it.artist },
            getTitle = { it.title }
        )
        assertEquals("Gabru", bestStudio?.title)
    }
}
