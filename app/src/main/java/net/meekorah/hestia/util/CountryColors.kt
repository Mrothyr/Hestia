package net.meekorah.hestia.util

import androidx.compose.ui.graphics.Color
import net.meekorah.hestia.domain.model.Contact

private val COUNTRY_COLORS = mapOf(
    "DE" to Color(0xFFDD0000),
    "AT" to Color(0xFFED2939),
    "CH" to Color(0xFFFF0000),
    "GB" to Color(0xFF00247D),
    "US" to Color(0xFF3C3B6E),
    "FR" to Color(0xFF002395),
    "IT" to Color(0xFF009246),
    "ES" to Color(0xFFAA151B),
    "NL" to Color(0xFFAE1C28),
    "BE" to Color(0xFFFDDA24),
    "PL" to Color(0xFFDC143C),
    "CZ" to Color(0xFF11457E),
    "SE" to Color(0xFF006AA7),
    "NO" to Color(0xFFBA0C2F),
    "DK" to Color(0xFFC8102E),
    "FI" to Color(0xFF003580),
    "PT" to Color(0xFF006600),
    "GR" to Color(0xFF0D5EAF),
    "IE" to Color(0xFF169B62),
    "LU" to Color(0xFF00A1DE),
    "HU" to Color(0xFFCE2939),
    "RO" to Color(0xFF002B7F),
    "BG" to Color(0xFF00966E),
    "HR" to Color(0xFFFF0000),
    "SI" to Color(0xFF005DA6),
    "SK" to Color(0xFF0B4EA2),
    "LT" to Color(0xFFFDB913),
    "LV" to Color(0xFF9E3039),
    "EE" to Color(0xFF0072CE),
    "AL" to Color(0xFFE41E20),
    "RS" to Color(0xFF0C4076),
    "UA" to Color(0xFF005BBB),
    "TR" to Color(0xFFE30A17),
    "RU" to Color(0xFF0039A6),
    "AU" to Color(0xFF00008B),
    "NZ" to Color(0xFF00247D),
    "JP" to Color(0xFFBC002D),
    "KR" to Color(0xFF003478),
    "CN" to Color(0xFFDE2910),
    "IN" to Color(0xFFFF9933),
    "BR" to Color(0xFF009C3B),
    "MX" to Color(0xFF006847),
    "AR" to Color(0xFF74ACDF),
    "ZA" to Color(0xFF007A4D),
    "CA" to Color(0xFFFF0000),
    "IL" to Color(0xFF0038B8),
    "SA" to Color(0xFF006C35),
    "AE" to Color(0xFF00732F),
    "TW" to Color(0xFF000095),
    "HK" to Color(0xFFDE2910),
    "SG" to Color(0xFFEF3340),
    "TH" to Color(0xFF2D2A4A),
    "MY" to Color(0xFF010066),
    "ID" to Color(0xFFFF0000),
    "PH" to Color(0xFF0038A8),
    "VN" to Color(0xFFDA251D),
    "EG" to Color(0xFFCE1126),
    "MA" to Color(0xFFC1272D),
    "NG" to Color(0xFF008751),
    "KE" to Color(0xFF006600),
    "CO" to Color(0xFFFCD116),
    "CL" to Color(0xFFD52B1E),
    "PE" to Color(0xFFD91023)
)

private const val COUNTRY_TINT_ALPHA = 0.10f

fun countryForContact(contact: Contact): String? {
    return countryFromAddresses(contact.addressEntries)
        ?: countryFromNumbers(contact.phoneNumbers)
}

fun countryTintColor(countryIso: String?): Color? {
    if (countryIso == null) return null
    val base = COUNTRY_COLORS[countryIso] ?: return null
    return base.copy(alpha = COUNTRY_TINT_ALPHA)
}

fun contactCountryTint(contact: Contact): Color? {
    return countryTintColor(countryForContact(contact))
}
