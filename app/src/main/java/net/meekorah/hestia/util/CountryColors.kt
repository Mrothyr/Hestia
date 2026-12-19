package net.meekorah.hestia.util

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import net.meekorah.hestia.domain.model.Contact

private val COUNTRY_FLAG_COLORS = mapOf(
    "DE" to listOf(Color(0xFF000000), Color(0xFFDD0000), Color(0xFFFFCC00)),
    "AT" to listOf(Color(0xFFED2939), Color(0xFFFFFFFF), Color(0xFFED2939)),
    "CH" to listOf(Color(0xFFFF0000), Color(0xFFFFFFFF), Color(0xFFFF0000)),
    "GB" to listOf(Color(0xFF00247D), Color(0xFFFFFFFF), Color(0xFFCF142B)),
    "US" to listOf(Color(0xFF3C3B6E), Color(0xFFFFFFFF), Color(0xFFB22234)),
    "FR" to listOf(Color(0xFF002395), Color(0xFFFFFFFF), Color(0xFFED2939)),
    "IT" to listOf(Color(0xFF009246), Color(0xFFFFFFFF), Color(0xFFCE2B37)),
    "ES" to listOf(Color(0xFFAA151B), Color(0xFFF1BF00), Color(0xFFAA151B)),
    "NL" to listOf(Color(0xFFAE1C28), Color(0xFFFFFFFF), Color(0xFF21468B)),
    "BE" to listOf(Color(0xFF000000), Color(0xFFFDDA24), Color(0xFFEF3340)),
    "PL" to listOf(Color(0xFFFFFFFF), Color(0xFFDC143C)),
    "CZ" to listOf(Color(0xFFFFFFFF), Color(0xFFD7141A), Color(0xFF11457E)),
    "SE" to listOf(Color(0xFF006AA7), Color(0xFFFECC00), Color(0xFF006AA7)),
    "NO" to listOf(Color(0xFFBA0C2F), Color(0xFFFFFFFF), Color(0xFF00205B)),
    "DK" to listOf(Color(0xFFC8102E), Color(0xFFFFFFFF), Color(0xFFC8102E)),
    "FI" to listOf(Color(0xFFFFFFFF), Color(0xFF003580), Color(0xFFFFFFFF)),
    "PT" to listOf(Color(0xFF006600), Color(0xFFFF0000)),
    "GR" to listOf(Color(0xFF0D5EAF), Color(0xFFFFFFFF)),
    "IE" to listOf(Color(0xFF169B62), Color(0xFFFFFFFF), Color(0xFFFF883E)),
    "LU" to listOf(Color(0xFFED2939), Color(0xFFFFFFFF), Color(0xFF00A1DE)),
    "HU" to listOf(Color(0xFFCE2939), Color(0xFFFFFFFF), Color(0xFF477050)),
    "RO" to listOf(Color(0xFF002B7F), Color(0xFFFCD116), Color(0xFFCE1126)),
    "BG" to listOf(Color(0xFFFFFFFF), Color(0xFF00966E), Color(0xFFD62612)),
    "HR" to listOf(Color(0xFFFF0000), Color(0xFFFFFFFF), Color(0xFF171796)),
    "SI" to listOf(Color(0xFFFFFFFF), Color(0xFF005DA6), Color(0xFFED1C24)),
    "SK" to listOf(Color(0xFFFFFFFF), Color(0xFF0B4EA2), Color(0xFFEE1C25)),
    "LT" to listOf(Color(0xFFFDB913), Color(0xFF006A44), Color(0xFFC1272D)),
    "LV" to listOf(Color(0xFF9E3039), Color(0xFFFFFFFF), Color(0xFF9E3039)),
    "EE" to listOf(Color(0xFF0072CE), Color(0xFF000000), Color(0xFFFFFFFF)),
    "AL" to listOf(Color(0xFFE41E20), Color(0xFF000000), Color(0xFFE41E20)),
    "RS" to listOf(Color(0xFFFF0000), Color(0xFF0C4076), Color(0xFFFFFFFF)),
    "UA" to listOf(Color(0xFF005BBB), Color(0xFFFFD500)),
    "TR" to listOf(Color(0xFFE30A17), Color(0xFFFFFFFF), Color(0xFFE30A17)),
    "RU" to listOf(Color(0xFFFFFFFF), Color(0xFF0039A6), Color(0xFFD52B1E)),
    "AU" to listOf(Color(0xFF00008B), Color(0xFFFFFFFF), Color(0xFFFF0000)),
    "NZ" to listOf(Color(0xFF00247D), Color(0xFFFFFFFF), Color(0xFFCC142B)),
    "JP" to listOf(Color(0xFFFFFFFF), Color(0xFFBC002D), Color(0xFFFFFFFF)),
    "KR" to listOf(Color(0xFFFFFFFF), Color(0xFFCD2E3A), Color(0xFF003478)),
    "CN" to listOf(Color(0xFFDE2910), Color(0xFFFFDE00), Color(0xFFDE2910)),
    "IN" to listOf(Color(0xFFFF9933), Color(0xFFFFFFFF), Color(0xFF138808)),
    "BR" to listOf(Color(0xFF009C3B), Color(0xFFFEDF00), Color(0xFF002776)),
    "MX" to listOf(Color(0xFF006847), Color(0xFFFFFFFF), Color(0xFFCE1126)),
    "AR" to listOf(Color(0xFF74ACDF), Color(0xFFFFFFFF), Color(0xFF74ACDF)),
    "ZA" to listOf(Color(0xFF007A4D), Color(0xFFFFB612), Color(0xFF000000)),
    "CA" to listOf(Color(0xFFFF0000), Color(0xFFFFFFFF), Color(0xFFFF0000)),
    "IL" to listOf(Color(0xFFFFFFFF), Color(0xFF0038B8), Color(0xFFFFFFFF)),
    "SA" to listOf(Color(0xFF006C35), Color(0xFFFFFFFF), Color(0xFF006C35)),
    "AE" to listOf(Color(0xFF00732F), Color(0xFFFFFFFF), Color(0xFF000000)),
    "TW" to listOf(Color(0xFF000095), Color(0xFFFFFFFF), Color(0xFFFE0000)),
    "HK" to listOf(Color(0xFFDE2910), Color(0xFFFFFFFF), Color(0xFFDE2910)),
    "SG" to listOf(Color(0xFFEF3340), Color(0xFFFFFFFF)),
    "TH" to listOf(Color(0xFFED1C24), Color(0xFFFFFFFF), Color(0xFF2D2A4A)),
    "MY" to listOf(Color(0xFF010066), Color(0xFFCC0000), Color(0xFFFFCC00)),
    "ID" to listOf(Color(0xFFFF0000), Color(0xFFFFFFFF)),
    "PH" to listOf(Color(0xFF0038A8), Color(0xFFCE1126), Color(0xFFFFFFFF)),
    "VN" to listOf(Color(0xFFDA251D), Color(0xFFFFFF00), Color(0xFFDA251D)),
    "EG" to listOf(Color(0xFFCE1126), Color(0xFFFFFFFF), Color(0xFF000000)),
    "MA" to listOf(Color(0xFFC1272D), Color(0xFF006233), Color(0xFFC1272D)),
    "NG" to listOf(Color(0xFF008751), Color(0xFFFFFFFF), Color(0xFF008751)),
    "KE" to listOf(Color(0xFF000000), Color(0xFFBB0000), Color(0xFF006600)),
    "CO" to listOf(Color(0xFFFCD116), Color(0xFF003893), Color(0xFFCE1126)),
    "CL" to listOf(Color(0xFFFFFFFF), Color(0xFF0039A6), Color(0xFFD52B1E)),
    "PE" to listOf(Color(0xFFD91023), Color(0xFFFFFFFF), Color(0xFFD91023))
)

private const val COUNTRY_TINT_ALPHA = 0.10f

fun countryForContact(contact: Contact, context: android.content.Context? = null): String? {
    return countryFromAddresses(contact.addressEntries)
        ?: countryFromNumbers(contact.phoneNumbers)
        ?: context?.let { detectCountryIso(it) }
}

fun countryTintColor(countryIso: String?): Color? {
    if (countryIso == null) return null
    val colors = COUNTRY_FLAG_COLORS[countryIso] ?: return null
    return colors.first().copy(alpha = COUNTRY_TINT_ALPHA)
}

fun contactCountryTint(contact: Contact): Color? {
    return countryTintColor(countryForContact(contact))
}

fun countryFlagBrush(countryIso: String?, surfaceColor: Color): Brush? {
    if (countryIso == null) return null
    val colors = COUNTRY_FLAG_COLORS[countryIso] ?: return null
    val tinted = colors.map { it.copy(alpha = COUNTRY_TINT_ALPHA).compositeOver(surfaceColor) }
    return Brush.horizontalGradient(tinted)
}

fun contactCountryBrush(contact: Contact, surfaceColor: Color, context: android.content.Context? = null): Brush? {
    return countryFlagBrush(countryForContact(contact, context), surfaceColor)
}
