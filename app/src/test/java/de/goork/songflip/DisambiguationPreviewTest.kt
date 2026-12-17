package de.goork.songflip

import de.goork.songflip.ui.components.formatCandidateMeta
import de.goork.songflip.ui.components.formatTrackDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisambiguationPreviewTest {

    @Test
    fun `formatTrackDuration formats valid milliseconds as m_ss and rejects non-positive`() {
        assertNull(formatTrackDuration(null))
        assertNull(formatTrackDuration(0L))
        assertNull(formatTrackDuration(-500L))
        assertEquals("0:59", formatTrackDuration(59_000L))
        assertEquals("1:05", formatTrackDuration(65_000L))
        assertEquals("3:35", formatTrackDuration(215_400L))
        assertEquals("61:01", formatTrackDuration(3_661_000L))
    }

    @Test
    fun `formatCandidateMeta combines album and duration cleanly`() {
        assertNull(formatCandidateMeta(null, null))
        assertNull(formatCandidateMeta("  ", 0L))
        assertEquals("Nevermind", formatCandidateMeta("Nevermind", null))
        assertEquals("3:35", formatCandidateMeta(null, 215_000L))
        assertEquals("Nevermind · 3:35", formatCandidateMeta("Nevermind", 215_000L))
    }
}
