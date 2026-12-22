package de.goork.songflip.core.engine.oauth

import io.ktor.http.encodeURLParameter

/**
 * RFC 7636 PKCE helper (CSPRNG + SHA-256 + Base64Url) and OAuth2 authorize URL builder.
 * Uses platform CSPRNG (`java.security.SecureRandom` on Android, `SecRandomCopyBytes` on iOS)
 * with unbiased rejection sampling for PKCE `code_verifier` (RFC 7636 §4.1) and OAuth `state` (RFC 6749 §10.12).
 */
object OAuthPkceHelper {
    private const val UNRESERVED_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
    private const val STATE_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private const val BASE64URL_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun generateCodeVerifier(length: Int = 64): String {
        val safeLen = length.coerceIn(43, 128)
        return generateSecureRandomString(safeLen, UNRESERVED_CHARS)
    }

    fun generateStateNonce(length: Int = 24): String {
        val safeLen = length.coerceIn(16, 64)
        return generateSecureRandomString(safeLen, STATE_ALPHABET)
    }

    internal fun generateSecureRandomString(
        length: Int,
        alphabet: String,
        byteSource: (Int) -> ByteArray = ::secureRandomBytes
    ): String {
        require(length >= 0) { "Length must be non-negative: $length" }
        require(alphabet.isNotEmpty() && alphabet.length <= 256) {
            "Alphabet size must be in 1..256: ${alphabet.length}"
        }
        if (length == 0) return ""
        // Rejection limit eliminates modulo bias (256 % alphabet.length)
        val acceptLimit = 256 - (256 % alphabet.length)
        return buildString(length) {
            while (this.length < length) {
                val remaining = length - this.length
                val drawSize = (remaining * 2).coerceAtLeast(16)
                val randomBytes = byteSource(drawSize)
                for (b in randomBytes) {
                    val unsigned = b.toInt() and 0xFF
                    if (unsigned < acceptLimit) {
                        append(alphabet[unsigned % alphabet.length])
                        if (this.length == length) break
                    }
                }
            }
        }
    }

    fun computeS256CodeChallenge(codeVerifier: String): String {
        val hash = Sha256.digest(codeVerifier.encodeToByteArray())
        return base64UrlNoPad(hash)
    }

    /**
     * Computes a lowercase hex SHA-256 digest of [input] using pure-Kotlin FIPS 180-4 SHA-256.
     */
    fun sha256Hex(input: String): String {
        val hash = Sha256.digest(input.encodeToByteArray())
        val hexChars = "0123456789abcdef"
        return buildString(hash.size * 2) {
            for (b in hash) {
                val v = b.toInt() and 0xFF
                append(hexChars[v ushr 4])
                append(hexChars[v and 0x0F])
            }
        }
    }

    fun buildTidalAuthorizeUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String,
        scope: String = "playlists.read playlists.write"
    ): String {
        return "https://login.tidal.com/authorize" +
            "?response_type=code" +
            "&client_id=${clientId.encodeURLParameter()}" +
            "&redirect_uri=${redirectUri.encodeURLParameter()}" +
            "&scope=${scope.encodeURLParameter()}" +
            "&code_challenge=${codeChallenge.encodeURLParameter()}" +
            "&code_challenge_method=S256" +
            "&state=${state.encodeURLParameter()}"
    }

    // Swift-friendly overload without default parameter (#KotlinNativeInterop)
    fun buildTidalAuthorizeUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String
    ): String = buildTidalAuthorizeUrl(
        clientId = clientId,
        redirectUri = redirectUri,
        codeChallenge = codeChallenge,
        state = state,
        scope = "playlists.read playlists.write"
    )

    fun buildYouTubeAuthorizeUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String,
        scope: String = "https://www.googleapis.com/auth/youtube"
    ): String {
        return "https://accounts.google.com/o/oauth2/v2/auth" +
            "?response_type=code" +
            "&client_id=${clientId.encodeURLParameter()}" +
            "&redirect_uri=${redirectUri.encodeURLParameter()}" +
            "&scope=${scope.encodeURLParameter()}" +
            "&code_challenge=${codeChallenge.encodeURLParameter()}" +
            "&code_challenge_method=S256" +
            "&access_type=offline" +
            "&prompt=consent" +
            "&state=${state.encodeURLParameter()}"
    }

    fun buildSpotifyAuthorizeUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String,
        scope: String = "playlist-modify-private playlist-modify-public"
    ): String {
        return "https://accounts.spotify.com/authorize" +
            "?response_type=code" +
            "&client_id=${clientId.encodeURLParameter()}" +
            "&redirect_uri=${redirectUri.encodeURLParameter()}" +
            "&scope=${scope.encodeURLParameter()}" +
            "&code_challenge=${codeChallenge.encodeURLParameter()}" +
            "&code_challenge_method=S256" +
            "&state=${state.encodeURLParameter()}"
    }

    internal fun base64UrlNoPad(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            out.append(BASE64URL_CHARS[b0 ushr 2])
            out.append(BASE64URL_CHARS[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) {
                out.append(BASE64URL_CHARS[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            }
            if (hasB2) {
                out.append(BASE64URL_CHARS[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }
}

/**
 * Pure Kotlin FIPS 180-4 SHA-256 digest for PKCE S256 challenges.
 */
internal object Sha256 {
    private val K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
        0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
        0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
        0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
        0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
        0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
        0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
    )

    private val H0 = intArrayOf(
        0x6a09e667, 0xbb67ae85.toInt(), 0x3c6ef372, 0xa54ff53a.toInt(),
        0x510e527f, 0x9b05688c.toInt(), 0x1f83d9ab, 0x5be0cd19
    )

    fun digest(input: ByteArray): ByteArray {
        val bitLen = input.size.toLong() * 8L
        val paddedLen = ((input.size + 9 + 63) / 64) * 64
        val padded = ByteArray(paddedLen)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[paddedLen - 1 - i] = ((bitLen ushr (i * 8)) and 0xFFL).toByte()
        }

        val h = H0.copyOf()
        val w = IntArray(64)

        var offset = 0
        while (offset < paddedLen) {
            for (t in 0 until 16) {
                val base = offset + t * 4
                w[t] = ((padded[base].toInt() and 0xFF) shl 24) or
                    ((padded[base + 1].toInt() and 0xFF) shl 16) or
                    ((padded[base + 2].toInt() and 0xFF) shl 8) or
                    (padded[base + 3].toInt() and 0xFF)
            }
            for (t in 16 until 64) {
                val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
                val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
                w[t] = w[t - 16] + s0 + w[t - 7] + s1
            }

            var a = h[0]
            var b = h[1]
            var c = h[2]
            var d = h[3]
            var e = h[4]
            var f = h[5]
            var g = h[6]
            var hh = h[7]

            for (t in 0 until 64) {
                val S1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = hh + S1 + ch + K[t] + w[t]
                val S0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = S0 + maj

                hh = g
                g = f
                f = e
                e = d + temp1
                d = c
                c = b
                b = a
                a = temp1 + temp2
            }

            h[0] += a
            h[1] += b
            h[2] += c
            h[3] += d
            h[4] += e
            h[5] += f
            h[6] += g
            h[7] += hh
            offset += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            val v = h[i]
            out[i * 4] = ((v ushr 24) and 0xFF).toByte()
            out[i * 4 + 1] = ((v ushr 16) and 0xFF).toByte()
            out[i * 4 + 2] = ((v ushr 8) and 0xFF).toByte()
            out[i * 4 + 3] = (v and 0xFF).toByte()
        }
        return out
    }
}
