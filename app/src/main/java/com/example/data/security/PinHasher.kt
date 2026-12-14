package com.example.data.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Cryptographic utility for generating per-PIN random salts and computing
 * salted SHA-256 digests with constant-time equality verification.
 */
object PinHasher {

    private const val SALT_BYTE_LENGTH = 16
    private val secureRandom = SecureRandom()

    data class SaltedPinDigest(
        val saltBase64: String,
        val hashBase64: String
    )

    fun generateSaltAndHash(pin: String): SaltedPinDigest {
        val salt = ByteArray(SALT_BYTE_LENGTH)
        secureRandom.nextBytes(salt)
        val hash = computeHash(pin, salt)
        return SaltedPinDigest(
            saltBase64 = salt.toHexString(),
            hashBase64 = hash.toHexString()
        )
    }

    fun verifyPin(candidatePin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (candidatePin.isEmpty() || saltHex.isEmpty() || expectedHashHex.isEmpty()) {
            return false
        }
        return try {
            val salt = saltHex.hexToByteArray()
            val expectedHash = expectedHashHex.hexToByteArray()
            val candidateHash = computeHash(candidatePin, salt)
            MessageDigest.isEqual(candidateHash, expectedHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun computeHash(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(StandardCharsets.UTF_8))
        return digest.digest()
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }

    private fun String.hexToByteArray(): ByteArray {
        require(length % 2 == 0) { "Invalid hex length" }
        return ByteArray(length / 2) { index ->
            val hi = Character.digit(this[index * 2], 16)
            val lo = Character.digit(this[index * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character" }
            ((hi shl 4) or lo).toByte()
        }
    }
}
