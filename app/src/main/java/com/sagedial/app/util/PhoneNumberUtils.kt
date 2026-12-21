package com.sagedial.app.util

import com.sagedial.app.data.CountryCode
import com.sagedial.app.data.CountryCodes

object PhoneNumberUtils {

    private val PHONE_CANDIDATE_REGEX = Regex("""\+?\d[\d\s\-().]{5,}\d""")

    /**
     * Keeps only digits and an optional leading '+'.
     */
    fun sanitizeInput(raw: String): String {
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        return if (hasPlus) "+$digits" else digits
    }

    /**
     * Attempts to extract a phone number from arbitrary text (e.g. clipboard or share sheet).
     */
    fun extractPhoneNumber(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = PHONE_CANDIDATE_REGEX.find(text) ?: return null
        val cleaned = sanitizeInput(match.value)
        val digitCount = cleaned.count { it.isDigit() }
        return if (digitCount in 7..15) cleaned else null
    }

    /**
     * Normalizes a number into digits-only E.164 format (without '+') suitable for https://wa.me/<number>.
     */
    fun toWhatsAppNumber(rawInput: String, defaultCountry: CountryCode): String? {
        val cleaned = sanitizeInput(rawInput)
        if (cleaned.isBlank()) return null

        val normalized = when {
            cleaned.startsWith("+") -> cleaned.drop(1)
            cleaned.startsWith("00") -> cleaned.drop(2)
            cleaned.startsWith("0") -> defaultCountry.dialCode + cleaned.trimStart('0')
            cleaned.length == 10 && defaultCountry.dialCode in listOf("91", "1") -> {
                defaultCountry.dialCode + cleaned
            }
            CountryCodes.findByDialPrefix(cleaned) != null && cleaned.length >= 11 -> {
                cleaned
            }
            else -> defaultCountry.dialCode + cleaned
        }

        return if (normalized.length in 8..15) normalized else null
    }

    /**
     * Builds a dialable URI string (preserves '+' if present).
     */
    fun toDialableNumber(rawInput: String, defaultCountry: CountryCode): String {
        val cleaned = sanitizeInput(rawInput)
        if (cleaned.isBlank()) return ""
        return when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("00") -> "+${cleaned.drop(2)}"
            else -> cleaned
        }
    }

    /**
     * Light visual grouping for better readability in the keypad display.
     */
    fun formatForDisplay(rawInput: String): String {
        val cleaned = sanitizeInput(rawInput)
        if (cleaned.isEmpty()) return ""
        val prefix = if (cleaned.startsWith("+")) "+" else ""
        val digits = cleaned.removePrefix("+")
        val grouped = when {
            digits.length <= 5 -> digits
            digits.length <= 10 -> "${digits.substring(0, 5)} ${digits.substring(5)}"
            else -> {
                val chunks = mutableListOf<String>()
                var i = 0
                if (digits.length > 10) {
                    val ccLen = (digits.length - 10).coerceIn(1, 3)
                    chunks.add(digits.substring(0, ccLen))
                    i = ccLen
                }
                while (i < digits.length) {
                    val end = (i + 5).coerceAtMost(digits.length)
                    chunks.add(digits.substring(i, end))
                    i = end
                }
                chunks.joinToString(" ")
            }
        }
        return "$prefix$grouped"
    }

    fun isLikelyValidNumber(rawInput: String): Boolean {
        val digits = rawInput.count { it.isDigit() }
        return digits in 7..15
    }
}
