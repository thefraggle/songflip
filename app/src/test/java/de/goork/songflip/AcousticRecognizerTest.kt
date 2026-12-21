package de.goork.songflip

import de.goork.songflip.data.AcousticRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class AcousticRecognizerTest {

    @Test
    fun `parseShazamMatchResponse extracts Herbert Groenemeyer Mensch metadata and Apple Music link`() {
        val sampleResponse = """
        {
          "data": [
            {
              "id": "5970570",
              "type": "shazam-songs",
              "attributes": {
                "matchOffset": 170.517,
                "frequencySkew": 0.0
              }
            }
          ],
          "resources": {
            "shazam-songs": {
              "5970570": {
                "id": "5970570",
                "type": "shazam-songs",
                "attributes": {
                  "type": "MUSIC",
                  "title": "Mensch",
                  "artist": "Herbert Grönemeyer",
                  "primaryArtist": "Herbert Grönemeyer",
                  "label": "Grönland",
                  "explicit": false,
                  "isrc": "DEA620200301",
                  "webUrl": "https://www.shazam.com/track/5970570/mensch",
                  "artwork": {
                    "width": 1000,
                    "height": 1000,
                    "url": "https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/de/f8/e1/def8e106-d714-3165-1695-1fb90e1c9d5c/cover.jpg/{w}x{h}bb.jpg"
                  }
                },
                "relationships": {
                  "songs": {
                    "data": [
                      {
                        "id": "1736884600",
                        "type": "songs"
                      }
                    ]
                  }
                }
              }
            },
            "songs": {
              "1736884600": {
                "id": "1736884600",
                "type": "songs",
                "attributes": {
                  "name": "Mensch",
                  "artistName": "Herbert Grönemeyer",
                  "albumName": "Mensch",
                  "url": "https://music.apple.com/de/album/mensch/1736884592?i=1736884600",
                  "isrc": "DEA620200301"
                }
              }
            }
          }
        }
        """.trimIndent()

        val match = AcousticRecognizer.parseShazamMatchResponse(sampleResponse)
        assertNotNull(match)
        assertEquals("Mensch", match!!.title)
        assertEquals("Herbert Grönemeyer", match.artist)
        assertEquals("1736884600", match.appleMusicId)
        assertEquals("https://music.apple.com/de/album/mensch/1736884592?i=1736884600", match.appleMusicUrl)
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music221/v4/de/f8/e1/def8e106-d714-3165-1695-1fb90e1c9d5c/cover.jpg/800x800bb.jpg",
            match.artworkUrl
        )
        assertEquals("https://www.shazam.com/track/5970570/mensch", match.webUrl)
    }

    @Test
    fun `parseShazamMatchResponse returns null on empty match response`() {
        val emptyResponse = """{"data":[],"resources":{}}"""
        assertNull(AcousticRecognizer.parseShazamMatchResponse(emptyResponse))
    }

    @Test
    fun `applySoftwareAgcAndRms amplifies quiet speaker PCM into Shazam peak range without clipping`() {
        val sampleCount = 1600
        val pcmBytes = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val s = (sin(i * 0.15) * 450.0).toInt()
            pcmBytes[i * 2] = (s and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }

        // Run a few frames so smooth AGC converges to target gain
        var gain = 1.0f
        var uiAmp = 0f
        for (frame in 0 until 6) {
            for (i in 0 until sampleCount) {
                val s = (sin(i * 0.15) * 450.0).toInt()
                pcmBytes[i * 2] = (s and 0xFF).toByte()
                pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
            }
            val res = AcousticRecognizer.applySoftwareAgcAndRms(pcmBytes, pcmBytes.size, gain)
            uiAmp = res.first
            gain = res.second
        }

        var maxOut = 0
        for (i in 0 until sampleCount) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val sample = (hi shl 8) or lo
            val a = abs(sample)
            if (a > maxOut) maxOut = a
        }

        assertTrue("Expected boosted peak >= 10000 for libsigx spectral peak detection, got $maxOut", maxOut >= 10000)
        assertTrue("Expected no hard clipping at 32767, got $maxOut", maxOut <= 32767)
        assertTrue("Expected responsive UI amplitude > 0.30f, got $uiAmp", uiAmp > 0.30f)
    }

    @Test
    fun `applySoftwareAgcAndRms does not amplify faint background noise below gate`() {
        val sampleCount = 800
        val pcmBytes = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val s = (sin(i * 0.2) * 30.0).toInt()
            pcmBytes[i * 2] = (s and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }

        val (_, nextGain, rawPeak) = AcousticRecognizer.applySoftwareAgcAndRms(pcmBytes, pcmBytes.size, 1.0f)
        assertTrue("Expected raw peak below 45 noise gate, got $rawPeak", rawPeak < 45)
        assertEquals(1.0f, nextGain, 0.001f)
    }

    @Test
    fun `evaluateSignalQuality correctly detects too quiet, optimal, and too loud states`() {
        // Too loud / clipping
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_LOUD,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 32500, uiAmplitude = 0.98f, elapsedSeconds = 1)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_LOUD,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 20000, uiAmplitude = 0.96f, elapsedSeconds = 2)
        )

        // Too quiet after 3 seconds
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 300, uiAmplitude = 0.10f, elapsedSeconds = 4)
        )

        // Optimal signal
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 8000, uiAmplitude = 0.45f, elapsedSeconds = 4)
        )

        // Initial grace period (< 3s) does not prematurely flag too quiet
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 300, uiAmplitude = 0.10f, elapsedSeconds = 1)
        )
    }

    @Test
    fun transientErrorIsSeparatedFromNoMatchInLiveScan() {
        assertEquals(
            true,
            de.goork.songflip.data.shouldReportTransientError(
                de.goork.songflip.data.OfflineMatchOutcome.TransientError("timeout")
            )
        )
        assertEquals(
            false,
            de.goork.songflip.data.shouldReportTransientError(
                de.goork.songflip.data.OfflineMatchOutcome.NoMatch
            )
        )
    }

    @Test
    fun `evaluateSignalQuality keeps normal VOICE_RECOGNITION room speaker levels OPTIMAL`() {
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 450, uiAmplitude = 0.35f, elapsedSeconds = 5)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 240, uiAmplitude = 0.24f, elapsedSeconds = 6)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET,
            AcousticRecognizer.evaluateSignalQuality(rawPeak = 90, uiAmplitude = 0.08f, elapsedSeconds = 4)
        )
    }

    @Test
    fun `SignalQualityStabilizer suppresses brief quiet dips and clears promptly when music resumes`() {
        val stabilizer = AcousticRecognizer.SignalQualityStabilizer()

        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET, nowMs = 4_000L, rawPeak = 100)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET, nowMs = 5_200L, rawPeak = 100)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET, nowMs = 5_900L, rawPeak = 100)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_QUIET,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.OPTIMAL, nowMs = 6_000L, rawPeak = 600)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.OPTIMAL,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.OPTIMAL, nowMs = 6_300L, rawPeak = 600)
        )
        assertEquals(
            de.goork.songflip.data.AcousticSignalQuality.TOO_LOUD,
            stabilizer.update(de.goork.songflip.data.AcousticSignalQuality.TOO_LOUD, nowMs = 7_000L, rawPeak = 32_000)
        )
    }

    @Test
    fun `prepareFingerprintPcm gently boosts quiet room music without mutating raw buffer or boosting silence`() {
        fun buildSinePcm(peak: Int, samples: Int = 800): ByteArray {
            val bytes = ByteArray(samples * 2)
            for (i in 0 until samples) {
                val s = (sin(2.0 * Math.PI * 440.0 * i / 44100.0) * peak).toInt().toShort().toInt()
                bytes[i * 2] = (s and 0xFF).toByte()
                bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
            }
            return bytes
        }

        fun maxPcmPeak(buf: ByteArray): Int {
            var peak = 0
            var i = 0
            while (i + 1 < buf.size) {
                val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toInt()
                val a = abs(sample)
                if (a > peak) peak = a
                i += 2
            }
            return peak
        }

        // 1. Quiet room speaker (peak 350) -> gentle boost, raw buffer untouched
        val quietRaw = buildSinePcm(350)
        val quietSnapshot = quietRaw.copyOf()
        val (boosted, nextGain) = AcousticRecognizer.prepareFingerprintPcm(quietRaw, quietRaw.size, 1.0f)
        assertTrue("Raw PCM buffer must not be mutated in place", quietRaw.contentEquals(quietSnapshot))
        assertTrue("Expected moderate gain in (1.5, 6.0], got $nextGain", nextGain > 1.5f && nextGain <= 6.0f)
        val boostedPeak = maxPcmPeak(boosted)
        assertTrue("Expected boosted peak in (700, 30000], got $boostedPeak", boostedPeak > 700 && boostedPeak <= 30000)

        // 2. Ambient silence (peak 25) -> no gain boost
        val silentBuf = buildSinePcm(25)
        val (silentOut, silentGain) = AcousticRecognizer.prepareFingerprintPcm(silentBuf, silentBuf.size, 1.0f)
        assertEquals(1.0f, silentGain, 0.001f)
        assertTrue("Expected silent peak <= 30, got ${maxPcmPeak(silentOut)}", maxPcmPeak(silentOut) <= 30)

        // 3. Loud clean audio (peak 6000) -> unity gain
        val loudBuf = buildSinePcm(6000)
        val (loudOut, loudGain) = AcousticRecognizer.prepareFingerprintPcm(loudBuf, loudBuf.size, 1.0f)
        assertEquals(1.0f, loudGain, 0.001f)
        assertTrue("Expected loud PCM to pass through unchanged", loudOut.contentEquals(loudBuf))
    }

    @Test
    fun `classifyNoMatchReason separates silence and short recordings from real shazam misses`() {
        assertEquals(
            "silence_or_low_signal",
            de.goork.songflip.data.classifyNoMatchReason(maxRawPeak = 45, recordedDurationMs = 12_000L)
        )
        assertEquals(
            "short_recording",
            de.goork.songflip.data.classifyNoMatchReason(maxRawPeak = 400, recordedDurationMs = 2_400L)
        )
        assertEquals(
            "shazam_no_match",
            de.goork.songflip.data.classifyNoMatchReason(maxRawPeak = 400, recordedDurationMs = 12_000L)
        )
        val lowSignalState = de.goork.songflip.data.AcousticRecognitionState.NoMatch(isLowSignal = true)
        assertTrue(lowSignalState.isLowSignal)
    }
}
