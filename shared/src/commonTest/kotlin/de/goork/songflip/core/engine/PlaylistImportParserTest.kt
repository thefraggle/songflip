package de.goork.songflip.core.engine

import de.goork.songflip.core.util.SongFlipLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaylistImportParserTest {

    @Test
    fun testParseM3u8() {
        val m3uContent = """
            #EXTM3U
            #EXTENC:UTF-8
            #PLAYLIST:My Roadtrip

            #EXTINF:248,Daft Punk - Get Lucky
            https://open.spotify.com/track/69kOkLUCkxIZYexIgSG8rq

            #EXTINF:215,The Weeknd - Blinding Lights
            https://music.apple.com/album/blinding-lights/1499378108?i=1499378607

            #EXTINF:190,Queen - Bohemian Rhapsody
            music/queen_bohemian.mp3
        """.trimIndent()

        val tracks = PlaylistImportParser.parse(m3uContent, fileNameHint = "roadtrip.m3u8")
        assertEquals(3, tracks.size)

        assertEquals("Get Lucky", tracks[0].title)
        assertEquals("Daft Punk", tracks[0].artist)
        assertEquals("https://open.spotify.com/track/69kOkLUCkxIZYexIgSG8rq", tracks[0].originalUrl)

        assertEquals("Blinding Lights", tracks[1].title)
        assertEquals("The Weeknd", tracks[1].artist)

        assertEquals("Bohemian Rhapsody", tracks[2].title)
        assertEquals("Queen", tracks[2].artist)
    }

    @Test
    fun testParseCsvStandard() {
        val csvContent = """
            "Index","Title","Artist","Matched","TargetUrl","SourceUrl"
            "1","Get Lucky","Daft Punk","true","https://music.youtube.com/watch?v=5NV6Rdv1a3I","https://open.spotify.com/track/69kOkLUCkxIZYexIgSG8rq"
            "2","Starboy","The Weeknd","true","https://music.youtube.com/watch?v=dqt8Z1k0oWQ",""
        """.trimIndent()

        val tracks = PlaylistImportParser.parse(csvContent, fileNameHint = "export.csv")
        assertEquals(2, tracks.size)

        assertEquals("Get Lucky", tracks[0].title)
        assertEquals("Daft Punk", tracks[0].artist)
        assertEquals("https://music.youtube.com/watch?v=5NV6Rdv1a3I", tracks[0].originalUrl)

        assertEquals("Starboy", tracks[1].title)
        assertEquals("The Weeknd", tracks[1].artist)
    }

    @Test
    fun testParseCsvAlternativeHeaders() {
        val csvContent = """
            Track Name,Artist Name(s),Album,ISRC
            "Midnight City","M83","Hurry Up, We're Dreaming","FR9W11100096"
            "One More Time","Daft Punk","Discovery","FRZ030000001"
        """.trimIndent()

        val tracks = PlaylistImportParser.parse(csvContent)
        assertEquals(2, tracks.size)

        assertEquals("Midnight City", tracks[0].title)
        assertEquals("M83", tracks[0].artist)
        assertEquals("Hurry Up, We're Dreaming", tracks[0].album)
        assertEquals("FR9W11100096", tracks[0].isrc)

        assertEquals("One More Time", tracks[1].title)
        assertEquals("Daft Punk", tracks[1].artist)
    }

    @Test
    fun testParsePlainTextTracklist() {
        val text = """
            1. Daft Punk - Around The World
            2. Justice - D.A.N.C.E.
            [3] Kavinsky - Nightcall
            4) Phoenix - 1901
        """.trimIndent()

        val tracks = PlaylistImportParser.parse(text)
        assertEquals(4, tracks.size)

        assertEquals("Around The World", tracks[0].title)
        assertEquals("Daft Punk", tracks[0].artist)

        assertEquals("D.A.N.C.E.", tracks[1].title)
        assertEquals("Justice", tracks[1].artist)

        assertEquals("Nightcall", tracks[2].title)
        assertEquals("Kavinsky", tracks[2].artist)

        assertEquals("1901", tracks[3].title)
        assertEquals("Phoenix", tracks[3].artist)
    }

    @Test
    fun testBomStrippedM3uAndStandByMeNotSplit() {
        val m3u = "\uFEFF#EXTM3U\n#EXTINF:180,Stand by Me\nhttps://open.spotify.com/track/123"
        val tracks = PlaylistImportParser.parse(m3u)
        assertEquals(1, tracks.size)
        assertEquals("Stand by Me", tracks[0].title)
        assertEquals("", tracks[0].artist)
    }

    @Test
    fun testParseItunesXmlWithPlaylistOrderAndEntities() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple Computer//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>Tracks</key>
                <dict>
                    <key>101</key>
                    <dict>
                        <key>Track ID</key><integer>101</integer>
                        <key>Name</key><string>Zugv&#246;gel &amp; Mehr</string>
                        <key>Artist</key><string>Massendefekt</string>
                        <key>Album</key><string>Lass die Hunde warten</string>
                    </dict>
                    <key>102</key>
                    <dict>
                        <key>Track ID</key><integer>102</integer>
                        <key>Name</key><string>Podcast Episode 1</string>
                        <key>Artist</key><string>Host</string>
                        <key>Podcast</key><true/>
                    </dict>
                    <key>103</key>
                    <dict>
                        <key>Track ID</key><integer>103</integer>
                        <key>Name</key><string>Get Lucky</string>
                        <key>Artist</key><string>Daft Punk</string>
                        <key>Album</key><string>Random Access Memories</string>
                    </dict>
                </dict>
                <key>Playlists</key>
                <array>
                    <dict>
                        <key>Name</key><string>Roadtrip</string>
                        <key>Playlist Items</key>
                        <array>
                            <dict><key>Track ID</key><integer>103</integer></dict>
                            <dict><key>Track ID</key><integer>101</integer></dict>
                        </array>
                    </dict>
                </array>
            </dict>
            </plist>
        """.trimIndent()

        val tracks = PlaylistImportParser.parse(xml, fileNameHint = "Library.xml")
        assertEquals(2, tracks.size)
        assertEquals("Get Lucky", tracks[0].title)
        assertEquals("Daft Punk", tracks[0].artist)
        assertEquals("Random Access Memories", tracks[0].album)
        assertEquals("Zugvögel & Mehr", tracks[1].title)
        assertEquals("Massendefekt", tracks[1].artist)
    }

    @Test
    fun testParseSpotifyGdprPlaylist1JsonAndYourLibraryJson() {
        val playlist1Json = """
            {
              "playlists": [
                {
                  "name": "Favorites",
                  "items": [
                    {
                      "track": {
                        "trackName": "Nicht OK",
                        "artistName": "Massendefekt",
                        "albumName": "Lass die Hunde warten",
                        "trackUri": "spotify:track:4cOdK2wGLETKBW3PvgPWqT"
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val p1Tracks = PlaylistImportParser.parse(playlist1Json, fileNameHint = "Playlist1.json")
        assertEquals(1, p1Tracks.size)
        assertEquals("Nicht OK", p1Tracks[0].title)
        assertEquals("Massendefekt", p1Tracks[0].artist)
        assertEquals("Lass die Hunde warten", p1Tracks[0].album)
        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", p1Tracks[0].originalUrl)

        val yourLibJson = """
            {
              "tracks": [
                {
                  "artist": "The Weeknd",
                  "album": "After Hours",
                  "track": "Blinding Lights",
                  "uri": "spotify:track:0VjIjW4GlUZAMYd2vXMi3b"
                }
              ]
            }
        """.trimIndent()

        val libTracks = PlaylistImportParser.parse(yourLibJson, fileNameHint = "YourLibrary.json")
        assertEquals(1, libTracks.size)
        assertEquals("Blinding Lights", libTracks[0].title)
        assertEquals("The Weeknd", libTracks[0].artist)
        assertEquals("https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b", libTracks[0].originalUrl)
    }

    @Test
    fun testParseSpotifyWebApiJsonWithArtistsArrayAlbumObjectAndExternalIds() {
        val spotifyWebApiJson = """
            {
              "tracks": {
                "items": [
                  {
                    "track": {
                      "name": "Get Lucky",
                      "artists": [
                        {"name": "Daft Punk"},
                        {"name": "Pharrell Williams"}
                      ],
                      "album": {
                        "name": "Random Access Memories"
                      },
                      "external_ids": {
                        "isrc": "USQX91300108"
                      },
                      "external_urls": {
                        "spotify": "https://open.spotify.com/track/69kOkLUCkxIZYexIgSG8rq"
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val webApiTracks = PlaylistImportParser.parse(spotifyWebApiJson, fileNameHint = "spotify_export.json")
        assertEquals(1, webApiTracks.size)
        assertEquals("Get Lucky", webApiTracks[0].title)
        assertEquals("Daft Punk, Pharrell Williams", webApiTracks[0].artist)
        assertEquals("Random Access Memories", webApiTracks[0].album)
        assertEquals("USQX91300108", webApiTracks[0].isrc)
        assertEquals("https://open.spotify.com/track/69kOkLUCkxIZYexIgSG8rq", webApiTracks[0].originalUrl)

        val stringArrayArtistsJson = """
            [
              {
                "title": "We Are Your Friends",
                "artists": ["Justice", "Simian"],
                "album": {"name": "Cross"}
              }
            ]
        """.trimIndent()
        val arrayTracks = PlaylistImportParser.parse(stringArrayArtistsJson, fileNameHint = "export.json")
        assertEquals(1, arrayTracks.size)
        assertEquals("We Are Your Friends", arrayTracks[0].title)
        assertEquals("Justice, Simian", arrayTracks[0].artist)
        assertEquals("Cross", arrayTracks[0].album)
    }

    @Test
    fun testJsonImportDoesNotFallbackToPlainTextAndLogsParseFailures() {
        val emptyValidJson = """{"playlists": [{"name": "Empty", "items": []}]}"""
        assertTrue(PlaylistImportParser.parse(emptyValidJson, fileNameHint = "empty.json").isEmpty())

        val originalHandler = SongFlipLogger.handler
        val warnings = mutableListOf<String>()
        SongFlipLogger.handler = { level, tag, message, _ ->
            if (level == SongFlipLogger.Level.WARN) {
                warnings.add("$tag:$message")
            }
        }
        try {
            val malformedJson = """{"playlists": [broken"""
            val parsed = PlaylistImportParser.parse(malformedJson, fileNameHint = "Playlist1.json")
            assertTrue(parsed.isEmpty(), "Malformed JSON must not fall back to parsePlainText")
            assertTrue(warnings.isNotEmpty(), "Malformed JSON must log a warning")
        } finally {
            SongFlipLogger.handler = originalHandler
        }

        // Plain-text tracklists starting with [1] must still parse via parsePlainText (not JSON)
        val bracketNumberedPlainText = "[1] Kavinsky - Nightcall\n[2] Phoenix - 1901"
        val plainTracks = PlaylistImportParser.parse(bracketNumberedPlainText)
        assertEquals(2, plainTracks.size)
        assertEquals("Nightcall", plainTracks[0].title)
        assertEquals("Kavinsky", plainTracks[0].artist)
    }

    private fun buildStoredZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = mutableListOf<Byte>()
        fun writeU16(v: Int) {
            out.add((v and 0xFF).toByte())
            out.add(((v ushr 8) and 0xFF).toByte())
        }
        fun writeU32(v: Int) {
            out.add((v and 0xFF).toByte())
            out.add(((v ushr 8) and 0xFF).toByte())
            out.add(((v ushr 16) and 0xFF).toByte())
            out.add(((v ushr 24) and 0xFF).toByte())
        }

        val centralHeaders = mutableListOf<Byte>()
        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val localOffset = out.size
            // Local file header
            writeU32(0x04034B50)
            writeU16(20) // version
            writeU16(0)  // flags
            writeU16(0)  // method STORED
            writeU16(0)  // mod time
            writeU16(0)  // mod date
            writeU32(0)  // crc32 (not enforced by reader)
            writeU32(data.size)
            writeU32(data.size)
            writeU16(nameBytes.size)
            writeU16(0)  // extra len
            out.addAll(nameBytes.toList())
            out.addAll(data.toList())

            fun addCentralU16(v: Int) {
                centralHeaders.add((v and 0xFF).toByte())
                centralHeaders.add(((v ushr 8) and 0xFF).toByte())
            }
            fun addCentralU32(v: Int) {
                centralHeaders.add((v and 0xFF).toByte())
                centralHeaders.add(((v ushr 8) and 0xFF).toByte())
                centralHeaders.add(((v ushr 16) and 0xFF).toByte())
                centralHeaders.add(((v ushr 24) and 0xFF).toByte())
            }
            addCentralU32(0x02014B50)
            addCentralU16(20)
            addCentralU16(20)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU32(0)
            addCentralU32(data.size)
            addCentralU32(data.size)
            addCentralU16(nameBytes.size)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU16(0)
            addCentralU32(0)
            addCentralU32(localOffset)
            centralHeaders.addAll(nameBytes.toList())
        }

        val centralOffset = out.size
        out.addAll(centralHeaders)
        // End of Central Directory
        writeU32(0x06054B50)
        writeU16(0)
        writeU16(0)
        writeU16(entries.size)
        writeU16(entries.size)
        writeU32(centralHeaders.size)
        writeU32(centralOffset)
        writeU16(0)
        return out.toByteArray()
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    @Test
    fun testZipImportExtractsSpotifyDataExportAndEnforcesSecurityGuards() {
        val playlist1Json = """
            {"playlists":[{"name":"Roadtrip","items":[{"track":{"trackName":"Midnight City","artistName":"M83"}}]}]}
        """.trimIndent().encodeToByteArray()
        val yourLibJson = """
            {"tracks":[{"artist":"Daft Punk","track":"Instant Crush"},{"artist":"M83","track":"Midnight City"}]}
        """.trimIndent().encodeToByteArray()
        val userdataJson = """{"username":"ignored","email":"a@b.de"}""".encodeToByteArray()
        val macOsJunk = """{"playlists":[{"name":"Junk","items":[{"track":{"trackName":"Junk","artistName":"Junk"}}]}]}""".encodeToByteArray()
        val slipJson = """{"tracks":[{"artist":"Evil","track":"Slip"}]}""".encodeToByteArray()

        val zipBytes = buildStoredZip(
            listOf(
                "Spotify Account Data/Playlist1.json" to playlist1Json,
                "Spotify Account Data/YourLibrary.json" to yourLibJson,
                "Spotify Account Data/Userdata.json" to userdataJson,
                "__MACOSX/._Playlist1.json" to macOsJunk,
                "../Playlist1.json" to slipJson
            )
        )

        assertTrue(PlaylistImportParser.isZipMagic(zipBytes))
        val tracks = PlaylistImportParser.parseZipBytes(zipBytes)
        assertEquals(2, tracks.size)
        assertEquals("Midnight City", tracks[0].title)
        assertEquals("Instant Crush", tracks[1].title)

        val base64 = kotlin.io.encoding.Base64.encode(zipBytes)
        assertEquals(tracks, PlaylistImportParser.parseZipBase64(base64))

        // Corrupt bytes return emptyList safely
        assertTrue(PlaylistImportParser.parseZipBytes(byteArrayOf(1, 2, 3, 4)).isEmpty())
    }
}
