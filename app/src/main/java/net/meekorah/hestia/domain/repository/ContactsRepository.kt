package net.meekorah.hestia.domain.repository

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.Contact.Companion.isSentinelOrBlank
import net.meekorah.hestia.domain.model.Contact.Companion.isValidContactName
import net.meekorah.hestia.domain.model.ContactEvent
import net.meekorah.hestia.domain.model.EmailEntry
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.data.shadow.CompanionManager
import net.meekorah.hestia.data.shadow.ContactPrefsManager
import net.meekorah.hestia.data.shadow.ShadowConstants
import net.meekorah.hestia.data.shadow.ShadowContact
import net.meekorah.hestia.data.shadow.ShadowContactsManager
import net.meekorah.hestia.domain.model.AccountEntry
import net.meekorah.hestia.domain.model.OrganizationEntry
import net.meekorah.hestia.domain.model.PostalAddressEntry
import net.meekorah.hestia.domain.model.RelationEntry
import net.meekorah.hestia.domain.model.WebsiteEntry
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.deduplicateNumbers
import net.meekorah.hestia.util.areNumbersEqual
import net.meekorah.hestia.util.normalizePhoneNumber
import net.meekorah.hestia.util.normalizeToE164
import net.meekorah.hestia.util.countryFromAddresses
import net.meekorah.hestia.util.countryFromNumbers
import net.meekorah.hestia.util.invalidateCountryCache
import net.meekorah.hestia.util.formatPhoneNumber
import net.meekorah.hestia.util.PreferenceManager
import android.util.Log

private data class StructuredNameData(
    val prefix: String? = null,
    val givenName: String? = null,
    val middleName: String? = null,
    val familyName: String? = null,
    val suffix: String? = null
)

