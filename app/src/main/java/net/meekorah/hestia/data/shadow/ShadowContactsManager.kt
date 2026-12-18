package net.meekorah.hestia.data.shadow

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.PhoneNumberEntry
import net.meekorah.hestia.domain.model.EmailEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Manages raw contacts under the shadow account (`net.meekorah.shadow`).
 *
 * The shadow store is a local-only ContactsContract account that holds
 * contacts which are not synced. It serves two purposes:
 *
 * 1. **Trash** — soft-deleted contacts kept for recovery (`hestia.trash` tag).
 * 2. **Companion** — supplemental data shadows for contacts on sync adapters
 *    that discard certain fields (see [CompanionManager]).
 *
 * ### Multi-app claim system
 * Multiple apps can share the shadow store. Each app registers a **claim**
 * on each shadow contact it uses via [claimContact]. [cleanupUnclaimed]
 * removes only contacts with zero claims. Apps never manipulate tags or
 * metadata directly — they claim/release, and internal helpers do the rest.
 */
class ShadowContactsManager(
    private val context: Context,
    private val shadowAccountManager: ShadowAccountManager
) {
    companion object {
        private const val TAG = "ShadowContactsMgr"
        private const val BATCH_CHUNK_SIZE = 200
        private const val CLAIM_KEY = "claimed_by"
        private val shadowJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
            coerceInputValues = true
        }
    }

    private val cr get() = context.contentResolver

    // ── Add to Shadow ────────────────────────────────────────────────────

    /**
     * Store [contact] in the shadow account under [tag], with optional [metadata].
     * If [claimant] is non-null, a claim is automatically registered so the
     * contact survives [cleanupUnclaimed].
     */
    fun addToShadow(
        contact: Contact,
        tag: String,
        metadata: Map<String, String> = emptyMap(),
        claimant: String? = null
    ): Long? {
        shadowAccountManager.ensureAccountExists()
        try {
            val ops = ArrayList<ContentProviderOperation>()
            val rawContactInsertIndex = 0

            // 1. Insert RawContact under shadow account
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, ShadowConstants.ACCOUNT_NAME)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, ShadowConstants.ACCOUNT_TYPE)
                    .build()
            )

            // 2. StructuredName
            val displayName = contact.name.ifBlank {
                contact.phoneNumbers.firstOrNull() ?: contact.emails.firstOrNull() ?: "Shadow Contact"
            }
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, displayName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, contact.givenName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, contact.familyName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.PREFIX, contact.prefix)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.SUFFIX, contact.suffix)
                    .build()
            )

            // 3. Phone numbers
            val phones = if (contact.phones.isNotEmpty()) contact.phones
            else contact.phoneNumbers.map { PhoneNumberEntry(it) }
            for (phone in phones) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone.number)
                        .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phone.type)
                        .withValue(ContactsContract.CommonDataKinds.Phone.LABEL, phone.label)
                        .build()
                )
            }

            // 4. Email addresses
            val emails = if (contact.emailEntries.isNotEmpty()) contact.emailEntries
            else contact.emails.map { EmailEntry(it) }
            for (email in emails) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email.address)
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, email.type)
                        .build()
                )
            }

            // 5. Nickname
            if (!contact.nickname.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Nickname.NAME, contact.nickname)
                        .build()
                )
            }

            // 6. Notes
            if (!contact.notes.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, contact.notes)
                        .build()
                )
            }

            // 7. Group membership (tag)
            val groupId = findOrCreateGroup(tag)
            if (groupId != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, groupId)
                        .build()
                )
            }

            // 8. Custom metadata rows
            val allMetadata = metadata.toMutableMap()
            allMetadata["created_at"] = System.currentTimeMillis().toString()
            // Store full contact JSON for restoration
            allMetadata["contact_json"] = shadowJson.encodeToString(contact)

            for ((key, value) in allMetadata) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
                        .withValue(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
                        .withValue(ContactsContract.Data.DATA1, key)
                        .withValue(ContactsContract.Data.DATA2, value)
                        .build()
                )
            }

            // Apply batch
            val results = cr.applyBatch(ContactsContract.AUTHORITY, ops)
            val rawContactUri = results.firstOrNull()?.uri
            val rawContactId = rawContactUri?.let { ContentUris.parseId(it) }

            if (rawContactId != null && rawContactId > 0) {
                setKeepSeparate(rawContactId)
                if (claimant != null) claimContact(claimant, rawContactId)
                Log.i(TAG, "Shadow contact created: rawContactId=$rawContactId, tag=$tag, claimant=$claimant")
                return rawContactId
            }

            Log.w(TAG, "Shadow contact creation returned null/0 ID")
            return null
        } catch (e: Exception) {
            Log.e(TAG, "Error adding shadow contact", e)
            return null
        }
    }

    // ── Remove from Shadow ───────────────────────────────────────────────

    fun removeFromShadow(rawContactId: Long): Boolean {
        try {
            // Safety: verify this is actually a shadow raw contact
            if (!isShadowRawContact(rawContactId)) {
                Log.w(TAG, "Refusing to delete non-shadow raw contact $rawContactId")
                return false
            }
            val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
            val deleted = cr.delete(uri, null, null)
            return deleted > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error removing shadow contact $rawContactId", e)
            return false
        }
    }

    // ── Query ────────────────────────────────────────────────────────────

    fun queryShadowContacts(tag: String? = null): List<ShadowContact> {
        shadowAccountManager.ensureAccountExists()
        val results = mutableListOf<ShadowContact>()

        try {
            // Get all shadow raw contacts
            val rawContactIds = mutableListOf<Long>()
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.CONTACT_ID),
                "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(ShadowConstants.ACCOUNT_TYPE),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                while (cursor.moveToNext()) {
                    rawContactIds.add(cursor.getLong(idCol))
                }
            }

            for (rawId in rawContactIds) {
                val shadowContact = loadShadowContact(rawId) ?: continue
                if (tag == null || shadowContact.tags.contains(tag)) {
                    results.add(shadowContact)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying shadow contacts", e)
        }

        return results
    }

    fun getShadowContactByOriginalId(originalId: String, tag: String? = null): ShadowContact? {
        return queryShadowContacts(tag).find { sc ->
            sc.metadata["original_id"] == originalId
        }
    }

    // ── Claims ───────────────────────────────────────────────────────────
    //
    // Multiple apps can share the shadow store. Each app that uses a shadow
    // contact registers a "claim" via its package name. Cleanup only removes
    // contacts with zero claims. Apps never manipulate tags or metadata
    // directly — they claim/release, and the shadow manager handles the rest.

    /**
     * Register [claimant] (typically an app package name) as a user of this
     * shadow raw contact. A shadow contact with at least one claim is
     * protected from cleanup.
     */
    fun claimContact(claimant: String, rawContactId: Long): Boolean {
        val existing = getClaimants(rawContactId)
        if (claimant in existing) return true
        return try {
            cr.insert(
                ContactsContract.Data.CONTENT_URI,
                ContentValues().apply {
                    put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    put(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
                    put(ContactsContract.Data.DATA1, CLAIM_KEY)
                    put(ContactsContract.Data.DATA2, claimant)
                }
            )
            Log.i(TAG, "Claim added: $claimant → rawContact $rawContactId")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error adding claim $claimant to $rawContactId", e)
            false
        }
    }

    /**
     * Remove [claimant]'s claim on this shadow raw contact.
     * Returns the number of remaining claims.
     */
    fun releaseContact(claimant: String, rawContactId: Long): Int {
        try {
            cr.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                    "${ContactsContract.Data.MIMETYPE} = ? AND " +
                    "${ContactsContract.Data.DATA1} = ? AND " +
                    "${ContactsContract.Data.DATA2} = ?",
                arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE, CLAIM_KEY, claimant)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing claim $claimant from $rawContactId", e)
        }
        return getClaimants(rawContactId).size
    }

    /**
     * Returns all package names that currently claim this shadow raw contact.
     */
    fun getClaimants(rawContactId: Long): Set<String> {
        val result = mutableSetOf<String>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DATA2),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                    "${ContactsContract.Data.MIMETYPE} = ? AND " +
                    "${ContactsContract.Data.DATA1} = ?",
                arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE, CLAIM_KEY),
                null
            )?.use { cursor ->
                val col = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                while (cursor.moveToNext()) {
                    cursor.getString(col)?.let { result.add(it) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading claimants for $rawContactId", e)
        }
        return result
    }

    /**
     * Remove shadow raw contacts that have zero claims.
     * Returns the number of removed contacts.
     */
    fun cleanupUnclaimed(): Int {
        var removed = 0
        try {
            val allShadow = queryShadowContacts()
            for (sc in allShadow) {
                if (getClaimants(sc.rawContactId).isEmpty()) {
                    removeFromShadow(sc.rawContactId)
                    removed++
                    Log.i(TAG, "Unclaimed shadow contact removed: ${sc.rawContactId}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during unclaimed cleanup", e)
        }
        return removed
    }

    // ── Tags (internal) ─────────────────────────────────────────────────

    internal fun addTag(rawContactId: Long, tag: String): Boolean {
        try {
            val groupId = findOrCreateGroup(tag) ?: return false
            val values = ContentValues().apply {
                put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, groupId)
            }
            cr.insert(ContactsContract.Data.CONTENT_URI, values)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error adding tag $tag to $rawContactId", e)
            return false
        }
    }

    internal fun removeTag(rawContactId: Long, tag: String): Boolean {
        try {
            val groupId = findGroupId(tag) ?: return false
            val deleted = cr.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                    "${ContactsContract.Data.MIMETYPE} = ? AND " +
                    "${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())
            )
            return deleted > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error removing tag $tag from $rawContactId", e)
            return false
        }
    }

    // ── Metadata (internal) ──────────────────────────────────────────────

    internal fun setMetadata(rawContactId: Long, key: String, value: String) {
        try {
            val updated = cr.update(
                ContactsContract.Data.CONTENT_URI,
                ContentValues().apply {
                    put(ContactsContract.Data.DATA2, value)
                },
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND " +
                    "${ContactsContract.Data.MIMETYPE} = ? AND " +
                    "${ContactsContract.Data.DATA1} = ?",
                arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE, key)
            )
            if (updated == 0) {
                cr.insert(
                    ContactsContract.Data.CONTENT_URI,
                    ContentValues().apply {
                        put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        put(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
                        put(ContactsContract.Data.DATA1, key)
                        put(ContactsContract.Data.DATA2, value)
                    }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting metadata $key on $rawContactId", e)
        }
    }

    internal fun getMetadata(rawContactId: Long): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE),
                null
            )?.use { cursor ->
                val keyCol = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val valueCol = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                while (cursor.moveToNext()) {
                    val key = cursor.getString(keyCol) ?: continue
                    val value = cursor.getString(valueCol) ?: ""
                    result[key] = value
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading metadata for $rawContactId", e)
        }
        return result
    }

    // ── Groups (internal) ────────────────────────────────────────────────

    internal fun findOrCreateGroup(tag: String): Long? {
        val existing = findGroupId(tag)
        if (existing != null) return existing

        try {
            val values = ContentValues().apply {
                put(ContactsContract.Groups.TITLE, tag)
                put(ContactsContract.Groups.ACCOUNT_NAME, ShadowConstants.ACCOUNT_NAME)
                put(ContactsContract.Groups.ACCOUNT_TYPE, ShadowConstants.ACCOUNT_TYPE)
                put(ContactsContract.Groups.GROUP_VISIBLE, 0)
                put(ContactsContract.Groups.SHOULD_SYNC, 0)
            }
            val uri = cr.insert(ContactsContract.Groups.CONTENT_URI, values)
            val id = uri?.let { ContentUris.parseId(it) }
            Log.i(TAG, "Created shadow group '$tag' with id=$id")
            return id
        } catch (e: Exception) {
            Log.e(TAG, "Error creating group $tag", e)
            return null
        }
    }

    // ── Internal ─────────────────────────────────────────────────────────

    private fun findGroupId(tag: String): Long? {
        try {
            cr.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID),
                "${ContactsContract.Groups.ACCOUNT_TYPE} = ? AND " +
                    "${ContactsContract.Groups.TITLE} = ? AND " +
                    "${ContactsContract.Groups.DELETED} = 0",
                arrayOf(ShadowConstants.ACCOUNT_TYPE, tag),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getLong(cursor.getColumnIndex(ContactsContract.Groups._ID))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding group $tag", e)
        }
        return null
    }

    private fun isShadowRawContact(rawContactId: Long): Boolean {
        try {
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts._ID} = ?",
                arrayOf(rawContactId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val type = cursor.getString(cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE))
                    return type == ShadowConstants.ACCOUNT_TYPE
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking shadow raw contact $rawContactId", e)
        }
        return false
    }

    private fun setKeepSeparate(rawContactId: Long) {
        try {
            val values = ContentValues().apply {
                put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, rawContactId)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, rawContactId)
            }
            cr.update(ContactsContract.AggregationExceptions.CONTENT_URI, values, null, null)
        } catch (e: Exception) {
            // Some devices don't support self-referential aggregation exceptions
            Log.w(TAG, "Could not set aggregation exception for $rawContactId: ${e.message}")
        }
    }

    private fun loadShadowContact(rawContactId: Long): ShadowContact? {
        try {
            // Get contact ID
            var contactId: String? = null
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                "${ContactsContract.RawContacts._ID} = ?",
                arrayOf(rawContactId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    contactId = cursor.getString(cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID))
                }
            }

            // Load all data rows
            var displayName = ""
            var givenName: String? = null
            var middleName: String? = null
            var familyName: String? = null
            var prefix: String? = null
            var suffix: String? = null
            var nickname: String? = null
            var notes: String? = null
            val phoneNumbers = mutableListOf<String>()
            val phones = mutableListOf<PhoneNumberEntry>()
            val emails = mutableListOf<String>()
            val emailEntries = mutableListOf<EmailEntry>()
            val tags = mutableListOf<String>()
            val metadata = mutableMapOf<String, String>()
            val claimants = mutableSetOf<String>()

            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA2,
                    ContactsContract.Data.DATA3,
                    ContactsContract.Data.DATA4,
                    ContactsContract.Data.DATA5,
                    ContactsContract.Data.DATA6
                ),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                arrayOf(rawContactId.toString()),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    when (cursor.getString(0)) {
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                            displayName = cursor.getString(1) ?: ""
                            givenName = cursor.getString(2)
                            familyName = cursor.getString(3)
                            prefix = cursor.getString(4)
                            middleName = cursor.getString(5)
                            suffix = cursor.getString(6)
                        }
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val number = cursor.getString(1) ?: continue
                            val type = cursor.getInt(2)
                            val label = cursor.getString(3)
                            phoneNumbers.add(number)
                            phones.add(PhoneNumberEntry(number, type, label))
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                            val address = cursor.getString(1) ?: continue
                            val type = cursor.getInt(2)
                            emails.add(address)
                            emailEntries.add(EmailEntry(address, type))
                        }
                        ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> {
                            nickname = cursor.getString(1)
                        }
                        ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                            notes = cursor.getString(1)
                        }
                        ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE -> {
                            val groupRowId = cursor.getLong(1)
                            resolveGroupTitle(groupRowId)?.let { tags.add(it) }
                        }
                        ShadowConstants.METADATA_MIMETYPE -> {
                            val key = cursor.getString(1) ?: continue
                            val value = cursor.getString(2) ?: ""
                            if (key == CLAIM_KEY) {
                                claimants.add(value)
                            } else {
                                metadata[key] = value
                            }
                        }
                    }
                }
            }

            // Try to restore full Contact from stored JSON
            val storedContact = metadata["contact_json"]?.let { json ->
                runCatching { shadowJson.decodeFromString<Contact>(json) }.getOrNull()
            }

            val contact = storedContact ?: Contact(
                id = contactId ?: rawContactId.toString(),
                name = displayName,
                givenName = givenName,
                middleName = middleName,
                familyName = familyName,
                prefix = prefix,
                suffix = suffix,
                nickname = nickname,
                phoneNumbers = phoneNumbers,
                phones = phones,
                emails = emails,
                emailEntries = emailEntries,
                notes = notes,
                accountName = ShadowConstants.ACCOUNT_NAME,
                accountType = ShadowConstants.ACCOUNT_TYPE
            )

            return ShadowContact(
                rawContactId = rawContactId,
                contactId = contactId,
                tags = tags,
                metadata = metadata,
                contact = contact,
                createdAt = metadata["created_at"]?.toLongOrNull(),
                claimants = claimants
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error loading shadow contact $rawContactId", e)
            return null
        }
    }

    private val groupTitleCache = java.util.concurrent.ConcurrentHashMap<Long, String?>()

    private fun resolveGroupTitle(groupId: Long): String? {
        groupTitleCache[groupId]?.let { return it }
        try {
            cr.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups.TITLE),
                "${ContactsContract.Groups._ID} = ?",
                arrayOf(groupId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val title = cursor.getString(0)
                    groupTitleCache[groupId] = title
                    return title
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving group title for $groupId", e)
        }
        return null
    }
}
