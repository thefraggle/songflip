package de.goork.songflip.core.engine.oauth

/**
 * Cryptographically secure random byte generator backed by the host platform's CSPRNG
 * (`java.security.SecureRandom` on Android, `SecRandomCopyBytes` on iOS).
 */
internal expect fun secureRandomBytes(size: Int): ByteArray