class ContactsRepository(
    private val context: Context,
    private val shadowContactsManager: ShadowContactsManager,
    private val companionManager: CompanionManager? = null,
    private val contactPrefsManager: ContactPrefsManager? = null,
    private val preferenceManager: PreferenceManager
) : IContactsRepository {

    companion object {
        private const val TRASH_TAG = "hestia.trash"
    }

    private val contentResolver: ContentResolver = context.contentResolver
    private val unknownLabel: String get() = context.getString(R.string.label_unknown)

    @Volatile
    private var cachedContactsList: List<Contact>? = null

    override fun invalidateCache() {
        cachedContactsList = null
    }

    private fun formatName(rawName: String): String {
        return rawName.trim()
    }

    private fun isSyncAdapterAccount(type: String?): Boolean =
        ContactUtils.isSyncAdapterType(type)

    private fun pickPrimaryAccount(
        rawList: List<AccountEntry>,
        availableAccounts: List<Account>
    ): Pair<String?, String?> {
        if (rawList.isEmpty()) return Pair(null, null)
        val local = rawList.find { ContactUtils.isLocalAccount(it.type, it.name, availableAccounts) }
        if (local != null) return Pair(local.name, local.type)

        val cloud = rawList.find { !isSyncAdapterAccount(it.type) }
        if (cloud != null) return Pair(cloud.name, cloud.type)

        return Pair(null, null)
    }

    override fun getContacts(): List<Contact> {
        val cached = cachedContactsList
        if (cached != null) {
            return cached
        }
        val contactsMap = LinkedHashMap<String, Contact>()

        val availableAccountsList = getAvailableAccounts()
        val rawAccountsMap = mutableMapOf<String, MutableList<AccountEntry>>()
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.CONTACT_ID, ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.DELETED} = 0 AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} != ?",
                arrayOf(ShadowConstants.ACCOUNT_TYPE),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val typeCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    val contactId = if (idCol != -1) cursor.getString(idCol) else null
                    val name = if (nameCol != -1) cursor.getString(nameCol) else null
                    val type = if (typeCol != -1) cursor.getString(typeCol) else null
                    if (!contactId.isNullOrBlank()) {
                        val entry = AccountEntry(name, type)
                        val list = rawAccountsMap.getOrPut(contactId) { mutableListOf() }
                        if (list.none { it.name == name && it.type == type }) {
                            list.add(entry)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepo", "Error loading raw account map", e)
        }

        // Collect contact IDs that ONLY have shadow raw contacts (to exclude from listing)
        val shadowOnlyContactIds = mutableSetOf<String>()
        try {
            val shadowContactIds = mutableSetOf<String>()
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(ShadowConstants.ACCOUNT_TYPE),
                null
            )?.use { cursor ->
                val col = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                while (cursor.moveToNext()) {
                    cursor.getString(col)?.let { shadowContactIds.add(it) }
                }
            }
            // Shadow-only = has shadow raw contacts but no non-shadow raw contacts
            for (cid in shadowContactIds) {
                if (!rawAccountsMap.containsKey(cid)) {
                    shadowOnlyContactIds.add(cid)
                }
            }
        } catch (_: Exception) {
        }

        try {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Contacts.PHOTO_URI,
                    ContactsContract.Contacts.STARRED
                ),
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_URI)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    if (contactsMap.containsKey(id)) continue
                    if (shadowOnlyContactIds.contains(id)) continue
                    val rawName = cursor.getString(nameIdx)
                    val linked = rawAccountsMap[id] ?: emptyList()
                    val (primaryName, primaryType) = pickPrimaryAccount(linked, availableAccountsList)
                    contactsMap[id] = Contact(
                        id = id,
                        name = formatName(rawName?.ifBlank { null } ?: unknownLabel),
                        photoUri = cursor.getString(photoIdx),
                        isFavorite = cursor.getInt(starredIdx) == 1,
                        phoneNumbers = mutableListOf(),
                        phones = emptyList(),
                        emails = emptyList(),
                        emailEntries = emptyList(),
                        accountName = primaryName,
                        accountType = primaryType,
                        linkedAccounts = linked
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error querying Contacts.CONTENT_URI", e)
        }

        val phoneProjection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                phoneProjection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
                val starredIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val number = cursor.getString(numberIdx) ?: continue
                    val type = if (typeIdx != -1) cursor.getInt(typeIdx) else 2
                    val label = if (labelIdx != -1) cursor.getString(labelIdx) else null

                    val existingContact = contactsMap[id]
                    if (existingContact != null) {
                        val numbers = existingContact.phoneNumbers.toMutableList()
                        val phones = existingContact.phones.toMutableList()
                        if (numbers.none { areNumbersEqual(it, number) }) {
                            numbers.add(number)
                            phones.add(PhoneNumberEntry(number = number, type = type, label = label))
                            contactsMap[id] = existingContact.copy(
                                phoneNumbers = numbers,
                                phones = phones
                            )
                        }
                    } else {
                        val linked = rawAccountsMap[id] ?: emptyList()
                        val (primaryName, primaryType) = pickPrimaryAccount(linked, availableAccountsList)
                        contactsMap[id] = Contact(
                            id = id,
                            name = formatName(cursor.getString(nameIdx) ?: unknownLabel),
                            photoUri = cursor.getString(photoIdx),
                            isFavorite = cursor.getInt(starredIdx) == 1,
                            phoneNumbers = mutableListOf(number),
                            phones = listOf(PhoneNumberEntry(number = number, type = type, label = label)),
                            accountName = primaryName,
                            accountType = primaryType,
                            linkedAccounts = linked
                        )
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error querying Phone.CONTENT_URI", e)
        }

        val emailProjection = arrayOf(
            ContactsContract.CommonDataKinds.Email.CONTACT_ID,
            ContactsContract.CommonDataKinds.Email.ADDRESS,
            ContactsContract.CommonDataKinds.Email.TYPE,
            ContactsContract.CommonDataKinds.Email.LABEL
        )

        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                emailProjection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val addrIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.LABEL)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val address = cursor.getString(addrIdx) ?: continue
                    val type = if (typeIdx != -1) cursor.getInt(typeIdx) else 1
                    val label = if (labelIdx != -1) cursor.getString(labelIdx) else null

                    val existingContact = contactsMap[id]
                    if (existingContact != null) {
                        val emails = existingContact.emails.toMutableList()
                        val emailEntries = existingContact.emailEntries.toMutableList()
                        if (!emails.contains(address)) {
                            emails.add(address)
                            emailEntries.add(EmailEntry(address = address, type = type, label = label))
                            val currentName = existingContact.name
                            val updatedName = if (currentName.isSentinelOrBlank() || currentName == unknownLabel) {
                                address
                            } else {
                                currentName
                            }
                            contactsMap[id] = existingContact.copy(
                                name = updatedName,
                                emails = emails,
                                emailEntries = emailEntries
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error querying Email.CONTENT_URI", e)
        }

        val list = contactsMap.values.toList()

        val nicknameMap = mutableMapOf<String, String>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Nickname.CONTACT_ID, ContactsContract.CommonDataKinds.Nickname.NAME),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Nickname.CONTACT_ID)
                val nickIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Nickname.NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx)
                    val nickname = cursor.getString(nickIdx)
                    if (id != null && nickname != null) {
                        nicknameMap[id] = nickname
                    }
                }
            }
        } catch (e: Exception) {}

        val structuredNameMap = mutableMapOf<String, StructuredNameData>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.StructuredName.PREFIX,
                    ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.SUFFIX
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val prefixIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.PREFIX)
                val givenIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
                val middleIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME)
                val familyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
                val suffixIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.SUFFIX)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val p = if (prefixIdx != -1) cursor.getString(prefixIdx)?.trim()?.ifBlank { null } else null
                    val g = if (givenIdx != -1) cursor.getString(givenIdx)?.trim()?.ifBlank { null } else null
                    val m = if (middleIdx != -1) cursor.getString(middleIdx)?.trim()?.ifBlank { null } else null
                    val f = if (familyIdx != -1) cursor.getString(familyIdx)?.trim()?.ifBlank { null } else null
                    val s = if (suffixIdx != -1) cursor.getString(suffixIdx)?.trim()?.ifBlank { null } else null

                    val existing = structuredNameMap[id]
                    if (existing == null) {
                        structuredNameMap[id] = StructuredNameData(p, g, m, f, s)
                    } else {
                        val preferNewGiven = existing.middleName == null && m != null && g != null
                        val preferNewFamily = existing.middleName == null && m != null && f != null
                        structuredNameMap[id] = StructuredNameData(
                            prefix = existing.prefix ?: p,
                            givenName = if (preferNewGiven) g else (existing.givenName ?: g),
                            middleName = existing.middleName ?: m,
                            familyName = if (preferNewFamily) f else (existing.familyName ?: f),
                            suffix = existing.suffix ?: s
                        )
                    }
                }
            }
        } catch (e: Exception) {}

        // Batch query: Organizations
        val orgMap = mutableMapOf<String, MutableList<OrganizationEntry>>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Organization.COMPANY,
                    ContactsContract.CommonDataKinds.Organization.TITLE,
                    ContactsContract.CommonDataKinds.Organization.DEPARTMENT
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val companyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.COMPANY)
                val titleIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.TITLE)
                val deptIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Organization.DEPARTMENT)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val company = cursor.getString(companyIdx)?.trim()?.ifBlank { null } ?: continue
                    val title = if (titleIdx != -1) cursor.getString(titleIdx)?.trim()?.ifBlank { null } else null
                    val dept = if (deptIdx != -1) cursor.getString(deptIdx)?.trim()?.ifBlank { null } else null
                    orgMap.getOrPut(id) { mutableListOf() }.add(OrganizationEntry(company, title, dept))
                }
            }
        } catch (e: Exception) {}

        // Batch query: Addresses
        val addressMap = mutableMapOf<String, MutableList<PostalAddressEntry>>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS,
                    ContactsContract.CommonDataKinds.StructuredPostal.TYPE,
                    ContactsContract.CommonDataKinds.StructuredPostal.LABEL,
                    ContactsContract.CommonDataKinds.StructuredPostal.STREET,
                    ContactsContract.CommonDataKinds.StructuredPostal.CITY,
                    ContactsContract.CommonDataKinds.StructuredPostal.REGION,
                    ContactsContract.CommonDataKinds.StructuredPostal.POSTCODE,
                    ContactsContract.CommonDataKinds.StructuredPostal.COUNTRY
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val fmtIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.LABEL)
                val streetIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.STREET)
                val cityIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.CITY)
                val regionIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.REGION)
                val postcodeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.POSTCODE)
                val countryIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.COUNTRY)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val formatted = cursor.getString(fmtIdx)?.trim()?.ifBlank { null } ?: ""
                    val type = if (typeIdx != -1) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
                    val label = if (labelIdx != -1) cursor.getString(labelIdx)?.trim()?.ifBlank { null } else null
                    val street = if (streetIdx != -1) cursor.getString(streetIdx)?.trim()?.ifBlank { null } else null
                    val city = if (cityIdx != -1) cursor.getString(cityIdx)?.trim()?.ifBlank { null } else null
                    val region = if (regionIdx != -1) cursor.getString(regionIdx)?.trim()?.ifBlank { null } else null
                    val postcode = if (postcodeIdx != -1) cursor.getString(postcodeIdx)?.trim()?.ifBlank { null } else null
                    val country = if (countryIdx != -1) cursor.getString(countryIdx)?.trim()?.ifBlank { null } else null
                    addressMap.getOrPut(id) { mutableListOf() }.add(
                        PostalAddressEntry(formatted, type, label, street, city, region, postcode, country)
                    )
                }
            }
        } catch (e: Exception) {}

        // Batch query: Websites
        val websiteMap = mutableMapOf<String, MutableList<WebsiteEntry>>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Website.URL,
                    ContactsContract.CommonDataKinds.Website.TYPE,
                    ContactsContract.CommonDataKinds.Website.LABEL
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val urlIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Website.URL)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Website.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Website.LABEL)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val url = cursor.getString(urlIdx)?.trim()?.ifBlank { null } ?: continue
                    val type = if (typeIdx != -1) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE
                    val label = if (labelIdx != -1) cursor.getString(labelIdx)?.trim()?.ifBlank { null } else null
                    websiteMap.getOrPut(id) { mutableListOf() }.add(WebsiteEntry(url, type, label))
                }
            }
        } catch (e: Exception) {}

        // Batch query: Groups
        val syncedLabelNames = preferenceManager.getSyncedLabelNames()
        val groupIdToName = mutableMapOf<Long, String>()
        try {
            contentResolver.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(
                    ContactsContract.Groups._ID,
                    ContactsContract.Groups.TITLE,
                    ContactsContract.Groups.DELETED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Groups._ID)
                val titleIdx = cursor.getColumnIndex(ContactsContract.Groups.TITLE)
                val deletedIdx = cursor.getColumnIndex(ContactsContract.Groups.DELETED)
                while (cursor.moveToNext()) {
                    val deleted = if (deletedIdx != -1) cursor.getInt(deletedIdx) else 0
                    if (deleted != 0) continue
                    val groupId = cursor.getLong(idIdx)
                    val title = cursor.getString(titleIdx)?.trim() ?: continue
                    if (title.isBlank() || title.startsWith("Hestia:") || title in syncedLabelNames) continue
                    groupIdToName[groupId] = title
                }
            }
        } catch (e: Exception) {}

        val groupsMap = mutableMapOf<String, MutableList<String>>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val groupRowIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID)
                while (cursor.moveToNext()) {
                    val contactId = cursor.getString(idIdx) ?: continue
                    val groupRowId = cursor.getLong(groupRowIdx)
                    val groupName = groupIdToName[groupRowId] ?: continue
                    groupsMap.getOrPut(contactId) { mutableListOf() }.add(groupName)
                }
            }
        } catch (e: Exception) {}

        val finalList = list.map { contact ->
            val nameData = structuredNameMap[contact.id]
            val nickname = nicknameMap[contact.id]
            val rawDisplayName = contact.name.takeIf {
                it.isValidContactName() && it != unknownLabel
            }

            val sanitized = ContactUtils.sanitizeStructuredName(
                prefix = nameData?.prefix ?: contact.prefix,
                givenName = nameData?.givenName ?: contact.givenName,
                middleName = nameData?.middleName ?: contact.middleName,
                familyName = nameData?.familyName ?: contact.familyName,
                suffix = nameData?.suffix ?: contact.suffix,
                fallbackFullName = rawDisplayName
            )

            val resolvedName = when {
                sanitized.fullName.isNotBlank() -> sanitized.fullName
                rawDisplayName != null -> ContactUtils.collapseAdjacentDuplicateTokens(rawDisplayName)
                nickname?.isNotBlank() == true -> nickname
                contact.phoneNumbers.isNotEmpty() -> contact.phoneNumbers.first()
                contact.emails.isNotEmpty() -> contact.emails.first()
                contact.emailEntries.isNotEmpty() -> contact.emailEntries.first().address
                else -> contact.name
            }

            val (splitGiven, splitMiddle, splitFamily) = ContactUtils.splitDisplayName(resolvedName)
            val effectiveGiven = sanitized.givenName ?: splitGiven.ifBlank { null }
            val effectiveMiddle = sanitized.middleName ?: splitMiddle.ifBlank { null }
            val effectiveFamily = sanitized.familyName ?: splitFamily.ifBlank { null }

            contact.copy(
                name = resolvedName,
                prefix = sanitized.prefix,
                givenName = effectiveGiven,
                middleName = effectiveMiddle,
                familyName = effectiveFamily,
                suffix = sanitized.suffix,
                nickname = nickname ?: contact.nickname,
                organizations = orgMap[contact.id] ?: contact.organizations,
                addressEntries = addressMap[contact.id] ?: contact.addressEntries,
                addresses = (addressMap[contact.id] ?: emptyList()).map { it.address },
                websites = websiteMap[contact.id] ?: contact.websites,
                groups = groupsMap[contact.id] ?: emptyList()
            )
        }

        val merged = companionManager?.let { mgr ->
            val existingIds = finalList.map { it.id }.toSet()
            mgr.cleanupOrphanedCompanions(existingIds)
            finalList.map { mgr.mergeWithCompanion(it) }
        } ?: finalList

        val sorted = merged.sortedBy { it.name.lowercase() }
        cachedContactsList = sorted
        return sorted
    }

    private fun resolveLookupKey(lookupKey: String): String? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.Contacts.CONTENT_LOOKUP_URI,
                Uri.encode(lookupKey)
            )
            var resolved: String? = null
            contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) resolved = cursor.getString(0)
            }
            resolved
        } catch (e: Exception) {
            null
        }
    }

    private fun getNumbersForContactId(contactId: String): List<String> {
        val numbers = mutableListOf<String>()
        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.let { numbers.add(it) }
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error reading contacts: ${e.message}", e)
        }
        return numbers
    }

    override fun getContactById(contactId: String): Contact? {
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: return null
        }
        if (isProfileContactId(resolvedId)) return getOwnProfile()
        return readContactData(
            dataUri = ContactsContract.Data.CONTENT_URI,
            selection = "${ContactsContract.Data.CONTACT_ID} = ?",
            selectionArgs = arrayOf(resolvedId),
            accountLookupId = resolvedId
        )
    }

    private fun isProfileContactId(id: String): Boolean =
        id.toLongOrNull()?.let { ContactsContract.isProfileId(it) } == true

    /**
     * Reads one contact from a data view. Shared by normal contacts and the device
     * profile so both parse identically (required for stable profile sync hashes).
     */
    private fun readContactData(
        dataUri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
        accountLookupId: String?
    ): Contact? {
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4,
            ContactsContract.Data.DATA5,
            ContactsContract.Data.DATA6,
            ContactsContract.Data.DATA7,
            ContactsContract.Data.DATA8,
            ContactsContract.Data.DATA9,
            ContactsContract.Data.DATA10,
            ContactsContract.Data.STARRED,
            ContactsContract.Data.CUSTOM_RINGTONE
        )

        var contact: Contact? = null

        try {
            contentResolver.query(
                dataUri,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Data.DISPLAY_NAME_PRIMARY)
                val photoIdx = cursor.getColumnIndex(ContactsContract.Data.PHOTO_URI)
                val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val data2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                val data3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
                val data4Idx = cursor.getColumnIndex(ContactsContract.Data.DATA4)
                val data5Idx = cursor.getColumnIndex(ContactsContract.Data.DATA5)
                val data6Idx = cursor.getColumnIndex(ContactsContract.Data.DATA6)
                val data7Idx = cursor.getColumnIndex(ContactsContract.Data.DATA7)
                val data8Idx = cursor.getColumnIndex(ContactsContract.Data.DATA8)
                val data9Idx = cursor.getColumnIndex(ContactsContract.Data.DATA9)
                val data10Idx = cursor.getColumnIndex(ContactsContract.Data.DATA10)
                val starredIdx = cursor.getColumnIndex(ContactsContract.Data.STARRED)
                val ringtoneIdx = cursor.getColumnIndex(ContactsContract.Data.CUSTOM_RINGTONE)

                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val mimeType = cursor.getString(mimeIdx)
                    val data1 = if (data1Idx != -1) cursor.getString(data1Idx) else null
                    val isStarred = cursor.getInt(starredIdx) == 1
                    val ringtone = cursor.getString(ringtoneIdx)

                    val currentContact = contact ?: run {
                        val (accInfo, linked) = if (accountLookupId != null) {
                            getAccountInfoWithLinked(accountLookupId)
                        } else {
                            Pair(Pair<String?, String?>(null, null), emptyList<AccountEntry>())
                        }
                        Contact(
                            id = id,
                            name = formatName(cursor.getString(nameIdx) ?: unknownLabel),
                            photoUri = cursor.getString(photoIdx),
                            isFavorite = isStarred,
                            customRingtone = ringtone,
                            accountName = accInfo.first,
                            accountType = accInfo.second,
                            linkedAccounts = linked
                        )
                    }

                    contact = when (mimeType) {
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            val prefix = if (data4Idx != -1) cursor.getString(data4Idx)?.trim()?.ifBlank { null } else null
                            val given = cursor.getString(data2Idx)?.trim()?.ifBlank { null }
                            val family = cursor.getString(data3Idx)?.trim()?.ifBlank { null }
                            val middle = if (data5Idx != -1) cursor.getString(data5Idx)?.trim()?.ifBlank { null } else null
                            val suffix = if (data6Idx != -1) cursor.getString(data6Idx)?.trim()?.ifBlank { null } else null
                            val preferNewGiven = currentContact.middleName == null && middle != null && given != null
                            val preferNewFamily = currentContact.middleName == null && middle != null && family != null
                            val sanitized = ContactUtils.sanitizeStructuredName(
                                prefix = currentContact.prefix ?: prefix,
                                givenName = if (preferNewGiven) given else (currentContact.givenName ?: given),
                                middleName = currentContact.middleName ?: middle,
                                familyName = if (preferNewFamily) family else (currentContact.familyName ?: family),
                                suffix = currentContact.suffix ?: suffix,
                                fallbackFullName = currentContact.name.takeIf {
                                    it.isValidContactName() && it != unknownLabel
                                }
                            )
                            currentContact.copy(
                                name = if (sanitized.fullName.isNotBlank()) sanitized.fullName else currentContact.name,
                                prefix = sanitized.prefix,
                                givenName = sanitized.givenName,
                                middleName = sanitized.middleName,
                                familyName = sanitized.familyName,
                                suffix = sanitized.suffix
                            )
                        }
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val entry = PhoneNumberEntry(
                                    number = data1,
                                    type = cursor.getInt(data2Idx),
                                    label = cursor.getString(data3Idx)
                                )
                                val alreadyPresent = currentContact.phones.any { areNumbersEqual(it.number, data1) }
                                currentContact.copy(
                                    phoneNumbers = deduplicateNumbers(currentContact.phoneNumbers + data1),
                                    phones = if (alreadyPresent) currentContact.phones else currentContact.phones + entry
                                )
                            }
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val entry = EmailEntry(
                                    address = data1,
                                    type = cursor.getInt(data2Idx),
                                    label = cursor.getString(data3Idx)
                                )
                                val alreadyPresent = currentContact.emailEntries.any { it.address == data1 }
                                currentContact.copy(
                                    emails = (currentContact.emails + data1).distinct(),
                                    emailEntries = if (alreadyPresent) currentContact.emailEntries else currentContact.emailEntries + entry
                                )
                            }
                        }
                        ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val type = if (data2Idx != -1) cursor.getInt(data2Idx) else ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
                                val label = if (data3Idx != -1) cursor.getString(data3Idx) else null
                                val street = if (data4Idx != -1) cursor.getString(data4Idx) else null
                                val city = if (data7Idx != -1) cursor.getString(data7Idx) else null
                                val region = if (data8Idx != -1) cursor.getString(data8Idx) else null
                                val postcode = if (data9Idx != -1) cursor.getString(data9Idx) else null
                                val country = if (data10Idx != -1) cursor.getString(data10Idx) else null
                                val entry = PostalAddressEntry(
                                    address = data1, type = type, label = label,
                                    street = street, city = city, region = region,
                                    postcode = postcode, country = country
                                )
                                currentContact.copy(
                                    addresses = (currentContact.addresses + data1).distinct(),
                                    addressEntries = (currentContact.addressEntries + entry).distinct()
                                )
                            }
                        }
                        ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                currentContact.copy(nickname = data1)
                            }
                        }
                        ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val event = ContactEvent(type, label, data1)
                                currentContact.copy(events = (currentContact.events + event).distinct())
                            }
                        }
                        ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                // DATA1=company, DATA4=title, DATA5=department (per CommonDataKinds.Organization)
                                val title = if (data4Idx != -1) cursor.getString(data4Idx) else null
                                val department = if (data5Idx != -1) cursor.getString(data5Idx) else null
                                val entry = OrganizationEntry(company = data1, title = title, department = department)
                                currentContact.copy(organizations = (currentContact.organizations + entry).distinct())
                            }
                        }
                        ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val entry = WebsiteEntry(url = data1, type = type, label = label)
                                currentContact.copy(websites = (currentContact.websites + entry).distinct())
                            }
                        }
                        ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                val type = cursor.getInt(data2Idx)
                                val label = cursor.getString(data3Idx)
                                val entry = RelationEntry(name = data1, type = type, label = label)
                                currentContact.copy(relations = (currentContact.relations + entry).distinct())
                            }
                        }
                        ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            if (data1.isNullOrBlank()) currentContact else {
                                currentContact.copy(notes = data1)
                            }
                        }
                        else -> currentContact
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e("ContactsRepository", "Error processing contact: ${e.message}", e)
        }
        val mergedContact = contact?.let { companionManager?.mergeWithCompanion(it) ?: it }
        val finalContact = mergedContact?.let { c ->
            val resolvedName = if (c.name.isSentinelOrBlank() || c.name == unknownLabel) {
                c.emails.firstOrNull() ?: c.phoneNumbers.firstOrNull() ?: c.name
            } else {
                c.name
            }
            c.copy(name = resolvedName)
        }
        return finalContact
    }

    override fun toggleFavorite(contactId: String, isFavorite: Boolean) {
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: contactId
        }
        try {
            val contentValue = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (isFavorite) 1 else 0)
            }
            val updateUri = ContactsContract.Contacts.CONTENT_URI.buildUpon()
                .appendPath(resolvedId)
                .build()
            val rows = contentResolver.update(updateUri, contentValue, null, null)
            if (rows == 0) {
                contentResolver.update(
                    ContactsContract.Contacts.CONTENT_URI,
                    contentValue,
                    "${ContactsContract.Contacts._ID} = ?",
                    arrayOf(resolvedId)
                )
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error toggling favorite for contactId $contactId", e)
        }
    }

    private fun openPhotoStream(uriString: String, uri: Uri): java.io.InputStream? {
        var inputStream: java.io.InputStream? = null
        if (uri.scheme == "file" && uri.path != null) {
            val f = java.io.File(uri.path!!)
            if (f.exists()) inputStream = f.inputStream()
        }
        if (inputStream == null && uriString.contains("contacts")) {
            try {
                inputStream = ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, true)
            } catch (_: Exception) {}
            if (inputStream == null) {
                try {
                    val baseUriStr = if (uriString.endsWith("/photo") || uriString.endsWith("/display_photo")) {
                        uriString.substringBeforeLast("/")
                    } else uriString
                    inputStream = ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, Uri.parse(baseUriStr), true)
                } catch (_: Exception) {}
            }
        }
        if (inputStream == null) {
            try {
                inputStream = context.contentResolver.openInputStream(uri)
            } catch (_: Exception) {}
        }
        return inputStream
    }

    private fun getPhotoBytes(uriString: String, maxSize: Int = 720): ByteArray? {
        return try {
            val uri = if (uriString.startsWith("/")) Uri.fromFile(java.io.File(uriString)) else Uri.parse(uriString)

            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = openPhotoStream(uriString, uri) ?: return null
            boundsStream.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }

            var sampleSize = 1
            if (bounds.outHeight > maxSize || bounds.outWidth > maxSize) {
                val halfHeight = bounds.outHeight / 2
                val halfWidth = bounds.outWidth / 2
                while (halfHeight / sampleSize >= maxSize && halfWidth / sampleSize >= maxSize) {
                    sampleSize *= 2
                }
            }

            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decodeStream = openPhotoStream(uriString, uri) ?: return null
            val bitmap = decodeStream.use { android.graphics.BitmapFactory.decodeStream(it, null, options) } ?: return null

            val width = bitmap.width
            val height = bitmap.height

            val finalBitmap = if (width > maxSize || height > maxSize) {
                val scale = maxSize.toFloat() / Math.max(width, height)
                android.graphics.Bitmap.createScaledBitmap(
                    bitmap,
                    (width * scale).toInt(),
                    (height * scale).toInt(),
                    true
                )
            } else {
                bitmap
            }

            val outputStream = java.io.ByteArrayOutputStream()
            val quality = if (maxSize <= 256) 75 else 85
            finalBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, outputStream)
            val bytes = outputStream.toByteArray()

            if (finalBitmap != bitmap) {
                finalBitmap.recycle()
            }
            bitmap.recycle()

            bytes
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error decoding photo bytes", t)
            null
        }
    }

    fun persistPhotoLocally(photoUri: String?): String? {
        if (photoUri.isNullOrBlank()) return null
        if (photoUri.contains(context.filesDir.absolutePath)) return photoUri
        return try {
            val bytes = getPhotoBytes(photoUri) ?: return photoUri
            val dir = java.io.File(context.filesDir, "private_photos").apply { mkdirs() }
            val file = java.io.File(dir, "photo_${java.util.UUID.randomUUID()}.jpg")
            file.writeBytes(bytes)
            Uri.fromFile(file).toString()
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error persisting photo locally", e)
            photoUri
        }
    }

    private fun getRawContactIds(contactId: String): List<String> {
        val ids = mutableListOf<String>()
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: contactId
        }
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val allRaw = mutableListOf<Pair<String, String?>>()
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIdx) ?: continue
                    val type = if (typeIdx != -1) cursor.getString(typeIdx) else null
                    allRaw.add(id to type)
                }
                val writable = allRaw.filter { !isSyncAdapterAccount(it.second) }
                val targetList = if (writable.isNotEmpty()) writable else allRaw
                ids.addAll(targetList.map { it.first })
            }

            // Fallback 1: Query RawContacts directly by _ID if resolvedId is a raw contact ID
            if (ids.isEmpty() && resolvedId.toLongOrNull() != null) {
                contentResolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_TYPE),
                    "${ContactsContract.RawContacts._ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                    arrayOf(resolvedId),
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                    if (cursor.moveToNext()) {
                        cursor.getString(idIdx)?.let { ids.add(it) }
                    }
                }
            }

            // Fallback 2: Look up RAW_CONTACT_ID via ContactsContract.Data
            if (ids.isEmpty()) {
                contentResolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
                    "${ContactsContract.Data.CONTACT_ID} = ?",
                    arrayOf(resolvedId),
                    null
                )?.use { cursor ->
                    val rawCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                    while (cursor.moveToNext()) {
                        val rawId = cursor.getString(rawCol)
                        if (!rawId.isNullOrBlank() && !ids.contains(rawId)) {
                            ids.add(rawId)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error querying raw contact ids for contactId: $contactId", e)
        }
        return ids
    }

    private fun getAllRawContactIds(contactId: String): List<String> {
        if (contactId.isBlank() || contactId == "0" || contactId == "null") {
            return emptyList()
        }
        val ids = mutableSetOf<String>()
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: contactId
        }
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                while (cursor.moveToNext()) {
                    cursor.getString(idIdx)?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
                }
            }
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
                "${ContactsContract.Data.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val rawCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                while (cursor.moveToNext()) {
                    cursor.getString(rawCol)?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
                }
            }
            if (ids.isEmpty() && resolvedId.toLongOrNull() != null) {
                contentResolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts._ID),
                    "${ContactsContract.RawContacts._ID} = ?",
                    arrayOf(resolvedId),
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                    if (cursor.moveToNext()) {
                        cursor.getString(idIdx)?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error getting all raw contact ids for $contactId", e)
        }
        return ids.toList()
    }

    private fun getRawContactId(contactId: String): String? {
        return getRawContactIds(contactId).firstOrNull()
    }

    private fun getAccountInfoWithLinked(contactId: String): Pair<Pair<String?, String?>, List<AccountEntry>> {
        val entries = mutableListOf<AccountEntry>()
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val typeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
                    val type = if (typeIdx != -1) cursor.getString(typeIdx) else null
                    val entry = AccountEntry(name, type)
                    if (entries.none { it.name == name && it.type == type }) {
                        entries.add(entry)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error picking account: ${e.message}", e)
        }
        val primary = pickPrimaryAccount(entries, getAvailableAccounts())
        return Pair(primary, entries)
    }

    private fun getAccountInfo(contactId: String): Pair<String?, String?> {
        return getAccountInfoWithLinked(contactId).first
    }

    override fun saveContact(contact: Contact): Boolean {
        return saveContactWithResult(contact).first
    }

    override fun saveContactWithResult(contact: Contact): Pair<Boolean, String?> {
        // Profile lives in a separate provider DB — normal raw contact lookup would miss it
        // and insert a duplicate regular contact instead.
        if (isProfileContactId(contact.id)) return Pair(saveOwnProfile(contact), contact.id)
        val isSim = contact.accountType?.contains("sim", ignoreCase = true) == true
        val ops = ArrayList<ContentProviderOperation>()
        val connectorProfile = net.meekorah.hestia.data.shadow.ConnectorRegistry.getProfile(contact.accountType)
        val syncMaxSize = connectorProfile.photoMaxSize.takeIf { it > 0 }
        val fullResBytes = if (isSim) null else contact.photoUri?.let { getPhotoBytes(it, 1280) }
        val photoBytes = if (syncMaxSize != null && fullResBytes != null) {
            contact.photoUri?.let { getPhotoBytes(it, syncMaxSize) }
        } else {
            fullResBytes
        }

        val rawPhones = if (contact.phones.isNotEmpty()) {
            contact.phones
        } else {
            contact.phoneNumbers.map { PhoneNumberEntry(it) }
        }
        val normalizeEnabled = preferenceManager.isPhoneNormalizationEnabled()
        val effectivePhones = if (normalizeEnabled) {
            val contactCountry = countryFromAddresses(contact.addressEntries)
                ?: countryFromNumbers(rawPhones.map { it.number })
            rawPhones.map { it.copy(number = normalizeToE164(it.number, context, contactCountry)) }
        } else {
            rawPhones
        }
        val effectiveEmails = if (isSim) emptyList() else {
            if (contact.emailEntries.isNotEmpty()) {
                contact.emailEntries
            } else {
                contact.emails.map { EmailEntry(it) }
            }
        }
        val effectiveAddresses = if (isSim) emptyList() else contact.addresses
        val effectiveAddressEntries = if (isSim) emptyList() else contact.addressEntries.filter { it.address.isNotBlank() }
        val effectiveEvents = if (isSim) emptyList() else contact.events.filter { it.date.isNotBlank() }
        val effectiveOrganizations = if (isSim) emptyList() else contact.organizations.filter { it.company.isNotBlank() }
        val effectiveWebsites = if (isSim) emptyList() else contact.websites.filter { it.url.isNotBlank() }
        val effectiveRelations = if (isSim) emptyList() else contact.relations.filter { it.name.isNotBlank() }

        val sanitizedToSave = ContactUtils.sanitizeStructuredName(
            prefix = contact.prefix,
            givenName = contact.givenName,
            middleName = contact.middleName,
            familyName = contact.familyName,
            suffix = contact.suffix,
            fallbackFullName = contact.name.takeIf { it.isValidContactName() && it != unknownLabel }
        )
        val effectiveName = if (sanitizedToSave.fullName.isNotBlank()) {
            sanitizedToSave.fullName
        } else if (contact.name.isValidContactName() && contact.name != unknownLabel) {
            ContactUtils.collapseAdjacentDuplicateTokens(contact.name)
        } else {
            effectiveEmails.firstOrNull()?.address ?: effectivePhones.firstOrNull()?.number ?: contact.name
        }
        val effectiveGivenName = if (!sanitizedToSave.givenName.isNullOrBlank()) {
            sanitizedToSave.givenName
        } else if (sanitizedToSave.familyName.isNullOrBlank() && sanitizedToSave.middleName.isNullOrBlank()) {
            effectiveName
        } else {
            null
        }

        val resolvedContactId = if (contact.id.isBlank() || contact.id == "0" || contact.id == "null") {
            null
        } else if (contact.id.toLongOrNull() != null) {
            contact.id
        } else {
            resolveLookupKey(contact.id)
        }

        val existingRawContactIds = resolvedContactId?.let { getRawContactIds(it) } ?: emptyList()
        val existingAcc = if (resolvedContactId != null && existingRawContactIds.isNotEmpty()) {
            getAccountInfo(resolvedContactId)
        } else Pair(null, null)
        val accountChanged = resolvedContactId != null && existingRawContactIds.isNotEmpty() &&
            (existingAcc.first != contact.accountName || existingAcc.second != contact.accountType)
        val oldRawIdsOnAccountChange = if (accountChanged) {
            getAllRawContactIds(resolvedContactId!!)
        } else emptyList()

        val isNewInsert = resolvedContactId == null || existingRawContactIds.isEmpty() || accountChanged

        if (isNewInsert) {
            // New contact or fallback creation of raw contact
            val rawContactIndex = ops.size
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, contact.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, contact.accountName)
                    .build()
            )

            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, effectiveName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.PREFIX, sanitizedToSave.prefix)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, effectiveGivenName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, sanitizedToSave.middleName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, sanitizedToSave.familyName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.SUFFIX, sanitizedToSave.suffix)
                    .build()
            )

            if (photoBytes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }

            if (!isSim && contact.nickname != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Nickname.NAME, contact.nickname)
                        .withValue(ContactsContract.CommonDataKinds.Nickname.TYPE, ContactsContract.CommonDataKinds.Nickname.TYPE_DEFAULT)
                        .build()
                )
            }

            if (!isSim && contact.notes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, contact.notes)
                        .build()
                )
            }

            effectivePhones.forEach { entry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, entry.number)
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, entry.type)
                        .withValue(ContactsContract.CommonDataKinds.Phone.LABEL, entry.label)
                        .build()
                )
            }

            effectiveEmails.forEach { entry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, entry.address)
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, entry.type)
                        .withValue(ContactsContract.CommonDataKinds.Email.LABEL, entry.label)
                        .build()
                )
            }

            val addressesToWrite = if (effectiveAddressEntries.isNotEmpty()) {
                effectiveAddressEntries
            } else {
                effectiveAddresses.map { PostalAddressEntry(address = it) }
            }
            addressesToWrite.forEach { addressEntry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, addressEntry.address)
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, addressEntry.type)
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.LABEL, addressEntry.label)
                        .build()
                )
            }

            effectiveEvents.forEach { event ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Event.START_DATE, event.date)
                        .withValue(ContactsContract.CommonDataKinds.Event.TYPE, event.type)
                        .withValue(ContactsContract.CommonDataKinds.Event.LABEL, event.label)
                        .build()
                )
            }

            effectiveOrganizations.forEach { org ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, org.company)
                        .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, org.title)
                        .withValue(ContactsContract.CommonDataKinds.Organization.DEPARTMENT, org.department)
                        .withValue(ContactsContract.CommonDataKinds.Organization.TYPE, ContactsContract.CommonDataKinds.Organization.TYPE_WORK)
                        .build()
                )
            }

            effectiveWebsites.forEach { website ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Website.URL, website.url)
                        .withValue(ContactsContract.CommonDataKinds.Website.TYPE, website.type)
                        .withValue(ContactsContract.CommonDataKinds.Website.LABEL, website.label)
                        .build()
                )
            }

            effectiveRelations.forEach { relation ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Relation.NAME, relation.name)
                        .withValue(ContactsContract.CommonDataKinds.Relation.TYPE, relation.type)
                        .withValue(ContactsContract.CommonDataKinds.Relation.LABEL, relation.label)
                        .build()
                )
            }
        } else {
            // Update existing contact targeting primary raw contact
            val primaryRawContactId = existingRawContactIds.firstOrNull()?.takeIf { it.isNotBlank() && it != "0" && it != "null" }
            if (primaryRawContactId == null) {
                android.util.Log.e("ContactsRepo", "Cannot update contact: primaryRawContactId is invalid for contact ID: " + contact.id)
                return Pair(false, null)
            }

            val validRawIds = existingRawContactIds.filter { it.isNotBlank() && it != "0" && it != "null" }
            for (rawId in validRawIds) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(rawId, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                        )
                        .build()
                )
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, effectiveName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.PREFIX, sanitizedToSave.prefix)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, effectiveGivenName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, sanitizedToSave.middleName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, sanitizedToSave.familyName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.SUFFIX, sanitizedToSave.suffix)
                        .build()
                )
            }

            if (contact.photoUri == null) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        )
                        .build()
                )
            } else if (photoBytes != null) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        )
                        .build()
                )
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            if (contact.nickname != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Nickname.NAME, contact.nickname)
                        .withValue(ContactsContract.CommonDataKinds.Nickname.TYPE, ContactsContract.CommonDataKinds.Nickname.TYPE_DEFAULT)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            if (contact.notes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, contact.notes)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectivePhones.forEach { entry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, entry.number)
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, entry.type)
                        .withValue(ContactsContract.CommonDataKinds.Phone.LABEL, entry.label)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectiveEmails.forEach { entry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, entry.address)
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, entry.type)
                        .withValue(ContactsContract.CommonDataKinds.Email.LABEL, entry.label)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            val addressesToUpdate = if (effectiveAddressEntries.isNotEmpty()) {
                effectiveAddressEntries
            } else {
                effectiveAddresses.map { PostalAddressEntry(address = it) }
            }
            addressesToUpdate.forEach { addressEntry ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, addressEntry.address)
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, addressEntry.type)
                        .withValue(ContactsContract.CommonDataKinds.StructuredPostal.LABEL, addressEntry.label)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectiveEvents.forEach { event ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Event.START_DATE, event.date)
                        .withValue(ContactsContract.CommonDataKinds.Event.TYPE, event.type)
                        .withValue(ContactsContract.CommonDataKinds.Event.LABEL, event.label)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectiveOrganizations.forEach { org ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, org.company)
                        .withValue(ContactsContract.CommonDataKinds.Organization.TITLE, org.title)
                        .withValue(ContactsContract.CommonDataKinds.Organization.DEPARTMENT, org.department)
                        .withValue(ContactsContract.CommonDataKinds.Organization.TYPE, ContactsContract.CommonDataKinds.Organization.TYPE_WORK)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectiveWebsites.forEach { website ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Website.URL, website.url)
                        .withValue(ContactsContract.CommonDataKinds.Website.TYPE, website.type)
                        .withValue(ContactsContract.CommonDataKinds.Website.LABEL, website.label)
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(primaryRawContactId, ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE)
                    )
                    .build()
            )
            effectiveRelations.forEach { relation ->
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primaryRawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Relation.NAME, relation.name)
                        .withValue(ContactsContract.CommonDataKinds.Relation.TYPE, relation.type)
                        .withValue(ContactsContract.CommonDataKinds.Relation.LABEL, relation.label)
                        .build()
                )
            }
        }

        var createdContactId: String? = null
        val success = try {
            val results = contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            if (isNewInsert) {
                val newRawUri = results.getOrNull(0)?.uri
                if (newRawUri != null) {
                    val rawId = try { ContentUris.parseId(newRawUri) } catch (e: Exception) { null }
                    if (rawId != null) {
                        for (i in 0..5) {
                            try {
                                contentResolver.query(
                                    ContactsContract.RawContacts.CONTENT_URI,
                                    arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                                    "${ContactsContract.RawContacts._ID} = ?",
                                    arrayOf(rawId.toString()),
                                    null
                                )?.use { cursor ->
                                    if (cursor.moveToFirst()) {
                                        val idx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                                        if (idx != -1) {
                                            val cid = cursor.getString(idx)
                                            if (!cid.isNullOrBlank()) {
                                                createdContactId = cid
                                            }
                                        }
                                    }
                                }
                            } catch (e: Exception) {}
                            if (createdContactId != null) break
                            Thread.sleep(40)
                        }
                        if (createdContactId == null) {
                            createdContactId = rawId.toString()
                        }
                    }
                }
            } else {
                createdContactId = resolvedContactId
            }
            true
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error applying batch operations for contact save", e)
            false
        }

        if (success) {
            if (accountChanged && oldRawIdsOnAccountChange.isNotEmpty()) {
                for (rawId in oldRawIdsOnAccountChange) {
                    try {
                        val rawUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId.toLong())
                        contentResolver.delete(rawUri, null, null)
                        contentResolver.delete(
                            ContactsContract.Data.CONTENT_URI,
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                            arrayOf(rawId)
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("ContactsRepo", "Error deleting old raw contact $rawId on account change", e)
                    }
                }
            }
            val targetId = createdContactId ?: contact.id
            if (fullResBytes != null && syncMaxSize != null) {
                try {
                    companionManager?.let { mgr ->
                        mgr.ensureCompanion(targetId, contact)
                        mgr.saveCompanionPhoto(targetId, fullResBytes)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ContactsRepo", "Error saving companion photo for $targetId", e)
                }
            } else if (contact.photoUri == null) {
                try {
                    companionManager?.removeCompanionPhoto(targetId)
                } catch (_: Exception) {}
            }
            if (contact.isFavorite || !isNewInsert) {
                try { toggleFavorite(targetId, contact.isFavorite) } catch (e: Exception) {}
            }
            if (!contact.customRingtone.isNullOrBlank()) {
                try { setCustomRingtone(targetId, contact.customRingtone) } catch (e: Exception) {}
            }
            val currentFavNum = contactPrefsManager?.getPreferredPhone(targetId)
            if (currentFavNum != null) {
                val stillExists = effectivePhones.any { areNumbersEqual(it.number, currentFavNum) }
                if (!stillExists) {
                    val newPrimary = effectivePhones.firstOrNull()?.number
                    if (newPrimary != null) {
                        contactPrefsManager?.setPreferredPhone(targetId, newPrimary)
                    } else {
                        contactPrefsManager?.setPreferredPhone(targetId, null)
                    }
                }
            }
        }
        return Pair(success, createdContactId)
    }

    private fun deleteContactInternal(contactId: String, clearBackground: Boolean) {
        if (contactId.isBlank() || contactId == "0" || contactId == "null") {
            android.util.Log.w("ContactsRepo", "Aborted deleteContactInternal: invalid contactId '$contactId'")
            return
        }
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId)
        }

        if (resolvedId.isNullOrBlank() || resolvedId == "0" || resolvedId == "null") {
            android.util.Log.w("ContactsRepo", "Aborted deleteContactInternal: cannot safely resolve ID for '$contactId'")
            return
        }

        // 1. Delete all raw contacts associated with this contact by CONTACT_ID
        try {
            contentResolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(resolvedId)
            )
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error deleting raw contacts by CONTACT_ID $resolvedId", t)
        }

        // 2. Query any explicit raw contact IDs and delete each
        try {
            val rawIds = getRawContactIds(contactId).toMutableSet()
            if (resolvedId != contactId) {
                rawIds.addAll(getRawContactIds(resolvedId))
            }
            for (rawId in rawIds) {
                if (rawId.isNotBlank() && rawId != "0" && rawId != "null") {
                    try {
                        val rawUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId.toLong())
                        contentResolver.delete(rawUri, null, null)
                    } catch (e: Exception) {
                        android.util.Log.e("ContactsRepo", "Error deleting raw contact uri $rawId", e)
                    }
                }
            }
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error querying and deleting raw contacts for: $contactId", t)
        }

        // 3. In case resolvedId is directly a raw contact _ID
        try {
            contentResolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts._ID} = ?",
                arrayOf(resolvedId)
            )
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error deleting raw contact by _ID: $resolvedId", t)
        }

        // 4. Delete Data rows linked to this contact
        try {
            contentResolver.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.CONTACT_ID} = ? OR ${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                arrayOf(resolvedId, resolvedId)
            )
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error deleting data rows for: $resolvedId", t)
        }

        // 5. Delete aggregate contact URI
        try {
            if (resolvedId.toLongOrNull() != null) {
                val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, resolvedId.toLong())
                contentResolver.delete(uri, null, null)
            }
        } catch (t: Throwable) {
            android.util.Log.e("ContactsRepo", "Error deleting contact uri $resolvedId", t)
        }

        // 6. Delete via lookup URI (only if contactId is a valid non-numeric string and not empty/blank)
        try {
            if (contactId.isNotBlank() && contactId != "0" && contactId != "null" && contactId.toLongOrNull() == null) {
                val lookupUri = Uri.withAppendedPath(
                    ContactsContract.Contacts.CONTENT_LOOKUP_URI,
                    Uri.encode(contactId)
                )
                contentResolver.delete(lookupUri, null, null)
            }
        } catch (t: Throwable) {
            // Ignore
        }
    }

    override fun deleteContact(contactId: String) {
        deleteContactInternal(contactId, true)
    }

    override fun deleteContacts(contactIds: List<String>) {
        val validIds = contactIds.filter { it.isNotBlank() && it != "0" && it != "null" }
        if (validIds.isEmpty()) return
        validIds.chunked(50).forEach { chunk ->
            val ops = ArrayList<ContentProviderOperation>()
            chunk.forEach { id ->
                val resolvedId = if (id.toLongOrNull() != null) id else resolveLookupKey(id)
                if (resolvedId.isNullOrBlank() || resolvedId == "0" || resolvedId == "null") {
                    return@forEach
                }

                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.RawContacts.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.RawContacts.CONTACT_ID} = ? OR ${ContactsContract.RawContacts._ID} = ?",
                            arrayOf(resolvedId, resolvedId)
                        )
                        .build()
                )
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.CONTACT_ID} = ? OR ${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                            arrayOf(resolvedId, resolvedId)
                        )
                        .build()
                )
                if (resolvedId.toLongOrNull() != null) {
                    val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, resolvedId.toLong())
                    ops.add(ContentProviderOperation.newDelete(uri).build())
                }
            }
            if (ops.isNotEmpty()) {
                try {
                    contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                } catch (t: Throwable) {
                    android.util.Log.e("ContactsRepo", "Error batch deleting contacts with applyBatch, fallback to single delete", t)
                    chunk.forEach { id ->
                        deleteContactInternal(id, clearBackground = false)
                    }
                }
            }
        }
    }

    override fun moveContacts(contactIds: List<String>, accountName: String?, accountType: String?) {
        contactIds.forEach { id ->
            try {
                val contact = getContactById(id) ?: return@forEach
                if (contact.accountName == accountName && contact.accountType == accountType) {
                    return@forEach
                }

                val oldRawContactIds = getAllRawContactIds(id)
                val targetContact = contact.copy(
                    id = "",
                    accountName = accountName,
                    accountType = accountType
                )
                val (saved, newContactId) = saveContactWithResult(targetContact)
                if (saved) {
                    for (rawId in oldRawContactIds) {
                        try {
                            val rawUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId.toLong())
                            contentResolver.delete(rawUri, null, null)
                            contentResolver.delete(
                                ContactsContract.Data.CONTENT_URI,
                                "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                                arrayOf(rawId)
                            )
                        } catch (e: Exception) {
                            android.util.Log.e("ContactsRepo", "Error deleting old raw contact $rawId during move", e)
                        }
                    }
                } else {
                    android.util.Log.e("ContactsRepo", "Failed to save moved contact: ${contact.name} (id: $id) to $accountName/$accountType")
                }
            } catch (t: Throwable) {
                android.util.Log.e("ContactsRepo", "Error moving contact $id", t)
            }
        }
    }

    override fun getAvailableAccounts(): List<Account> {
        return try {
            val allAccounts = AccountManager.get(context).accounts.toList()
            val syncAdapters = ContentResolver.getSyncAdapterTypes()
            val contactAccountTypes = syncAdapters
                .filter { it.authority == ContactsContract.AUTHORITY }
                .map { it.accountType }
                .toSet()

            val existingAccountKeys = mutableSetOf<String>()
            try {
                contentResolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                    val typeCol = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                    while (cursor.moveToNext()) {
                        val name = if (nameCol != -1) cursor.getString(nameCol) else null
                        val type = if (typeCol != -1) cursor.getString(typeCol) else null
                        if (!name.isNullOrBlank() && !type.isNullOrBlank()) {
                            existingAccountKeys.add("$name|$type")
                        }
                    }
                }
            } catch (e: Exception) {
            }

            val filtered = allAccounts.filter { account ->
                if (ContactUtils.isShadowAccount(account.type)) return@filter false
                val isSyncable = try { ContentResolver.getIsSyncable(account, ContactsContract.AUTHORITY) > 0 } catch (e: Exception) { false }
                val matchesType = account.type in contactAccountTypes
                val hasRawContacts = existingAccountKeys.contains("${account.name}|${account.type}")
                (matchesType && isSyncable) || hasRawContacts
            }

            if (filtered.isNotEmpty()) filtered else allAccounts
        } catch (e: SecurityException) {
            Log.e("ContactsRepository", "Error filtering accounts: ${e.message}", e)
            emptyList()
        }
    }

    override fun getContactByNumber(number: String): Contact? {
        val projection = arrayOf(
            ContactsContract.PhoneLookup.CONTACT_ID,
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_URI,
            ContactsContract.PhoneLookup.STARRED,
            ContactsContract.PhoneLookup.CUSTOM_RINGTONE
        )

        fun queryPhoneLookup(queryNum: String): Contact? {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(queryNum))
            try {
                contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CONTACT_ID)
                        val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                        val photoIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.PHOTO_URI)
                        val starredIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.STARRED)
                        val ringtoneIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CUSTOM_RINGTONE)

                        val id = if (idIdx != -1) cursor.getString(idIdx).orEmpty() else ""
                        if (id.isNotBlank()) {
                            getContactById(id)?.let { return it }
                        }
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) else unknownLabel
                        val photoUri = if (photoIdx != -1) cursor.getString(photoIdx) else null
                        val starred = if (starredIdx != -1) cursor.getInt(starredIdx) == 1 else false
                        val ringtone = if (ringtoneIdx != -1) cursor.getString(ringtoneIdx) else null

                        val numbers = if (id.isNotBlank()) {
                            deduplicateNumbers(listOf(number) + getNumbersForContactId(id))
                        } else {
                            listOf(number)
                        }

                        val (accInfo, linked) = if (id.isNotBlank()) getAccountInfoWithLinked(id) else Pair(Pair(null, null), emptyList())
                        val formatted = ContactUtils.collapseAdjacentDuplicateTokens(formatName(name ?: unknownLabel))
                        val (sg, sm, sf) = if (formatted.isValidContactName() && formatted != unknownLabel) {
                            ContactUtils.splitDisplayName(formatted)
                        } else {
                            Triple("", "", "")
                        }
                        return Contact(
                            id = id,
                            name = formatted,
                            givenName = sg.ifBlank { null },
                            middleName = sm.ifBlank { null },
                            familyName = sf.ifBlank { null },
                            photoUri = photoUri,
                            isFavorite = starred,
                            phoneNumbers = numbers,
                            customRingtone = ringtone,
                            accountName = accInfo.first,
                            accountType = accInfo.second,
                            linkedAccounts = linked
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("ContactsRepository", "Error: ${e.message}", e)
            }
            return null
        }

        // 1. Try PhoneLookup with exact number
        queryPhoneLookup(number)?.let { return it }

        // 2. Try normalized number if different
        val normalized = normalizePhoneNumber(number)
        if (normalized.isNotBlank() && normalized != number) {
            queryPhoneLookup(normalized)?.let { return it }
        }

        // 3. Try standard formatted number
        val formatted = formatPhoneNumber(number, context)
        if (formatted.isNotBlank() && formatted != number && formatted != normalized) {
            queryPhoneLookup(formatted)?.let { return it }
        }

        // 4. Fallback: Search all contacts (including accounts and local) using areNumbersEqual
        try {
            val allContacts = getContacts()
            allContacts.firstOrNull { c -> c.phoneNumbers.any { areNumbersEqual(it, number) } }?.let { matched ->
                return getContactById(matched.id) ?: matched
            }
        } catch (_: Exception) {}

        return null
    }

    override fun findDuplicates(): List<List<Contact>> {
        val allContacts = getContacts()
        return ContactUtils.findContactDuplicates(allContacts, unknownLabel)
    }

    override fun mergeContacts(targetContactId: String, sourceContactIds: List<String>) {
        val targetContact = getContactById(targetContactId) ?: return
        val targetResolvedId = if (targetContactId.toLongOrNull() != null) targetContactId else (resolveLookupKey(targetContactId) ?: targetContactId)

        val ownProfileIds = getOwnProfileContactIds()
        val involvedIds = setOf(targetContactId) + sourceContactIds
        val hadOwnProfileTag = involvedIds.any { it in ownProfileIds }

        val sources = sourceContactIds
            .filter { it != targetContactId }
            .mapNotNull { srcId ->
                val srcResolvedId = if (srcId.toLongOrNull() != null) srcId else (resolveLookupKey(srcId) ?: srcId)
                if (srcResolvedId == targetResolvedId) null else getContactById(srcId)
            }
        if (sources.isEmpty()) return

        val mergedNumbers = targetContact.phoneNumbers.toMutableList()
        val mergedPhones = targetContact.phones.toMutableList()
        sources.forEach { source ->
            source.phoneNumbers.forEach { num ->
                if (mergedNumbers.none { areNumbersEqual(it, num) }) {
                    mergedNumbers.add(num)
                }
            }
            source.phones.forEach { entry ->
                if (mergedPhones.none { areNumbersEqual(it.number, entry.number) }) {
                    mergedPhones.add(entry)
                }
            }
        }

        val mergedEmails = targetContact.emails.toMutableList()
        val mergedEmailEntries = targetContact.emailEntries.toMutableList()
        sources.forEach { source ->
            source.emails.forEach { email ->
                if (mergedEmails.none { it.equals(email, ignoreCase = true) }) {
                    mergedEmails.add(email)
                }
            }
            source.emailEntries.forEach { entry ->
                if (mergedEmailEntries.none { it.address.equals(entry.address, ignoreCase = true) }) {
                    mergedEmailEntries.add(entry)
                }
            }
        }

        val mergedAddresses = targetContact.addresses.toMutableList()
        sources.forEach { source ->
            source.addresses.forEach { addr ->
                if (mergedAddresses.none { it.equals(addr, ignoreCase = true) }) {
                    mergedAddresses.add(addr)
                }
            }
        }

        val mergedEvents = (targetContact.events + sources.flatMap { it.events }).distinct()
        val mergedOrganizations = (targetContact.organizations + sources.flatMap { it.organizations }).distinct()
        val mergedWebsites = (targetContact.websites + sources.flatMap { it.websites }).distinct()
        val mergedRelations = (targetContact.relations + sources.flatMap { it.relations }).distinct()
        val mergedAddressEntries = (targetContact.addressEntries + sources.flatMap { it.addressEntries }).distinct()

        val notesList = mutableListOf<String>()
        if (!targetContact.notes.isNullOrBlank()) notesList.add(targetContact.notes)
        sources.forEach { source ->
            if (!source.notes.isNullOrBlank() && !notesList.contains(source.notes)) {
                notesList.add(source.notes)
            }
        }
        val mergedNotes = if (notesList.isNotEmpty()) notesList.joinToString("\n---\n") else null

        val rawMergedPhoto = targetContact.photoUri ?: sources.firstNotNullOfOrNull { it.photoUri }
        val mergedPhoto = rawMergedPhoto
        val isFav = targetContact.isFavorite || sources.any { it.isFavorite }
        val mergedNickname = targetContact.nickname?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.nickname?.takeIf { n -> n.isNotBlank() } }
        val mergedRingtone = targetContact.customRingtone?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.customRingtone?.takeIf { r -> r.isNotBlank() } }

        val updatedTarget = targetContact.copy(
            prefix = targetContact.prefix?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.prefix?.takeIf { s -> s.isNotBlank() } },
            givenName = targetContact.givenName?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.givenName?.takeIf { s -> s.isNotBlank() } },
            middleName = targetContact.middleName?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.middleName?.takeIf { s -> s.isNotBlank() } },
            familyName = targetContact.familyName?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.familyName?.takeIf { s -> s.isNotBlank() } },
            suffix = targetContact.suffix?.takeIf { it.isNotBlank() } ?: sources.firstNotNullOfOrNull { it.suffix?.takeIf { s -> s.isNotBlank() } },
            nickname = mergedNickname,
            phoneNumbers = mergedNumbers,
            phones = mergedPhones,
            emails = mergedEmails,
            emailEntries = mergedEmailEntries,
            addresses = mergedAddresses,
            addressEntries = mergedAddressEntries,
            events = mergedEvents,
            organizations = mergedOrganizations,
            websites = mergedWebsites,
            relations = mergedRelations,
            notes = mergedNotes,
            photoUri = mergedPhoto,
            isFavorite = isFav,
            customRingtone = mergedRingtone
        )

        val saved = saveContact(updatedTarget)
        if (!saved) {
            android.util.Log.e("ContactsRepo", "Failed to save updated target during merge: $targetContactId")
            return
        }

        // Target raw contact IDs must never be deleted
        val targetRawIds = getAllRawContactIds(targetContactId).toSet()

        sources.forEach { source ->
            val sourceRawIds = getAllRawContactIds(source.id).filter { it !in targetRawIds }
            for (rawId in sourceRawIds) {
                try {
                    val rawUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId.toLong())
                    contentResolver.delete(rawUri, null, null)
                    contentResolver.delete(
                        ContactsContract.Data.CONTENT_URI,
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                        arrayOf(rawId)
                    )
                } catch (e: Exception) {
                    android.util.Log.e("ContactsRepo", "Error deleting source raw contact $rawId during merge", e)
                }
            }
        }

        if (hadOwnProfileTag && targetResolvedId !in getOwnProfileContactIds()) {
            restoreOwnProfileTag(targetResolvedId)
        }
    }

    private fun restoreOwnProfileTag(contactId: String) {
        try {
            val cr = context.contentResolver
            val groups = mutableListOf<Pair<Long, Pair<String, String>>>()
            cr.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.ACCOUNT_NAME, ContactsContract.Groups.ACCOUNT_TYPE),
                "${ContactsContract.Groups.TITLE} = ? AND ${ContactsContract.Groups.DELETED} = 0",
                arrayOf("own_profile"),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Groups._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_NAME)
                val typeIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_TYPE)
                while (cursor.moveToNext()) {
                    groups.add(cursor.getLong(idIdx) to (cursor.getString(nameIdx) to cursor.getString(typeIdx)))
                }
            }
            for ((groupId, account) in groups) {
                val rawId = findRawContactForAccount(contactId, account.first, account.second)
                if (rawId != null) {
                    val values = ContentValues().apply {
                        put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                        put(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, groupId)
                    }
                    cr.insert(ContactsContract.Data.CONTENT_URI, values)
                }
            }
            if (groups.isEmpty()) {
                val existingGroupIds = getContactGroupIds(contactId)
                if (existingGroupIds.isEmpty()) {
                    val notes = getContactById(contactId)?.notes
                    if (notes == null || !notes.contains("[own_profile]")) {
                        val rawIds = getAllRawContactIds(contactId)
                        val rawId = rawIds.firstOrNull() ?: return
                        val existing = getContactById(contactId) ?: return
                        val newNotes = listOfNotNull(existing.notes, "[own_profile]").joinToString(" ")
                        val values = ContentValues().apply {
                            put(ContactsContract.Data.DATA1, newNotes)
                        }
                        cr.update(
                            ContactsContract.Data.CONTENT_URI,
                            values,
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                            arrayOf(rawId, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        )
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error restoring own_profile tag for $contactId", e)
        }
    }

    override fun setCustomRingtone(contactId: String, ringtoneUri: String?) {
        val resolvedId = if (contactId.toLongOrNull() != null) {
            contactId
        } else {
            resolveLookupKey(contactId) ?: contactId
        }
        try {
            val contentValue = ContentValues().apply {
                put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri)
            }
            val updateUri = ContactsContract.Contacts.CONTENT_URI.buildUpon()
                .appendPath(resolvedId)
                .build()
            contentResolver.update(updateUri, contentValue, null, null)
        } catch (e: Exception) {
            android.util.Log.e("ContactsRepo", "Error setting custom ringtone for $contactId", e)
        }
    }

    override fun formatAllPhoneNumbers(onProgress: ((current: Int, total: Int) -> Unit)?) {
        val allContacts = getContacts()
        val ops = ArrayList<ContentProviderOperation>()
        val total = allContacts.size

        allContacts.forEachIndexed { index, contact ->
            onProgress?.invoke(index + 1, total)
            val updatedNumbers = contact.phoneNumbers.map { it.replace(" ", "") }
            if (updatedNumbers != contact.phoneNumbers) {
                val resolvedId = if (contact.id.toLongOrNull() != null) contact.id else (resolveLookupKey(contact.id) ?: contact.id)
                contact.phoneNumbers.forEachIndexed { i, oldNum ->
                    val newNum = updatedNumbers[i]
                    if (newNum != oldNum) {
                        ops.add(ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                            .withSelection(
                                "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Phone.NUMBER}=?",
                                arrayOf(resolvedId, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, oldNum)
                            )
                            .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, newNum)
                            .build())
                    }
                }
            }
        }

        try {
            if (ops.isNotEmpty()) {
                ops.chunked(400).forEach { chunk ->
                    contentResolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(chunk))
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error: ${e.message}", e)
        }
    }

    override fun saveNormalizedNumbers(contactId: String, oldToNew: Map<String, String>) {
        if (oldToNew.isEmpty()) return
        val resolvedId = if (contactId.toLongOrNull() != null) contactId else (resolveLookupKey(contactId) ?: contactId)
        val ops = ArrayList<ContentProviderOperation>()
        for ((oldNum, newNum) in oldToNew) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Phone.NUMBER}=?",
                        arrayOf(resolvedId, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, oldNum)
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, newNum)
                    .build()
            )
        }
        try {
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error saving normalized numbers: ${e.message}", e)
        }
    }

    override fun getTrashedContacts(): List<ShadowContact> {
        pruneOldTrash()
        return try {
            shadowContactsManager.queryShadowContacts(TRASH_TAG)
        } catch (e: Exception) {
            emptyList()
        }
    }

    override fun trashContact(contact: Contact): Boolean {
        return try {
            val safePhoto = persistPhotoLocally(contact.photoUri)
            val metadata = mapOf(
                "original_id" to contact.id,
                "trashed_at" to System.currentTimeMillis().toString(),
                "source_app" to "hestia"
            )
            shadowContactsManager.addToShadow(contact.copy(photoUri = safePhoto), TRASH_TAG, metadata, claimant = "net.meekorah.hestia") != null
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error trashing contact: ${e.message}", e)
            false
        }
    }

    override fun restoreTrashedContact(rawContactId: Long): Boolean {
        val shadowContact = shadowContactsManager.queryShadowContacts(TRASH_TAG)
            .find { it.rawContactId == rawContactId } ?: return false
        val saved = saveContact(shadowContact.contact.copy(id = "0"))
        if (saved) {
            shadowContactsManager.removeFromShadow(rawContactId)
        }
        return saved
    }

    override fun permanentlyDeleteTrashedContact(rawContactId: Long) {
        shadowContactsManager.removeFromShadow(rawContactId)
    }

    override fun emptyTrash() {
        try {
            val trashed = shadowContactsManager.queryShadowContacts(TRASH_TAG)
            for (sc in trashed) {
                shadowContactsManager.removeFromShadow(sc.rawContactId)
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error emptying trash: ${e.message}", e)
        }
    }

    override fun pruneOldTrash() {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000L)
        try {
            val trashed = shadowContactsManager.queryShadowContacts(TRASH_TAG)
            for (sc in trashed) {
                val trashedAt = sc.metadata["trashed_at"]?.toLongOrNull()
                    ?: sc.createdAt
                    ?: continue
                if (trashedAt < thirtyDaysAgo) {
                    shadowContactsManager.removeFromShadow(sc.rawContactId)
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error pruning old trash: ${e.message}", e)
        }
    }

    // ── Own Profile ──────────────────────────────────────────────────────

    override fun getOwnProfile(): Contact? {
        return try {
            val dataUri = Uri.withAppendedPath(
                ContactsContract.Profile.CONTENT_URI,
                ContactsContract.Contacts.Data.CONTENT_DIRECTORY
            )
            readContactData(dataUri, null, null, accountLookupId = null)
                ?.copy(isOwnProfile = true)
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error reading own profile", e)
            null
        }
    }

    override fun saveOwnProfile(contact: Contact): Boolean {
        return try {
            val rawId = findOrCreateProfileRawContactId() ?: return false
            val rawDataUri = ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI.buildUpon()
                .appendPath(rawId.toString())
                .appendPath(ContactsContract.RawContacts.Data.CONTENT_DIRECTORY)
                .build()

            val existingPhotoUri = getOwnProfile()?.photoUri
            val photoChanged = contact.photoUri != existingPhotoUri

            val ops = ArrayList<ContentProviderOperation>()
            contentResolver.query(
                rawDataUri,
                arrayOf(ContactsContract.Data._ID, ContactsContract.Data.MIMETYPE),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(1)
                    val replace = mime in net.meekorah.hestia.domain.profile.ContactDataRows.MANAGED_MIMETYPES ||
                        (photoChanged && mime == ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    if (replace) {
                        ops.add(
                            ContentProviderOperation.newDelete(
                                ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, cursor.getLong(0))
                            ).build()
                        )
                    }
                }
            }

            net.meekorah.hestia.domain.profile.ContactDataRows.build(contact, context = context, normalizePhones = preferenceManager.isPhoneNormalizationEnabled()).forEach { values ->
                ops.add(ContentProviderOperation.newInsert(rawDataUri).withValues(values).build())
            }

            if (photoChanged) {
                contact.photoUri?.let { getPhotoBytes(it, 1280) }?.let { bytes ->
                    ops.add(
                        ContentProviderOperation.newInsert(rawDataUri)
                            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                            .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, bytes)
                            .build()
                    )
                }
            }

            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            invalidateCache()
            invalidateCountryCache()
            true
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error saving own profile", e)
            false
        }
    }

    private fun findOrCreateProfileRawContactId(): Long? {
        contentResolver.query(
            ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.DELETED} = 0",
            null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        val values = ContentValues().apply {
            putNull(ContactsContract.RawContacts.ACCOUNT_NAME)
            putNull(ContactsContract.RawContacts.ACCOUNT_TYPE)
        }
        val uri = contentResolver.insert(ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI, values) ?: return null
        return ContentUris.parseId(uri)
    }

    override fun getOwnProfileContactIds(): Set<String> {
        val ids = mutableSetOf<String>()
        try {
            // Find contacts with "own_profile" group membership
            val groupIds = findOwnProfileGroupIds()
            if (groupIds.isNotEmpty()) {
                val placeholders = groupIds.joinToString(",") { "?" }
                contentResolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    arrayOf(ContactsContract.Data.CONTACT_ID),
                    "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} IN ($placeholders)",
                    arrayOf(ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE) + groupIds.map { it.toString() }.toTypedArray(),
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.getString(0)?.let { ids.add(it) }
                    }
                }
            }

            // Also check note-based fallback: [own_profile] token
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.CONTACT_ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} LIKE ?",
                arrayOf(
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                    "%[own_profile]%"
                ),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.let { ids.add(it) }
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error finding own profile contact IDs", e)
        }
        return ids
    }

    private fun findOwnProfileGroupIds(): List<Long> {
        val groupIds = mutableListOf<Long>()
        try {
            contentResolver.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID),
                "${ContactsContract.Groups.TITLE} = ? AND ${ContactsContract.Groups.DELETED} = 0",
                arrayOf("own_profile"),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    groupIds.add(cursor.getLong(0))
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error finding own_profile groups", e)
        }
        return groupIds
    }

    // ── Group CRUD ──────────────────────────────────────────────────────

    data class GroupInfo(
        val id: Long,
        val title: String,
        val accountName: String,
        val accountType: String,
        val memberCount: Int
    )

    fun getAllGroups(): List<GroupInfo> {
        val groups = mutableListOf<GroupInfo>()
        val memberCounts = mutableMapOf<Long, Int>()

        // Count members per group
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val col = cursor.getColumnIndex(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID)
                while (cursor.moveToNext()) {
                    val gid = cursor.getLong(col)
                    memberCounts[gid] = (memberCounts[gid] ?: 0) + 1
                }
            }
        } catch (_: Exception) {}

        try {
            contentResolver.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(
                    ContactsContract.Groups._ID,
                    ContactsContract.Groups.TITLE,
                    ContactsContract.Groups.ACCOUNT_NAME,
                    ContactsContract.Groups.ACCOUNT_TYPE,
                    ContactsContract.Groups.DELETED
                ),
                null, null, null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Groups._ID)
                val titleIdx = cursor.getColumnIndex(ContactsContract.Groups.TITLE)
                val accountNameIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_NAME)
                val accountTypeIdx = cursor.getColumnIndex(ContactsContract.Groups.ACCOUNT_TYPE)
                val deletedIdx = cursor.getColumnIndex(ContactsContract.Groups.DELETED)
                val internalTitles = setOf("own_profile")
                val seenTitles = mutableSetOf<String>()
                while (cursor.moveToNext()) {
                    val deleted = if (deletedIdx != -1) cursor.getInt(deletedIdx) else 0
                    if (deleted != 0) continue
                    val id = cursor.getLong(idIdx)
                    val title = cursor.getString(titleIdx)?.trim() ?: continue
                    if (title.isBlank()) continue
                    val accountName = cursor.getString(accountNameIdx) ?: ""
                    val accountType = cursor.getString(accountTypeIdx) ?: ""
                    if (accountType == "net.meekorah.shadow") continue
                    if (title in internalTitles || title.startsWith("hestia.")) continue
                    val dedupeKey = title.lowercase()
                    if (!seenTitles.add(dedupeKey)) continue
                    groups.add(GroupInfo(id, title, accountName, accountType, memberCounts[id] ?: 0))
                }
            }
        } catch (_: Exception) {}

        return groups
    }

    fun createGroup(accountName: String, accountType: String, title: String): Long? {
        val values = ContentValues().apply {
            put(ContactsContract.Groups.TITLE, title)
            put(ContactsContract.Groups.ACCOUNT_NAME, accountName)
            put(ContactsContract.Groups.ACCOUNT_TYPE, accountType)
            put(ContactsContract.Groups.GROUP_VISIBLE, 1)
        }
        return try {
            val uri = contentResolver.insert(ContactsContract.Groups.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error creating group '$title'", e)
            null
        }
    }

    fun deleteGroup(groupId: Long): Boolean {
        return try {
            val uri = ContactsContract.Groups.CONTENT_URI.buildUpon()
                .appendPath(groupId.toString())
                .build()
            contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error deleting group $groupId", e)
            false
        }
    }

    fun getContactGroupIds(contactId: String): List<Long> {
        val ids = mutableListOf<Long>()
        try {
            contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID),
                "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(contactId, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val col = cursor.getColumnIndex(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID)
                while (cursor.moveToNext()) {
                    ids.add(cursor.getLong(col))
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error getting groups for contact $contactId", e)
        }
        return ids
    }

    fun addContactToGroup(contactId: String, groupId: Long): Boolean {
        try {
            val groupAccount = getGroupAccount(groupId) ?: return false
            val rawContactId = findRawContactForAccount(contactId, groupAccount.first, groupAccount.second)
                ?: return false
            val values = ContentValues().apply {
                put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, groupId)
            }
            return contentResolver.insert(ContactsContract.Data.CONTENT_URI, values) != null
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error adding contact $contactId to group $groupId", e)
            return false
        }
    }

    fun removeContactFromGroup(contactId: String, groupId: Long): Boolean {
        try {
            val deleted = contentResolver.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?",
                arrayOf(contactId, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())
            )
            return deleted > 0
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error removing contact $contactId from group $groupId", e)
            return false
        }
    }

    private fun getGroupAccount(groupId: Long): Pair<String, String>? {
        try {
            contentResolver.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups.ACCOUNT_NAME, ContactsContract.Groups.ACCOUNT_TYPE),
                "${ContactsContract.Groups._ID} = ?",
                arrayOf(groupId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0) ?: return null
                    val type = cursor.getString(1) ?: return null
                    return Pair(name, type)
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error getting group account for $groupId", e)
        }
        return null
    }

    private fun findRawContactForAccount(contactId: String, accountName: String, accountType: String): Long? {
        try {
            contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.ACCOUNT_NAME} = ? AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} = ?",
                arrayOf(contactId, accountName, accountType),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getLong(0)
                }
            }
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error finding raw contact for $contactId in $accountName", e)
        }
        return null
    }

    fun renameGroup(groupId: Long, newTitle: String): Boolean {
        return try {
            val values = ContentValues().apply {
                put(ContactsContract.Groups.TITLE, newTitle)
            }
            val uri = ContactsContract.Groups.CONTENT_URI.buildUpon()
                .appendPath(groupId.toString())
                .build()
            contentResolver.update(uri, values, null, null) > 0
        } catch (e: Exception) {
            Log.e("ContactsRepository", "Error renaming group $groupId", e)
            false
        }
    }
}
