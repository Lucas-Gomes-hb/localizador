package com.localizador.app

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.security.MessageDigest
import java.security.SecureRandom

object SmsCodec {
    private const val PREFIX = "Z:"
    private const val PREFIX_OLD = "LOC1:"
    private const val LEGACY_PREFIX = "LOCALIZADOR:"
    private const val GCM_TAG_BITS = 128
    private const val SALT = "localizador_v1_salt"
    private const val BUILTIN_KEY = "localizador_app_builtin_v1"

    data class Decoded(val lat: Double?, val lng: Double?, val message: String?)

    fun derivePhoneKey(myNumber: String, partnerNumber: String): String {
        val parts = listOf(myNumber, partnerNumber).sorted()
        val input = "LOCALIZADOR_KEY_v1:" + parts.joinToString(":")
        val digest = MessageDigest.getInstance("SHA-256")
        return Base64.encodeToString(digest.digest(input.toByteArray()), Base64.NO_WRAP)
    }

    fun resolvePassphrase(myNumber: String, partnerNumber: String): String {
        return if (myNumber.isNotBlank() && partnerNumber.isNotBlank())
            derivePhoneKey(myNumber, partnerNumber)
        else
            BUILTIN_KEY
    }

    fun isOurs(sms: String) = sms.startsWith(PREFIX) || sms.startsWith(PREFIX_OLD) || sms.startsWith(LEGACY_PREFIX)

    fun encode(lat: Double?, lng: Double?, message: String?, passphrase: String?): String {
        val content = buildString {
            if (lat != null && lng != null) append("$lat,$lng")
            if (!message.isNullOrBlank()) { if (isNotEmpty()) append(":"); append(message) }
        }
        if (content.isBlank()) return ""
        val pass = passphrase ?: BUILTIN_KEY
        return try {
            val compressed = Compress.compress(content)
            val payload = compressed.toByteArray(Charsets.ISO_8859_1)
            val key = deriveKey(pass)
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val combined = iv + cipher.doFinal(payload)
            PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) { "" }
    }

    fun decode(sms: String, passphrase: String?): Decoded? {
        return when {
            sms.startsWith(PREFIX_OLD) || sms.startsWith(PREFIX) -> {
                val raw = sms.removePrefix(PREFIX_OLD).removePrefix(PREFIX)
                val pass = passphrase ?: BUILTIN_KEY
                try {
                    val combined = Base64.decode(raw, Base64.NO_WRAP)
                    val iv = combined.sliceArray(0..11)
                    val ciphertext = combined.sliceArray(12 until combined.size)
                    val key = deriveKey(pass)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    val payload = cipher.doFinal(ciphertext)
                    val compressed = String(payload, Charsets.ISO_8859_1)
                    val content = Compress.decompress(compressed)
                    parsePayload(content)
                } catch (_: Exception) { null }
            }
            sms.startsWith(LEGACY_PREFIX) -> parsePayload(sms.removePrefix(LEGACY_PREFIX))
            else -> null
        }
    }

    private fun deriveKey(passphrase: String): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), SALT.toByteArray(), 10000, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun parsePayload(payload: String): Decoded {
        val colonIdx = payload.indexOf(':')
        return if (colonIdx > 0) {
            val coordStr = payload.substring(0, colonIdx)
            val msg = payload.substring(colonIdx + 1).trim()
            val coords = coordStr.split(",")
            if (coords.size == 2) {
                try { Decoded(coords[0].trim().toDouble(), coords[1].trim().toDouble(), msg.ifBlank { null }) }
                catch (_: NumberFormatException) { Decoded(null, null, payload) }
            } else Decoded(null, null, payload)
        } else {
            val coords = payload.split(",")
            if (coords.size == 2) {
                try { Decoded(coords[0].trim().toDouble(), coords[1].trim().toDouble(), null) }
                catch (_: NumberFormatException) { Decoded(null, null, payload) }
            } else Decoded(null, null, payload)
        }
    }

    private object Compress {
        // GSM 7-bit chars not used in Portuguese as single-byte ISO-8859-1
        private val wordMap = linkedMapOf(
            "que" to '\u00A7',  // §
            "com" to '\u00BF',  // ¿
            "por" to '\u00A1',  // ¡
            "para" to '\u00A3', // £
            "uma" to '\u00A5',  // ¥
            "mais" to '\u00A4', // ¤
            "como" to '\u00C6', // Æ
            "mas" to '\u00E6',  // æ
            "voce" to '\u00DF', // ß
            "isso" to '\u00D0', // Ð
            "aqui" to '\u00F0', // ð
            "esta" to '\u00DE', // Þ
            "bem" to '\u00FE',  // þ
            "muito" to '\u00D7',// ×
            "tudo" to '\u00F7', // ÷
        )

        private val reverseMap = wordMap.entries.associate { it.value to it.key }

        fun compress(text: String): String {
            val sb = StringBuilder(text.length)
            var i = 0
            val chars = text.toCharArray()
            while (i < chars.size) {
                var matched = false
                val remaining = text.length - i
                for (len in minOf(remaining, 6) downTo 1) {
                    val candidate = String(chars, i, len)
                    val replacement = wordMap[candidate]
                    if (replacement != null) {
                        val before = if (i == 0) ' ' else chars[i - 1]
                        val after = if (i + len >= chars.size) ' ' else chars[i + len]
                        if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) {
                            sb.append(replacement)
                            i += len
                            matched = true
                            break
                        }
                    }
                }
                if (!matched) {
                    sb.append(chars[i])
                    i++
                }
            }
            return if (sb.length < text.length) sb.toString() else text
        }

        fun decompress(text: String): String {
            val sb = StringBuilder(text.length * 2)
            for (c in text.toCharArray()) {
                sb.append(reverseMap[c] ?: c.toString())
            }
            return sb.toString()
        }
    }
}
