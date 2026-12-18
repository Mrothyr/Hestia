package net.meekorah.hestia.util

import android.graphics.Bitmap
import android.graphics.Color
import android.provider.ContactsContract.CommonDataKinds
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import net.meekorah.hestia.domain.model.Contact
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
    NICKNAME("nickname")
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
            if (!phone.isNullOrBlank() && !phone.equals("Unknown", ignoreCase = true)) {
                append("TEL;TYPE=CELL:$phone\n")
            }
            if (!email.isNullOrBlank()) {
                append("EMAIL:$email\n")
            }
            append("END:VCARD")
        }
    }

    fun generateVCard(contact: Contact, fields: Set<VCardField>): String {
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
                for (phone in contact.phones) {
                    if (phone.number.isBlank()) continue
                    val typeStr = phoneTypeToVCard(phone.type)
                    append("TEL;TYPE=$typeStr:${phone.number}\n")
                }
            }

            if (VCardField.EMAILS in fields) {
                for (email in contact.emailEntries) {
                    if (email.address.isBlank()) continue
                    val typeStr = emailTypeToVCard(email.type)
                    append("EMAIL;TYPE=$typeStr:${email.address}\n")
                }
            }

            if (VCardField.ADDRESSES in fields) {
                for (addr in contact.addressEntries) {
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

            if (VCardField.EVENTS in fields) {
                for (event in contact.events) {
                    if (event.date.isBlank()) continue
                    if (event.type == CommonDataKinds.Event.TYPE_BIRTHDAY) {
                        append("BDAY:${event.date}\n")
                    } else {
                        append("X-EVENT;TYPE=${event.label ?: "OTHER"}:${event.date}\n")
                    }
                }
            }

            if (VCardField.NOTES in fields && !contact.notes.isNullOrBlank()) {
                append("NOTE:${contact.notes.escapeVCard()}\n")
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
        if (contact.events.isNotEmpty()) fields += VCardField.EVENTS
        if (!contact.notes.isNullOrBlank()) fields += VCardField.NOTES
        if (!contact.nickname.isNullOrBlank()) fields += VCardField.NICKNAME
        return fields
    }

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

    private fun String.escapeVCard(): String =
        replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")
}
