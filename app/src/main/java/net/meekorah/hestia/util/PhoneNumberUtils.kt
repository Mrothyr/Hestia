package net.meekorah.hestia.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

private val formattedNumberCache = android.util.LruCache<String, String>(500)

@Volatile
var phoneNormalizationEnabled: Boolean = false

fun clearFormattedNumberCache() {
    formattedNumberCache.evictAll()
}

fun formatPhoneNumber(
    number: String,
    context: Context? = null,
    showCountryCode: Boolean = true,
    normalize: Boolean = false,
    contactCountry: String? = null
): String {
    if (number.isBlank()) return number
    val trimmed = number.trim()

    if (trimmed.contains('*') || trimmed.contains('#')) {
        return trimmed
    }

    val shouldNormalize = normalize || phoneNormalizationEnabled
    val effective = if (shouldNormalize) normalizeToE164(trimmed, context, contactCountry) else trimmed
    val cacheKey = "${shouldNormalize}_${showCountryCode}_$effective"
    return formattedNumberCache.get(cacheKey) ?: run {
        val defaultCountry = contactCountry ?: detectCountryIso(context)

        val digitsOnly = effective.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return@run effective

        val canonical = if (effective.startsWith("+")) {
            "+$digitsOnly"
        } else if (effective.startsWith("00")) {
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

@Volatile
private var cachedProfileCountry: String? = null

fun invalidateCountryCache() {
    cachedProfileCountry = null
}

private val CALLING_CODE_TO_COUNTRY = mapOf(
    "1" to "US", "7" to "RU",
    "20" to "EG", "27" to "ZA", "30" to "GR", "31" to "NL", "32" to "BE",
    "33" to "FR", "34" to "ES", "36" to "HU", "39" to "IT",
    "40" to "RO", "41" to "CH", "43" to "AT", "44" to "GB", "45" to "DK",
    "46" to "SE", "47" to "NO", "48" to "PL", "49" to "DE",
    "51" to "PE", "52" to "MX", "53" to "CU", "54" to "AR", "55" to "BR",
    "56" to "CL", "57" to "CO", "58" to "VE",
    "60" to "MY", "61" to "AU", "62" to "ID", "63" to "PH", "64" to "NZ",
    "65" to "SG", "66" to "TH",
    "81" to "JP", "82" to "KR", "84" to "VN", "86" to "CN",
    "90" to "TR", "91" to "IN", "92" to "PK", "93" to "AF",
    "94" to "LK", "95" to "MM",
    "212" to "MA", "213" to "DZ", "216" to "TN",
    "234" to "NG", "254" to "KE", "255" to "TZ",
    "351" to "PT", "352" to "LU", "353" to "IE", "354" to "IS",
    "355" to "AL", "356" to "MT", "358" to "FI", "359" to "BG",
    "370" to "LT", "371" to "LV", "372" to "EE",
    "380" to "UA", "381" to "RS", "385" to "HR", "386" to "SI",
    "420" to "CZ", "421" to "SK",
    "852" to "HK", "853" to "MO", "886" to "TW",
    "966" to "SA", "971" to "AE", "972" to "IL", "974" to "QA"
)

private fun countryFromCallingCode(e164Number: String): String? {
    if (!e164Number.startsWith("+")) return null
    val digits = e164Number.drop(1)
    for (len in 1..3) {
        if (digits.length > len) {
            CALLING_CODE_TO_COUNTRY[digits.substring(0, len)]?.let { return it }
        }
    }
    return null
}

private fun detectCountryFromProfile(context: Context): String? {
    cachedProfileCountry?.let { return it }
    return try {
        val dataUri = Uri.withAppendedPath(
            ContactsContract.Profile.CONTENT_URI,
            ContactsContract.Contacts.Data.CONTENT_DIRECTORY
        )
        context.contentResolver.query(
            dataUri,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val number = cursor.getString(0)?.trim() ?: continue
                if (number.startsWith("+")) {
                    val country = countryFromCallingCode(number)
                    if (country != null) {
                        cachedProfileCountry = country
                        return country
                    }
                }
            }
        }
        null
    } catch (_: Exception) {
        null
    }
}

internal fun detectCountryIso(context: Context?): String {
    if (context != null) {
        detectCountryFromProfile(context)?.let { return it }
        runCatching {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase()
                ?: tm?.networkCountryIso?.takeIf { it.isNotBlank() }?.uppercase()
        }.getOrNull()?.let { return it }
    }
    return Locale.getDefault().country.ifEmpty { "DE" }
}

private val COUNTRY_NAME_TO_ISO = buildMap<String, String> {
    fun add(iso: String, vararg names: String) = names.forEach { put(it, iso) }
    add("DE", "germany", "deutschland", "de")
    add("AT", "austria", "österreich", "oesterreich", "at")
    add("CH", "switzerland", "schweiz", "suisse", "svizzera", "ch")
    add("GB", "united kingdom", "uk", "great britain", "england", "gb")
    add("US", "united states", "usa", "us", "united states of america")
    add("FR", "france", "frankreich", "fr")
    add("IT", "italy", "italien", "italia", "it")
    add("ES", "spain", "spanien", "españa", "es")
    add("NL", "netherlands", "niederlande", "nederland", "nl")
    add("BE", "belgium", "belgien", "belgique", "belgië", "be")
    add("PL", "poland", "polen", "polska", "pl")
    add("CZ", "czech republic", "czechia", "tschechien", "česko", "cz")
    add("SE", "sweden", "schweden", "sverige", "se")
    add("NO", "norway", "norwegen", "norge", "no")
    add("DK", "denmark", "dänemark", "danmark", "dk")
    add("FI", "finland", "finnland", "fi")
    add("PT", "portugal", "pt")
    add("GR", "greece", "griechenland", "gr")
    add("IE", "ireland", "irland", "ie")
    add("LU", "luxembourg", "luxemburg", "lu")
    add("HU", "hungary", "ungarn", "hu")
    add("RO", "romania", "rumänien", "ro")
    add("BG", "bulgaria", "bulgarien", "bg")
    add("HR", "croatia", "kroatien", "hrvatska", "hr")
    add("SI", "slovenia", "slowenien", "si")
    add("SK", "slovakia", "slowakei", "sk")
    add("LT", "lithuania", "litauen", "lt")
    add("LV", "latvia", "lettland", "lv")
    add("EE", "estonia", "estland", "ee")
    add("MT", "malta", "mt")
    add("IS", "iceland", "island", "is")
    add("AL", "albania", "albanien", "al")
    add("RS", "serbia", "serbien", "rs")
    add("UA", "ukraine", "ua")
    add("TR", "turkey", "türkei", "türkiye", "tr")
    add("RU", "russia", "russland", "ru")
    add("AU", "australia", "australien", "au")
    add("NZ", "new zealand", "neuseeland", "nz")
    add("JP", "japan", "jp")
    add("KR", "south korea", "südkorea", "korea", "kr")
    add("CN", "china", "cn")
    add("IN", "india", "indien", "in")
    add("BR", "brazil", "brasilien", "brasil", "br")
    add("MX", "mexico", "mexiko", "mx")
    add("AR", "argentina", "argentinien", "ar")
    add("ZA", "south africa", "südafrika", "za")
    add("CA", "canada", "kanada", "ca")
    add("IL", "israel", "il")
    add("SA", "saudi arabia", "saudi-arabien", "sa")
    add("AE", "united arab emirates", "vereinigte arabische emirate", "uae", "ae")
    add("TW", "taiwan", "tw")
    add("HK", "hong kong", "hongkong", "hk")
    add("SG", "singapore", "singapur", "sg")
    add("TH", "thailand", "th")
    add("MY", "malaysia", "my")
    add("ID", "indonesia", "indonesien", "id")
    add("PH", "philippines", "philippinen", "ph")
    add("VN", "vietnam", "vn")
    add("EG", "egypt", "ägypten", "eg")
    add("MA", "morocco", "marokko", "ma")
    add("NG", "nigeria", "ng")
    add("KE", "kenya", "kenia", "ke")
    add("CO", "colombia", "kolumbien", "co")
    add("CL", "chile", "cl")
    add("PE", "peru", "pe")
}

fun countryFromAddresses(addresses: List<net.meekorah.hestia.domain.model.PostalAddressEntry>): String? {
    for (addr in addresses) {
        val raw = addr.country?.trim() ?: continue
        if (raw.isBlank()) continue
        val upper = raw.uppercase()
        if (upper.length == 2 && upper.all { it.isLetter() }) {
            return upper
        }
        COUNTRY_NAME_TO_ISO[raw.lowercase()]?.let { return it }
    }
    return null
}

fun countryFromNumbers(numbers: List<String>): String? {
    for (num in numbers) {
        val trimmed = num.trim()
        if (trimmed.startsWith("+")) {
            countryFromCallingCode(trimmed)?.let { return it }
        } else if (trimmed.startsWith("00")) {
            val asPlus = "+" + trimmed.filter { it.isDigit() }.removePrefix("00")
            countryFromCallingCode(asPlus)?.let { return it }
        }
    }
    return null
}

fun normalizeToE164(number: String, context: Context? = null, contactCountry: String? = null): String {
    if (number.isBlank()) return number
    val trimmed = number.trim()
    if (trimmed.contains('*') || trimmed.contains('#')) return trimmed

    val digitsOnly = trimmed.filter { it.isDigit() }
    if (digitsOnly.isEmpty()) return trimmed
    if (digitsOnly.length < 5) return trimmed

    val canonical = when {
        trimmed.startsWith("+") -> "+$digitsOnly"
        trimmed.startsWith("00") -> "+${digitsOnly.removePrefix("00")}"
        else -> digitsOnly
    }

    if (canonical.startsWith("+") && digitsOnly.length in 7..15) return canonical

    val country = contactCountry ?: detectCountryIso(context)
    return PhoneNumberUtils.formatNumberToE164(canonical, country) ?: canonical
}

fun areNumbersEqual(num1: String?, num2: String?, context: Context? = null): Boolean {
    if (num1.isNullOrBlank() || num2.isNullOrBlank()) return false
    val trim1 = num1.trim()
    val trim2 = num2.trim()
    if (trim1.equals(trim2, ignoreCase = true)) return true

    if (trim1.contains('*') || trim1.contains('#') || trim2.contains('*') || trim2.contains('#')) {
        val dial1 = trim1.filter { it.isDigit() || it == '*' || it == '#' || it == '+' }
        val dial2 = trim2.filter { it.isDigit() || it == '*' || it == '#' || it == '+' }
        return dial1.isNotEmpty() && dial1 == dial2
    }

    val e1 = normalizeToE164(trim1, context)
    val e2 = normalizeToE164(trim2, context)
    if (e1.startsWith("+") && e2.startsWith("+")) return e1 == e2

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
