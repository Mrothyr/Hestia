package net.meekorah.hestia.util

import android.graphics.Bitmap
import android.graphics.Color
import android.provider.ContactsContract.CommonDataKinds
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.Contact.Companion.isSentinelOrBlank
import net.meekorah.hestia.domain.model.ContactEvent
import net.meekorah.hestia.domain.model.EmailEntry
import net.meekorah.hestia.domain.model.OrganizationEntry
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.domain.model.PostalAddressEntry
import net.meekorah.hestia.domain.model.RelationEntry
import net.meekorah.hestia.domain.model.WebsiteEntry
import java.util.EnumMap

enum class VCardField(val key: String) {
    NAME("name"),
    PHONES("phones"),
    EMAILS("emails"),
    ADDRESSES("addresses"),
    ORGANIZATION("organization"),
    WEBSITES("websites"),
    EVENTS("events"),
    NOTES("notes"),
    NICKNAME("nickname"),
    RELATIONS("relations"),
    GROUPS("groups"),
    FAVORITE("favorite"),
    COMPANION_DATA("companion_data")
}

object QrCodeUtils {
    fun generateQrCode(content: String, size: Int): Bitmap? {
        return try {
            val hints: MutableMap<EncodeHintType, Any> = EnumMap(EncodeHintType::class.java)
            hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            hints[EncodeHintType.MARGIN] = 1

            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (e: Exception) {
            Log.e("QrCodeUtils", "Error: ${e.message}", e)
            null
        }
    }

    fun generateVCard(name: String, phone: String?, email: String?): String {
        return buildString {
            append("BEGIN:VCARD\n")
            append("VERSION:3.0\n")
            append("FN:$name\n")
            if (!phone.isSentinelOrBlank()) {
                append("TEL;TYPE=CELL:$phone\n")
            }
            if (!email.isNullOrBlank()) {
                append("EMAIL:$email\n")
            }
            append("END:VCARD")
        }
    }

    fun generateVCard(
        contact: Contact,
        fields: Set<VCardField>,
        companionDataProvider: ((String) -> String?)? = null
    ): String {
        return buildString {
            append("BEGIN:VCARD\n")
            append("VERSION:3.0\n")

            if (VCardField.NAME in fields) {
                append("FN:${contact.formattedDisplayName}\n")
                val n = buildString {
                    append(contact.familyName.orEmpty().escapeVCard())
                    append(";")
                    append(contact.givenName.orEmpty().escapeVCard())
                    append(";")
                    append(contact.middleName.orEmpty().escapeVCard())
                    append(";")
                    append(contact.prefix.orEmpty().escapeVCard())
                    append(";")
                    append(contact.suffix.orEmpty().escapeVCard())
                }
                if (n != ";;;;") append("N:$n\n")
            }

            if (VCardField.NICKNAME in fields && !contact.nickname.isNullOrBlank()) {
                append("NICKNAME:${contact.nickname.escapeVCard()}\n")
            }

            if (VCardField.PHONES in fields) {
                val phones = contact.phones.ifEmpty {
                    contact.phoneNumbers.map { PhoneNumberEntry(it) }
                }
                for (phone in phones) {
                    if (phone.number.isBlank()) continue
                    val typeStr = phoneTypeToVCard(phone.type)
                    append("TEL;TYPE=$typeStr:${phone.number}\n")
                }
            }

            if (VCardField.EMAILS in fields) {
                val emails = contact.emailEntries.ifEmpty {
                    contact.emails.map { EmailEntry(it) }
                }
                for (email in emails) {
                    if (email.address.isBlank()) continue
                    val typeStr = emailTypeToVCard(email.type)
                    append("EMAIL;TYPE=$typeStr:${email.address}\n")
                }
            }

            if (VCardField.ADDRESSES in fields) {
                val addresses = contact.addressEntries.ifEmpty {
                    contact.addresses.map { PostalAddressEntry(it) }
                }
                for (addr in addresses) {
                    val typeStr = addressTypeToVCard(addr.type)
                    val structured = buildString {
                        append(";") // PO Box
                        append(";") // Extended address
                        append(addr.street.orEmpty().escapeVCard())
                        append(";")
                        append(addr.city.orEmpty().escapeVCard())
                        append(";")
                        append(addr.region.orEmpty().escapeVCard())
                        append(";")
                        append(addr.postcode.orEmpty().escapeVCard())
                        append(";")
                        append(addr.country.orEmpty().escapeVCard())
                    }
                    append("ADR;TYPE=$typeStr:$structured\n")
                }
            }

            if (VCardField.ORGANIZATION in fields) {
                for (org in contact.organizations) {
                    if (org.company.isBlank()) continue
                    append("ORG:${org.company.escapeVCard()}")
                    if (!org.department.isNullOrBlank()) append(";${org.department.escapeVCard()}")
                    append("\n")
                    if (!org.title.isNullOrBlank()) append("TITLE:${org.title.escapeVCard()}\n")
                }
            }

            if (VCardField.WEBSITES in fields) {
                for (website in contact.websites) {
                    if (website.url.isBlank()) continue
                    append("URL:${website.url}\n")
                }
            }

            if (VCardField.RELATIONS in fields) {
                for (relation in contact.relations) {
                    if (relation.name.isBlank()) continue
                    append("X-HESTIA-RELATION;TYPE=${relationTypeToVCard(relation.type)}:${relation.name.escapeVCard()}\n")
                }
            }

            if (VCardField.EVENTS in fields) {
                for (event in contact.events) {
                    if (event.date.isBlank()) continue
                    when (event.type) {
                        CommonDataKinds.Event.TYPE_BIRTHDAY -> append("BDAY:${event.date}\n")
                        CommonDataKinds.Event.TYPE_ANNIVERSARY -> append("ANNIVERSARY:${event.date}\n")
                        else -> append("X-HESTIA-EVENT;TYPE=${event.type}:${event.date}\n")
                    }
                }
            }

            if (VCardField.GROUPS in fields) {
                for (group in contact.groups) {
                    if (group.isBlank()) continue
                    append("CATEGORIES:${group.escapeVCard()}\n")
                }
            }

            if (VCardField.NOTES in fields && !contact.notes.isNullOrBlank()) {
                append("NOTE:${contact.notes.escapeVCard()}\n")
            }

            if (VCardField.FAVORITE in fields && contact.isFavorite) {
                append("X-HESTIA-FAVORITE:true\n")
            }

            if (VCardField.COMPANION_DATA in fields && companionDataProvider != null) {
                companionDataProvider(contact.id)?.let { b64 ->
                    append("X-HESTIA-COMPANION:true\n")
                    append("X-HESTIA-COMPANION-DATA;ENCODING=b:$b64\n")
                }
            }

            append("END:VCARD")
        }
    }

    fun availableFields(contact: Contact): List<VCardField> {
        val fields = mutableListOf(VCardField.NAME)
        if (contact.phones.isNotEmpty()) fields += VCardField.PHONES
        if (contact.emailEntries.isNotEmpty()) fields += VCardField.EMAILS
        if (contact.addressEntries.isNotEmpty()) fields += VCardField.ADDRESSES
        if (contact.organizations.isNotEmpty()) fields += VCardField.ORGANIZATION
        if (contact.websites.isNotEmpty()) fields += VCardField.WEBSITES
        if (contact.relations.isNotEmpty()) fields += VCardField.RELATIONS
        if (contact.events.isNotEmpty()) fields += VCardField.EVENTS
        if (contact.groups.isNotEmpty()) fields += VCardField.GROUPS
        if (!contact.notes.isNullOrBlank()) fields += VCardField.NOTES
        if (!contact.nickname.isNullOrBlank()) fields += VCardField.NICKNAME
        if (contact.isFavorite) fields += VCardField.FAVORITE
        return fields
    }

    // ── vCard Parsing ─────────────────────────────────────────────────

    data class VCardParseResult(
        val contact: Contact,
        val companionData: String? = null
    )

    fun parseVCard(vCardText: String): Contact? =
        parseAllVCardsWithMeta(vCardText).firstOrNull()?.contact

    fun parseAllVCards(vCardText: String): List<Contact> =
        parseAllVCardsWithMeta(vCardText).map { it.contact }

    fun parseAllVCardsWithMeta(vCardText: String): List<VCardParseResult> {
        val results = mutableListOf<VCardParseResult>()
        val unfolded = unfoldLines(vCardText)

        var fn = ""
        var prefix: String? = null
        var given: String? = null
        var middle: String? = null
        var family: String? = null
        var suffix: String? = null
        var nickname: String? = null
        var notes: String? = null
        var favorite = false
        var companionData: String? = null
        val phones = mutableListOf<PhoneNumberEntry>()
        val emails = mutableListOf<EmailEntry>()
        val addresses = mutableListOf<PostalAddressEntry>()
        val orgs = mutableListOf<OrganizationEntry>()
        val websites = mutableListOf<WebsiteEntry>()
        val relations = mutableListOf<RelationEntry>()
        val events = mutableListOf<ContactEvent>()
        val groups = mutableListOf<String>()
        var pendingOrgCompany: String? = null
        var pendingOrgDept: String? = null

        fun reset() {
            fn = ""; prefix = null; given = null; middle = null
            family = null; suffix = null; nickname = null; notes = null
            favorite = false; companionData = null
            phones.clear(); emails.clear(); addresses.clear()
            orgs.clear(); websites.clear(); relations.clear()
            events.clear(); groups.clear()
            pendingOrgCompany = null; pendingOrgDept = null
        }

        for (line in unfolded) {
            val trimmed = line.trim()
            if (trimmed.equals("END:VCARD", ignoreCase = true)) {
                if (pendingOrgCompany != null) {
                    orgs.add(OrganizationEntry(pendingOrgCompany!!, department = pendingOrgDept))
                }
                if (fn.isNotEmpty() || phones.isNotEmpty() || emails.isNotEmpty()) {
                    val resolvedName = fn.ifBlank {
                        listOfNotNull(given, family).joinToString(" ").ifBlank {
                            phones.firstOrNull()?.number ?: emails.firstOrNull()?.address ?: Contact.SENTINEL_UNKNOWN
                        }
                    }
                    results.add(VCardParseResult(
                        contact = Contact(
                            id = "0",
                            name = resolvedName,
                            prefix = prefix,
                            givenName = given,
                            middleName = middle,
                            familyName = family,
                            suffix = suffix,
                            nickname = nickname,
                            phones = phones.toList(),
                            phoneNumbers = phones.map { it.number },
                            emailEntries = emails.toList(),
                            emails = emails.map { it.address },
                            addressEntries = addresses.toList(),
                            addresses = addresses.map { it.address },
                            organizations = orgs.toList(),
                            websites = websites.toList(),
                            relations = relations.toList(),
                            events = events.toList(),
                            groups = groups.toList(),
                            notes = notes,
                            isFavorite = favorite
                        ),
                        companionData = companionData
                    ))
                }
                reset()
                continue
            }
            if (!trimmed.contains(":")) continue
            val propPart = trimmed.substringBefore(":")
            val propVal = trimmed.substringAfter(":").trim()
            if (propVal.isEmpty()) continue
            val propKey = propPart.substringBefore(";").substringAfterLast(".").uppercase()
            val typeParams = propPart.uppercase()

            when (propKey) {
                "FN" -> fn = unescapeVCard(decodeValue(propPart, propVal))
                "N" -> {
                    val parts = decodeValue(propPart, propVal).split(";")
                    family = parts.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                    given = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                    middle = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                    prefix = parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                    suffix = parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                }
                "NICKNAME" -> nickname = unescapeVCard(decodeValue(propPart, propVal))
                "TEL" -> {
                    val num = propVal.removePrefix("tel:").removePrefix("TEL:").trim()
                    if (num.isNotEmpty()) phones.add(PhoneNumberEntry(num, parsePhoneType(typeParams)))
                }
                "EMAIL" -> {
                    val email = propVal.removePrefix("mailto:").removePrefix("MAILTO:").trim()
                    if (email.isNotEmpty()) emails.add(EmailEntry(email, parseEmailType(typeParams)))
                }
                "ADR" -> {
                    val parts = decodeValue(propPart, propVal).split(";")
                    val street = parts.getOrNull(2)?.let { unescapeVCard(it) } ?: ""
                    val city = parts.getOrNull(3)?.let { unescapeVCard(it) } ?: ""
                    val region = parts.getOrNull(4)?.let { unescapeVCard(it) } ?: ""
                    val postcode = parts.getOrNull(5)?.let { unescapeVCard(it) } ?: ""
                    val country = parts.getOrNull(6)?.let { unescapeVCard(it) } ?: ""
                    val full = listOf(street, city, region, postcode, country).filter { it.isNotBlank() }.joinToString(", ")
                    if (full.isNotBlank()) {
                        addresses.add(PostalAddressEntry(full, parseAddrType(typeParams),
                            street = street.ifBlank { null }, city = city.ifBlank { null },
                            region = region.ifBlank { null }, postcode = postcode.ifBlank { null },
                            country = country.ifBlank { null }))
                    }
                }
                "ORG" -> {
                    if (pendingOrgCompany != null) {
                        orgs.add(OrganizationEntry(pendingOrgCompany!!, department = pendingOrgDept))
                    }
                    val orgParts = decodeValue(propPart, propVal).split(";")
                    pendingOrgCompany = unescapeVCard(orgParts[0])
                    pendingOrgDept = orgParts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { unescapeVCard(it) }
                }
                "TITLE" -> {
                    if (pendingOrgCompany != null) {
                        orgs.add(OrganizationEntry(pendingOrgCompany!!, title = unescapeVCard(decodeValue(propPart, propVal)), department = pendingOrgDept))
                        pendingOrgCompany = null; pendingOrgDept = null
                    }
                }
                "URL" -> websites.add(WebsiteEntry(propVal))
                "BDAY" -> events.add(ContactEvent(CommonDataKinds.Event.TYPE_BIRTHDAY, null, propVal))
                "ANNIVERSARY" -> events.add(ContactEvent(CommonDataKinds.Event.TYPE_ANNIVERSARY, null, propVal))
                "X-HESTIA-EVENT" -> {
                    val eventType = Regex("TYPE=(\\d+)").find(typeParams)?.groupValues?.get(1)?.toIntOrNull() ?: CommonDataKinds.Event.TYPE_OTHER
                    events.add(ContactEvent(eventType, null, propVal))
                }
                "X-HESTIA-RELATION" -> relations.add(RelationEntry(unescapeVCard(propVal), parseRelationType(typeParams)))
                "CATEGORIES" -> groups.addAll(propVal.split(",").map { unescapeVCard(it.trim()) }.filter { it.isNotBlank() })
                "NOTE" -> notes = unescapeVCard(decodeValue(propPart, propVal)).replace("\\n", "\n")
                "X-HESTIA-COMPANION-DATA" -> companionData = propVal
                "X-HESTIA-FAVORITE" -> favorite = propVal.equals("true", ignoreCase = true)
            }
        }
        return results
    }

    private fun unfoldLines(text: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (rawLine in text.lines()) {
            if (rawLine.startsWith(" ") || rawLine.startsWith("\t")) {
                sb.append(rawLine.substring(1))
            } else {
                if (sb.isNotEmpty()) result.add(sb.toString())
                sb.clear()
                sb.append(rawLine)
            }
        }
        if (sb.isNotEmpty()) result.add(sb.toString())
        return result
    }

    private fun decodeValue(propPart: String, value: String): String {
        val upper = propPart.uppercase()
        if ("ENCODING=QUOTED-PRINTABLE" in upper) {
            return decodeQuotedPrintable(value, parseCharset(upper))
        }
        return value
    }

    private fun parseCharset(params: String): String {
        val match = Regex("CHARSET=([^;:]+)").find(params)
        return match?.groupValues?.get(1) ?: "UTF-8"
    }

    private fun decodeQuotedPrintable(input: String, charset: String): String {
        val bytes = mutableListOf<Byte>()
        var i = 0
        val cleaned = input.replace("=\n", "").replace("=\r\n", "").replace("=\r", "")
        while (i < cleaned.length) {
            if (cleaned[i] == '=' && i + 2 < cleaned.length) {
                val hex = cleaned.substring(i + 1, i + 3)
                try {
                    bytes.add(hex.toInt(16).toByte())
                    i += 3
                    continue
                } catch (_: NumberFormatException) { }
            }
            bytes.add(cleaned[i].code.toByte())
            i++
        }
        return try {
            String(bytes.toByteArray(), java.nio.charset.Charset.forName(charset))
        } catch (_: Exception) {
            String(bytes.toByteArray(), Charsets.UTF_8)
        }
    }

    fun unescapeVCard(s: String): String =
        s.replace("\\;", ";").replace("\\,", ",").replace("\\\\", "\\")

    private fun parsePhoneType(params: String): Int = when {
        "CELL" in params || "MOBILE" in params -> CommonDataKinds.Phone.TYPE_MOBILE
        "FAX" in params && "WORK" in params -> CommonDataKinds.Phone.TYPE_FAX_WORK
        "FAX" in params && "HOME" in params -> CommonDataKinds.Phone.TYPE_FAX_HOME
        "FAX" in params -> CommonDataKinds.Phone.TYPE_FAX_WORK
        "PAGER" in params -> CommonDataKinds.Phone.TYPE_PAGER
        "WORK" in params -> CommonDataKinds.Phone.TYPE_WORK
        "HOME" in params -> CommonDataKinds.Phone.TYPE_HOME
        "PREF" in params -> CommonDataKinds.Phone.TYPE_MAIN
        else -> CommonDataKinds.Phone.TYPE_MOBILE
    }

    private fun parseEmailType(params: String): Int = when {
        "WORK" in params -> CommonDataKinds.Email.TYPE_WORK
        "HOME" in params -> CommonDataKinds.Email.TYPE_HOME
        "CELL" in params -> CommonDataKinds.Email.TYPE_MOBILE
        else -> CommonDataKinds.Email.TYPE_OTHER
    }

    private fun parseAddrType(params: String): Int = when {
        "WORK" in params -> CommonDataKinds.StructuredPostal.TYPE_WORK
        "HOME" in params -> CommonDataKinds.StructuredPostal.TYPE_HOME
        else -> CommonDataKinds.StructuredPostal.TYPE_OTHER
    }

    private fun parseRelationType(params: String): Int = when {
        "SPOUSE" in params -> CommonDataKinds.Relation.TYPE_SPOUSE
        "CHILD" in params -> CommonDataKinds.Relation.TYPE_CHILD
        "MOTHER" in params -> CommonDataKinds.Relation.TYPE_MOTHER
        "FATHER" in params -> CommonDataKinds.Relation.TYPE_FATHER
        "PARENT" in params -> CommonDataKinds.Relation.TYPE_PARENT
        "BROTHER" in params -> CommonDataKinds.Relation.TYPE_BROTHER
        "SISTER" in params -> CommonDataKinds.Relation.TYPE_SISTER
        "FRIEND" in params -> CommonDataKinds.Relation.TYPE_FRIEND
        "RELATIVE" in params -> CommonDataKinds.Relation.TYPE_RELATIVE
        "MANAGER" in params -> CommonDataKinds.Relation.TYPE_MANAGER
        "ASSISTANT" in params -> CommonDataKinds.Relation.TYPE_ASSISTANT
        "PARTNER" in params -> CommonDataKinds.Relation.TYPE_PARTNER
        "DOMESTIC-PARTNER" in params -> CommonDataKinds.Relation.TYPE_DOMESTIC_PARTNER
        "REFERRED-BY" in params -> CommonDataKinds.Relation.TYPE_REFERRED_BY
        else -> CommonDataKinds.Relation.TYPE_FRIEND
    }

    // ── vCard Export ─────────────────────────────────────────────────

    private fun phoneTypeToVCard(type: Int): String = when (type) {
        CommonDataKinds.Phone.TYPE_HOME -> "HOME"
        CommonDataKinds.Phone.TYPE_WORK -> "WORK"
        CommonDataKinds.Phone.TYPE_MOBILE -> "CELL"
        CommonDataKinds.Phone.TYPE_FAX_HOME -> "HOME,FAX"
        CommonDataKinds.Phone.TYPE_FAX_WORK -> "WORK,FAX"
        CommonDataKinds.Phone.TYPE_PAGER -> "PAGER"
        else -> "CELL"
    }

    private fun emailTypeToVCard(type: Int): String = when (type) {
        CommonDataKinds.Email.TYPE_HOME -> "HOME"
        CommonDataKinds.Email.TYPE_WORK -> "WORK"
        else -> "INTERNET"
    }

    private fun addressTypeToVCard(type: Int): String = when (type) {
        CommonDataKinds.StructuredPostal.TYPE_HOME -> "HOME"
        CommonDataKinds.StructuredPostal.TYPE_WORK -> "WORK"
        else -> "HOME"
    }

    private fun relationTypeToVCard(type: Int): String = when (type) {
        CommonDataKinds.Relation.TYPE_ASSISTANT -> "ASSISTANT"
        CommonDataKinds.Relation.TYPE_BROTHER -> "BROTHER"
        CommonDataKinds.Relation.TYPE_CHILD -> "CHILD"
        CommonDataKinds.Relation.TYPE_DOMESTIC_PARTNER -> "DOMESTIC-PARTNER"
        CommonDataKinds.Relation.TYPE_FATHER -> "FATHER"
        CommonDataKinds.Relation.TYPE_FRIEND -> "FRIEND"
        CommonDataKinds.Relation.TYPE_MANAGER -> "MANAGER"
        CommonDataKinds.Relation.TYPE_MOTHER -> "MOTHER"
        CommonDataKinds.Relation.TYPE_PARENT -> "PARENT"
        CommonDataKinds.Relation.TYPE_PARTNER -> "PARTNER"
        CommonDataKinds.Relation.TYPE_REFERRED_BY -> "REFERRED-BY"
        CommonDataKinds.Relation.TYPE_RELATIVE -> "RELATIVE"
        CommonDataKinds.Relation.TYPE_SISTER -> "SISTER"
        CommonDataKinds.Relation.TYPE_SPOUSE -> "SPOUSE"
        else -> "OTHER"
    }

    private fun String.escapeVCard(): String =
        replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")
}
