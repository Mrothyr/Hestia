package net.meekorah.hestia.domain.profile

import net.meekorah.hestia.domain.model.Contact
import java.security.MessageDigest

object ProfileContentHasher {

    /**
     * Computes a SHA-256 content hash for a Contact, using canonicalized fields.
     * Only profile-relevant fields are included (name, phones, emails, addresses,
     * organizations, notes). Photo is excluded — synced separately.
     */
    fun computeHash(contact: Contact): String {
        val canonical = buildString {
            // Display name is derived from the structured parts and may be formatted
            // differently per source — only hash it when no structured name exists
            val hasStructured = listOf(
                contact.prefix, contact.givenName, contact.middleName, contact.familyName, contact.suffix
            ).any { !it.isNullOrBlank() }
            if (!hasStructured) appendCanonical("name", contact.name)
            appendCanonical("given", contact.givenName)
            appendCanonical("middle", contact.middleName)
            appendCanonical("family", contact.familyName)
            appendCanonical("prefix", contact.prefix)
            appendCanonical("suffix", contact.suffix)
            appendCanonical("nickname", contact.nickname)

            contact.phones.sortedBy { it.number }.forEach { p ->
                appendCanonical("phone", normalizePhone(p.number))
            }
            contact.emailEntries.sortedBy { it.address.lowercase() }.forEach { e ->
                appendCanonical("email", e.address.lowercase())
            }
            contact.addressEntries.sortedBy { it.address }.forEach { a ->
                appendCanonical("addr", a.address)
            }
            contact.organizations.sortedBy { it.company }.forEach { o ->
                appendCanonical("org", "${o.company}|${o.title.orEmpty()}|${o.department.orEmpty()}")
            }
            contact.websites.sortedBy { it.url }.forEach { w ->
                appendCanonical("web", w.url)
            }
            contact.events.sortedBy { it.date }.forEach { ev ->
                appendCanonical("event", "${ev.type}|${ev.date}")
            }

            val cleanNotes = contact.notes
                ?.replace("[own_profile]", "")
                ?.trim()
            if (!cleanNotes.isNullOrBlank()) {
                appendCanonical("notes", cleanNotes)
            }
        }

        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(canonical.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    private fun StringBuilder.appendCanonical(key: String, value: String?) {
        if (!value.isNullOrBlank()) {
            append(key).append(':').append(value.trim()).append('\n')
        }
    }

    private fun normalizePhone(number: String): String {
        return number.filter { it.isDigit() || it == '+' }
    }
}
