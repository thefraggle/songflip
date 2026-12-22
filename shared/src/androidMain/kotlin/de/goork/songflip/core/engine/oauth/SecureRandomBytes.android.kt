package de.goork.songflip.core.engine.oauth

import java.security.SecureRandom

private val platformSecureRandom = SecureRandom()

internal actual fun secureRandomBytes(size: Int): ByteArray {
    require(size >= 0) { "CSPRNG byte count must be non-negative: $size" }
    if (size == 0) return ByteArray(0)
    return ByteArray(size).also { platformSecureRandom.nextBytes(it) }
}
