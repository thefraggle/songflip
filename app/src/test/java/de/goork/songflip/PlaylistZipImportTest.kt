package de.goork.songflip

import de.goork.songflip.core.engine.PlaylistImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PlaylistZipImportTest {

    private fun createDeflatedZip(entries: List<Pair<String, String>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun `parses deflated my_spotify_data zip with json m3u8 and csv while skipping userdata and zip-slip`() {
        val zipBytes = createDeflatedZip(
            listOf(
                "Spotify Account Data/Playlist1.json" to """{"playlists":[{"name":"Gym","items":[{"track":{"trackName":"One More Time","artistName":"Daft Punk"}}]}]}""",
                "Spotify Account Data/extra.m3u8" to "#EXTM3U\n#EXTINF:200,Kavinsky - Nightcall\nhttps://open.spotify.com/track/123\n",
                "Spotify Account Data/export.csv" to "Title,Artist\nStarlight,Muse\n",
                "Spotify Account Data/Userdata.json" to """{"username":"test_user"}""",
                "../evil.csv" to "Title,Artist\nHacker,Evil\n"
            )
        )

        val tracks = PlaylistImportParser.parseZipBytes(zipBytes)
        assertEquals(3, tracks.size)
        assertEquals("One More Time", tracks[0].title)
        assertEquals("Nightcall", tracks[1].title)
        assertEquals("Starlight", tracks[2].title)
    }

    @Test
    fun `enforces maxTotalBytes limit against oversized zip payloads`() {
        val bigCsv = buildString {
            append("Title,Artist\n")
            repeat(50_000) { idx ->
                append("Track $idx,Artist $idx\n")
            }
        }
        val zipBytes = createDeflatedZip(
            listOf(
                "big1.csv" to bigCsv,
                "big2.csv" to bigCsv,
                "big3.csv" to bigCsv
            )
        )
        // Must terminate cleanly without OOM even if entries exceed budget
        val tracks = PlaylistImportParser.parseZipBytes(zipBytes)
        assertTrue(tracks.size <= 50_000)
    }
}
