package net.meekorah.hestia.domain.profile

import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract.CommonDataKinds
import android.provider.ContactsContract.Data
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.countryFromAddresses
import net.meekorah.hestia.util.countryFromNumbers
import net.meekorah.hestia.util.normalizeToE164

/**
 * Builds ContactsContract data rows for the profile-relevant fields of a [Contact].
 * Rows carry MIMETYPE and DATA columns only; the caller supplies RAW_CONTACT_ID
 * (via URI path or back reference).
 *
 * The field set matches [ProfileContentHasher], so a contact written with these rows
 * hashes identically when read back.
 */
object ContactDataRows {

    /** Mimetypes fully replaced when writing a profile copy. Photo and group membership are left alone. */
    val MANAGED_MIMETYPES = setOf(
        CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
        CommonDataKinds.Nickname.CONTENT_ITEM_TYPE,
        CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
        CommonDataKinds.Email.CONTENT_ITEM_TYPE,
        CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE,
        CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
        CommonDataKinds.Website.CONTENT_ITEM_TYPE,
        CommonDataKinds.Event.CONTENT_ITEM_TYPE,
        CommonDataKinds.Relation.CONTENT_ITEM_TYPE,
        CommonDataKinds.Note.CONTENT_ITEM_TYPE
    )

    fun build(contact: Contact, notes: String? = contact.notes, context: Context? = null, normalizePhones: Boolean = false): List<ContentValues> {
        val rows = mutableListOf<ContentValues>()

        fun row(mime: String, block: ContentValues.() -> Unit) {
            rows += ContentValues().apply {
                put(Data.MIMETYPE, mime)
                block()
            }
        }

        val hasStructuredName = listOf(
            contact.prefix, contact.givenName, contact.middleName, contact.familyName, contact.suffix
        ).any { !it.isNullOrBlank() }
        row(CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE) {
            if (hasStructuredName) {
                put(CommonDataKinds.StructuredName.PREFIX, contact.prefix)
                put(CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
                put(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
                put(CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
                put(CommonDataKinds.StructuredName.SUFFIX, contact.suffix)
            } else {
                put(CommonDataKinds.StructuredName.DISPLAY_NAME, contact.name)
            }
        }

        contact.nickname?.takeIf { it.isNotBlank() }?.let { nick ->
            row(CommonDataKinds.Nickname.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Nickname.NAME, nick)
            }
        }

        val phones = contact.phones.ifEmpty {
            contact.phoneNumbers.map { net.meekorah.hestia.domain.model.PhoneNumberEntry(it) }
        }
        val contactCountry = if (normalizePhones) {
            countryFromAddresses(contact.addressEntries)
                ?: countryFromNumbers(phones.map { it.number })
        } else null
        phones.filter { it.number.isNotBlank() }.forEach { p ->
            val phoneNum = if (normalizePhones) normalizeToE164(p.number, context, contactCountry) else p.number
            row(CommonDataKinds.Phone.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Phone.NUMBER, phoneNum)
                put(CommonDataKinds.Phone.TYPE, p.type)
                put(CommonDataKinds.Phone.LABEL, p.label)
            }
        }

        val emails = contact.emailEntries.ifEmpty {
            contact.emails.map { net.meekorah.hestia.domain.model.EmailEntry(it) }
        }
        emails.filter { it.address.isNotBlank() }.forEach { e ->
            row(CommonDataKinds.Email.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Email.ADDRESS, e.address)
                put(CommonDataKinds.Email.TYPE, e.type)
                put(CommonDataKinds.Email.LABEL, e.label)
            }
        }

        contact.addressEntries.filter { it.address.isNotBlank() }.forEach { a ->
            row(CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, a.address)
                put(CommonDataKinds.StructuredPostal.TYPE, a.type)
                put(CommonDataKinds.StructuredPostal.LABEL, a.label)
                put(CommonDataKinds.StructuredPostal.STREET, a.street)
                put(CommonDataKinds.StructuredPostal.CITY, a.city)
                put(CommonDataKinds.StructuredPostal.REGION, a.region)
                put(CommonDataKinds.StructuredPostal.POSTCODE, a.postcode)
                put(CommonDataKinds.StructuredPostal.COUNTRY, a.country)
            }
        }

        contact.organizations.filter { it.company.isNotBlank() }.forEach { o ->
            row(CommonDataKinds.Organization.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Organization.COMPANY, o.company)
                put(CommonDataKinds.Organization.TITLE, o.title)
                put(CommonDataKinds.Organization.DEPARTMENT, o.department)
            }
        }

        contact.websites.filter { it.url.isNotBlank() }.forEach { w ->
            row(CommonDataKinds.Website.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Website.URL, w.url)
                put(CommonDataKinds.Website.TYPE, w.type)
                put(CommonDataKinds.Website.LABEL, w.label)
            }
        }

        contact.events.filter { it.date.isNotBlank() }.forEach { ev ->
            row(CommonDataKinds.Event.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Event.START_DATE, ev.date)
                put(CommonDataKinds.Event.TYPE, ev.type)
                put(CommonDataKinds.Event.LABEL, ev.label)
            }
        }

        contact.relations.filter { it.name.isNotBlank() }.forEach { r ->
            row(CommonDataKinds.Relation.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Relation.NAME, r.name)
                put(CommonDataKinds.Relation.TYPE, r.type)
                put(CommonDataKinds.Relation.LABEL, r.label)
            }
        }

        notes?.takeIf { it.isNotBlank() }?.let { n ->
            row(CommonDataKinds.Note.CONTENT_ITEM_TYPE) {
                put(CommonDataKinds.Note.NOTE, n)
            }
        }

        return rows
    }
}
