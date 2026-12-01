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
}
