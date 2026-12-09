package net.meekorah.hestia.util

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

private val formattedNumberCache = android.util.LruCache<String, String>(500)

fun clearFormattedNumberCache() {
    formattedNumberCache.evictAll()
}

fun formatPhoneNumber(number: String, context: Context? = null, showCountryCode: Boolean = true): String {
    if (number.isBlank()) return number
    val trimmed = number.trim()

    if (trimmed.contains('*') || trimmed.contains('#')) {
        return trimmed
    }

    val cacheKey = "${showCountryCode}_$trimmed"
    return formattedNumberCache.get(cacheKey) ?: run {
        val defaultCountry = if (context != null) {
            runCatching {
                val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                telephonyManager?.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase()
                    ?: telephonyManager?.networkCountryIso?.takeIf { it.isNotBlank() }?.uppercase()
            }.getOrNull() ?: Locale.getDefault().country.ifEmpty { "US" }
        } else {
            Locale.getDefault().country.ifEmpty { "US" }
        }

        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return@run trimmed

        val canonical = if (trimmed.startsWith("+")) {
            "+$digitsOnly"
        } else if (trimmed.startsWith("00")) {
            "+${digitsOnly.removePrefix("00")}"
        } else {
            digitsOnly
        }

        val formattedResult = if (showCountryCode) {
            val e164 = if (!canonical.startsWith("+") && digitsOnly.length in 7..15) {
                PhoneNumberUtils.formatNumberToE164(canonical, defaultCountry)
            } else {
                null
            }
            val target = e164 ?: canonical
            val standard = PhoneNumberUtils.formatNumber(target, defaultCountry)
            standard ?: target
        } else {
            val withoutPrefix = if (canonical.startsWith("+")) {
                val e164Formatted = PhoneNumberUtils.formatNumber(canonical, defaultCountry)
                if (e164Formatted != null && e164Formatted.startsWith("+")) {
                    var stripped = e164Formatted.replace(Regex("^\\+\\d{1,4}[\\s\\-]"), "")
                    if (stripped.startsWith("+")) {
                        stripped = stripped.replace(Regex("^\\+\\d{1,4}"), "")
                    }
                    stripped.trim()
                } else {
                    canonical.removePrefix("+")
                }
            } else {
                canonical
            }
            val national = PhoneNumberUtils.formatNumber(withoutPrefix, defaultCountry)
            if (national != null && !national.startsWith("+")) national else withoutPrefix
        }

        val finalResult = if (formattedResult.none { it == ' ' || it == '-' || it == '(' || it == ')' } && digitsOnly.length >= 7) {
            when (digitsOnly.length) {
                7 -> "${digitsOnly.substring(0, 3)}-${digitsOnly.substring(3)}"
                10 -> "(${digitsOnly.substring(0, 3)}) ${digitsOnly.substring(3, 6)}-${digitsOnly.substring(6)}"
                11 -> if (digitsOnly.startsWith("1")) {
                    if (showCountryCode) "+1 (${digitsOnly.substring(1, 4)}) ${digitsOnly.substring(4, 7)}-${digitsOnly.substring(7)}"
                    else "(${digitsOnly.substring(1, 4)}) ${digitsOnly.substring(4, 7)}-${digitsOnly.substring(7)}"
                } else if (digitsOnly.startsWith("0")) {
                    "${digitsOnly.substring(0, 5)} ${digitsOnly.substring(5)}"
                } else {
                    "${digitsOnly.substring(0, 3)} ${digitsOnly.substring(3, 7)} ${digitsOnly.substring(7)}"
                }
                else -> formattedResult
            }
        } else {
            formattedResult
        }

        formattedNumberCache.put(cacheKey, finalResult)
        finalResult
    }
}

fun normalizePhoneNumber(number: String): String {
    return PhoneNumberUtils.normalizeNumber(number)
}

fun areNumbersEqual(num1: String?, num2: String?): Boolean {
    if (num1.isNullOrBlank() || num2.isNullOrBlank()) return false
    val trim1 = num1.trim()
    val trim2 = num2.trim()
    if (trim1.equals(trim2, ignoreCase = true)) return true

    if (trim1.contains('*') || trim1.contains('#') || trim2.contains('*') || trim2.contains('#')) {
        val dial1 = trim1.filter { it.isDigit() || it == '*' || it == '#' || it == '+' }
        val dial2 = trim2.filter { it.isDigit() || it == '*' || it == '#' || it == '+' }
        return dial1.isNotEmpty() && dial1 == dial2
    }

    val digits1 = trim1.filter { it.isDigit() }
    val digits2 = trim2.filter { it.isDigit() }
    if (digits1.isEmpty() || digits2.isEmpty()) return false
    if (digits1 == digits2) return true
    if (digits1.length < 3 || digits2.length < 3) return false

    val compared = try {
        PhoneNumberUtils.compare(trim1, trim2)
    } catch (_: Exception) {
        false
    }
    if (compared) return true

    val noZero1 = digits1.trimStart('0')
    val noZero2 = digits2.trimStart('0')
    if (noZero1.isNotEmpty() && noZero1 == noZero2) return true

    val (longer, shorter) = if (digits1.length >= digits2.length) Pair(digits1, digits2) else Pair(digits2, digits1)
    val shorterNoZero = shorter.trimStart('0')
    if (shorterNoZero.length >= 6 && longer.endsWith(shorterNoZero)) {
        val prefix = longer.substring(0, longer.length - shorterNoZero.length).trimStart('0')
        if (prefix.length in 1..4) {
            return true
        }
    }

    return if (shorter.length in 7..8 && longer.length >= 9 && longer.endsWith(shorter)) {
        true
    } else false
}

fun deduplicateNumbers(numbers: List<String>): List<String> {
    val unique = mutableListOf<String>()
    numbers.forEach { number ->
        val existingIndex = unique.indexOfFirst { areNumbersEqual(it, number) }
        if (existingIndex == -1) {
            unique.add(number)
        } else {
            val existing = unique[existingIndex]
            if (number.contains("+") && !existing.contains("+")) {
                unique[existingIndex] = number
            } else if (number.length > existing.length && (number.contains("+") == existing.contains("+"))) {
                unique[existingIndex] = number
            }
        }
    }
    return unique
}
