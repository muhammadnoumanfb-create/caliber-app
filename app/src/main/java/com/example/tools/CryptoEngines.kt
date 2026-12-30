package com.example.tools

import android.util.Base64
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.log2
import kotlin.math.pow

object CryptoEngines {
    private val secureRandom = SecureRandom()

    fun generateToken(
        length: Int,
        includeUpper: Boolean,
        includeLower: Boolean,
        includeDigits: Boolean,
        includeSymbols: Boolean,
    ): Pair<String, Double> {
        val charset = buildString {
            if (includeUpper) append("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
            if (includeLower) append("abcdefghijklmnopqrstuvwxyz")
            if (includeDigits) append("0123456789")
            if (includeSymbols) append("!@#$%^&*()-_=+[]{}|;:,.<>?/~")
        }
        if (charset.isEmpty() || length <= 0) return "" to 0.0
        val token = buildString(length) {
            repeat(length) {
                append(charset[secureRandom.nextInt(charset.length)])
            }
        }
        val entropy = length * log2(charset.length.toDouble())
        return token to entropy
    }

    fun hashText(input: String, algorithm: String, encoding: String): String {
        val md = MessageDigest.getInstance(algorithm)
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return formatBytes(digest, encoding)
    }

    fun formatBytes(bytes: ByteArray, encoding: String): String = when (encoding) {
        "HEX_UPPER" -> bytes.joinToString("") { "%02X".format(it) }
        "BASE64" -> Base64.encodeToString(bytes, Base64.NO_WRAP)
        "BASE64_URL" -> Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
        "BINARY" -> bytes.joinToString(" ") { b ->
            Integer.toBinaryString(b.toInt() and 0xFF).padStart(8, '0')
        }
        else -> bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPasswordPbkdf2(password: String, iterations: Int = 100_000): String {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val derived = pbkdf2(password, salt, iterations)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "\$pbkdf2-sha256\$i=$iterations\$$saltB64\$$hashB64"
    }

    fun verifyPasswordPbkdf2(password: String, encoded: String): Result<Boolean> = runCatching {
        val parts = encoded.trim().split("$")
        require(parts.size == 5 && parts[1] == "pbkdf2-sha256") {
            "Expected format: \$pbkdf2-sha256\$i=N\$salt\$hash"
        }
        val iter = parts[2].removePrefix("i=").toInt()
        val salt = Base64.decode(parts[3], Base64.NO_WRAP)
        val expected = Base64.decode(parts[4], Base64.NO_WRAP)
        val actual = pbkdf2(password, salt, iter)
        MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations.coerceIn(1000, 600_000), 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    fun generateUuid(version: String): String = when (version) {
        "NIL" -> "00000000-0000-0000-0000-000000000000"
        "V7" -> {
            val bytes = ByteArray(16).also { secureRandom.nextBytes(it) }
            val ts = System.currentTimeMillis()
            bytes[0] = ((ts shr 40) and 0xFF).toByte()
            bytes[1] = ((ts shr 32) and 0xFF).toByte()
            bytes[2] = ((ts shr 24) and 0xFF).toByte()
            bytes[3] = ((ts shr 16) and 0xFF).toByte()
            bytes[4] = ((ts shr 8) and 0xFF).toByte()
            bytes[5] = (ts and 0xFF).toByte()
            bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()
            bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
            bytesToUuid(bytes)
        }
        "V1" -> {
            // Time-ordered UUIDv1-layout (offline pseudo-node)
            val gregorianOffset = 122192928000000000L
            val ts = System.currentTimeMillis() * 10000L + gregorianOffset + secureRandom.nextInt(9999)
            val timeLow = ts and 0xFFFFFFFFL
            val timeMid = (ts shr 32) and 0xFFFFL
            val timeHi = ((ts shr 48) and 0x0FFFL) or 0x1000L
            val clockSeq = (secureRandom.nextInt(0x3FFF) or 0x8000)
            val node = ByteArray(6).also { secureRandom.nextBytes(it); it[0] = (it[0].toInt() or 0x01).toByte() }
            val nodeHex = node.joinToString("") { "%02x".format(it) }
            "%08x-%04x-%04x-%04x-%s".format(timeLow, timeMid, timeHi, clockSeq, nodeHex)
        }
        else -> UUID.randomUUID().toString()
    }

    private fun bytesToUuid(b: ByteArray): String {
        val hex = b.joinToString("") { "%02x".format(it) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun generateUlid(timestampMs: Long = System.currentTimeMillis()): String {
        val timeChars = CharArray(10)
        var t = timestampMs
        for (i in 9 downTo 0) {
            timeChars[i] = CROCKFORD[(t and 31L).toInt()]
            t = t ushr 5
        }
        val randChars = CharArray(16) { CROCKFORD[secureRandom.nextInt(32)] }
        return String(timeChars) + String(randChars)
    }

    fun decodeUlidTimestamp(ulid: String): Long? {
        val clean = ulid.trim().uppercase()
        if (clean.length != 26) return null
        var time = 0L
        for (i in 0 until 10) {
            val idx = CROCKFORD.indexOf(clean[i])
            if (idx < 0) return null
            time = (time shl 5) or idx.toLong()
        }
        return time
    }

    fun hmac(message: String, secret: String, algorithm: String, encoding: String): String {
        val mac = Mac.getInstance(algorithm)
        val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), algorithm)
        mac.init(keySpec)
        val digest = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return formatBytes(digest, encoding)
    }

    fun encryptAesGcm(plaintext: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val keyBytes = pbkdf2(passphrase, salt, 65536)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = salt + iv + ct
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptAesGcm(encoded: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }
        val combined = Base64.decode(encoded.trim(), Base64.NO_WRAP)
        require(combined.size > 28) { "Ciphertext is too short or corrupted" }
        val salt = combined.copyOfRange(0, 16)
        val iv = combined.copyOfRange(16, 28)
        val ct = combined.copyOfRange(28, combined.size)
        val keyBytes = pbkdf2(passphrase, salt, 65536)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    fun generateRsaKeyPairPem(bits: Int): Pair<String, String> {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(bits, secureRandom)
        val pair = kpg.generateKeyPair()
        val pubB64 = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n")
        val privB64 = Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n")
        val pubPem = "-----BEGIN PUBLIC KEY-----\n$pubB64\n-----END PUBLIC KEY-----"
        val privPem = "-----BEGIN PRIVATE KEY-----\n$privB64\n-----END PRIVATE KEY-----"
        return pubPem to privPem
    }

    data class PasswordAnalysis(
        val length: Int,
        val charsetSize: Int,
        val entropyBits: Double,
        val score: Int, // 0..4
        val label: String,
        val crackTimeOffline: String,
        val crackTimeOnline: String,
        val hasLower: Boolean,
        val hasUpper: Boolean,
        val hasDigit: Boolean,
        val hasSymbol: Boolean,
        val warnings: List<String>,
    )

    fun analyzePassword(pw: String): PasswordAnalysis {
        val hasLower = pw.any { it.isLowerCase() }
        val hasUpper = pw.any { it.isUpperCase() }
        val hasDigit = pw.any { it.isDigit() }
        val hasSymbol = pw.any { !it.isLetterOrDigit() }
        var pool = 0
        if (hasLower) pool += 26
        if (hasUpper) pool += 26
        if (hasDigit) pool += 10
        if (hasSymbol) pool += 33
        val entropy = if (pw.isEmpty() || pool == 0) 0.0 else pw.length * log2(pool.toDouble())
        val warnings = mutableListOf<String>()
        if (pw.length in 1..7) warnings.add("Too short (< 8 characters)")
        if (Regex("(.)\\1{2,}").containsMatchIn(pw)) warnings.add("Contains repeated characters")
        val lowerPw = pw.lowercase()
        val common = listOf("password", "123456", "qwerty", "admin", "letmein", "welcome", "abc123")
        if (common.any { lowerPw.contains(it) }) warnings.add("Contains common dictionary sequence")
        if (pw.isNotEmpty() && !hasSymbol && !hasUpper) warnings.add("Add uppercase letters and symbols")
        val uniqueRatio = if (pw.isEmpty()) 1.0 else pw.toSet().size.toDouble() / pw.length
        val effectiveEntropy = if (uniqueRatio < 0.5) entropy * 0.65 else entropy
        val adjustedEntropy = (effectiveEntropy - warnings.size * 8.0).coerceAtLeast(0.0)
        val guesses = 2.0.pow(adjustedEntropy.coerceAtMost(128.0))
        val score = when {
            pw.isEmpty() -> 0
            adjustedEntropy < 28 -> 0
            adjustedEntropy < 42 -> 1
            adjustedEntropy < 60 -> 2
            adjustedEntropy < 80 -> 3
            else -> 4
        }
        val label = listOf("Very Weak", "Weak", "Fair", "Strong", "Fortress")[score]
        return PasswordAnalysis(
            length = pw.length,
            charsetSize = pool,
            entropyBits = entropy,
            score = score,
            label = label,
            crackTimeOffline = formatDurationSeconds(guesses / 1e10),
            crackTimeOnline = formatDurationSeconds(guesses / 100.0),
            hasLower = hasLower,
            hasUpper = hasUpper,
            hasDigit = hasDigit,
            hasSymbol = hasSymbol,
            warnings = warnings
        )
    }

    fun formatDurationSeconds(seconds: Double): String {
        if (seconds < 0.001) return "Instant"
        if (seconds < 60) return "%.1f sec".format(seconds)
        val mins = seconds / 60.0
        if (mins < 60) return "%.1f min".format(mins)
        val hrs = mins / 60.0
        if (hrs < 24) return "%.1f hr".format(hrs)
        val days = hrs / 24.0
        if (days < 365) return "%.0f days".format(days)
        val years = days / 365.25
        if (years < 1_000) return "%.1f years".format(years)
        if (years < 1_000_000) return "%.1fK years".format(years / 1_000)
        if (years < 1_000_000_000) return "%.1fM years".format(years / 1_000_000)
        if (years < 1e12) return "%.1fB years".format(years / 1e9)
        return "Centuries+"
    }
}
