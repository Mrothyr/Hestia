package net.meekorah.hestia.data.shadow

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import net.meekorah.hestia.domain.model.Contact
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class CompanionManager(
    private val context: Context,
    private val shadowAccountManager: ShadowAccountManager,
    private val shadowContactsManager: ShadowContactsManager
) {
    companion object {
        private const val TAG = "CompanionMgr"
        const val COMPANION_TAG = "hestia.companion"
        private const val CLAIMANT = "net.meekorah.hestia"
        private val companionJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
            coerceInputValues = true
        }
    }

    private val cr get() = context.contentResolver

    fun ensureCompanionForContact(contact: Contact): Long? {
        if (!ConnectorRegistry.needsCompanion(contact.accountType)) {
            removeCompanion(contact.id)
            return null
        }
        return ensureCompanion(contact.id, contact)
    }

    fun ensureCompanion(contactId: String, contact: Contact): Long? {
        shadowAccountManager.ensureAccountExists()
        val existing = findCompanionRawContactId(contactId)
        return if (existing != null) {
            updateCompanionData(existing, contact)
            existing
        } else {
            createCompanion(contactId, contact)
        }
    }

    fun removeCompanion(contactId: String): Boolean {
        val rawContactId = findCompanionRawContactId(contactId) ?: return false
        return try {
            val remaining = shadowContactsManager.releaseContact(CLAIMANT, rawContactId)
            if (remaining == 0) {
                val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
                cr.delete(uri, null, null) > 0
            } else {
                Log.i(TAG, "Companion released by $CLAIMANT but $remaining other claims remain")
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removing companion for contact $contactId", e)
            false
        }
    }

    fun getCompanionContact(contactId: String): Contact? {
        val rawContactId = findCompanionRawContactId(contactId) ?: return null
        val metadata = loadMetadata(rawContactId)
        val json = metadata["contact_json"] ?: return null
        return try {
            companionJson.decodeFromString<Contact>(json)
        } catch (_: Exception) {
            null
        }
    }

    fun mergeWithCompanion(original: Contact): Contact {
        if (!ConnectorRegistry.needsCompanion(original.accountType)) {
            val profile = ConnectorRegistry.getProfile(original.accountType)
            if (profile.photoMaxSize > 0) {
                val companionPhoto = getCompanionPhotoUri(original.id)
                if (companionPhoto != null) {
                    return original.copy(photoUri = companionPhoto)
                }
            }
            return original
        }
        val companion = getCompanionContact(original.id) ?: return original
        val companionPhoto = getCompanionPhotoUri(original.id)

        return original.copy(
            prefix = original.prefix.orFallback(companion.prefix),
            nickname = original.nickname.orFallback(companion.nickname),
            notes = original.notes.orFallback(companion.notes),
            customRingtone = original.customRingtone.orFallback(companion.customRingtone),
            photoUri = companionPhoto ?: original.photoUri,
            websites = mergeLists(original.websites, companion.websites) { it.url },
            relations = mergeLists(original.relations, companion.relations) { it.name },
            addressEntries = mergeLists(original.addressEntries, companion.addressEntries) { it.address },
            events = mergeLists(original.events, companion.events) { it.date + it.type },
            organizations = mergeLists(original.organizations, companion.organizations) { it.company }
        )
    }

    private fun String?.orFallback(fallback: String?): String? =
        if (this.isNullOrBlank()) fallback else this

    private fun <T> mergeLists(original: List<T>, supplement: List<T>, key: (T) -> String): List<T> {
        if (supplement.isEmpty()) return original
        val existingKeys = original.map { key(it).lowercase() }.toSet()
        val extras = supplement.filter { key(it).lowercase() !in existingKeys }
        return original + extras
    }

    fun saveCompanionPhoto(contactId: String, photoBytes: ByteArray) {
        val rawContactId = findCompanionRawContactId(contactId) ?: return
        try {
            cr.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
            )
            cr.insert(
                ContactsContract.Data.CONTENT_URI,
                ContentValues().apply {
                    put(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    put(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error saving companion photo for $contactId", e)
        }
    }

    fun removeCompanionPhoto(contactId: String) {
        val rawContactId = findCompanionRawContactId(contactId) ?: return
        try {
            cr.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error removing companion photo for $contactId", e)
        }
    }

    fun getCompanionPhotoUri(contactId: String): String? {
        val rawContactId = findCompanionRawContactId(contactId) ?: return null
        return try {
            val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
            val photoUri = Uri.withAppendedPath(uri, ContactsContract.Contacts.Photo.DISPLAY_PHOTO)
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) photoUri.toString() else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting companion photo URI for $contactId", e)
            null
        }
    }

    fun cleanupOrphanedCompanions(existingContactIds: Set<String>): Int {
        var moved = 0
        try {
            val allCompanions = getAllCompanions()
            for ((contactId, rawContactId) in allCompanions) {
                if (contactId in existingContactIds) continue

                val metadata = loadMetadata(rawContactId)
                val json = metadata["contact_json"]
                val contact = json?.let {
                    try { companionJson.decodeFromString<Contact>(it) } catch (_: Exception) { null }
                }

                if (contact != null) {
                    shadowContactsManager.addToShadow(contact, "hestia.trash", claimant = CLAIMANT)
                    Log.i(TAG, "Orphaned companion for $contactId moved to trash")
                }

                val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
                cr.delete(uri, null, null)
                moved++
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up orphaned companions", e)
        }
        return moved
    }

    fun getAllCompanions(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.RAW_CONTACT_ID, ContactsContract.Data.DATA2),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
                arrayOf(ShadowConstants.METADATA_MIMETYPE, "companion_for"),
                null
            )?.use { cursor ->
                val rawIdCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val valueCol = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(rawIdCol)
                    val contactId = cursor.getString(valueCol) ?: continue
                    result[contactId] = rawId
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error listing companions", e)
        }
        return result
    }

    // ── Backup / Restore ────────────────────────────────────────────────

    data class CompanionSnapshot(
        val contactId: String,
        val contactJson: String,
        val metadata: Map<String, String>
    )

    fun exportAllCompanions(): List<CompanionSnapshot> {
        val snapshots = mutableListOf<CompanionSnapshot>()
        try {
            val rawContactIds = mutableListOf<Long>()
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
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
                val metadata = loadMetadata(rawId)
                if (metadata["tag"] != COMPANION_TAG) continue
                val contactId = metadata["companion_for"] ?: continue
                val contactJson = metadata["contact_json"] ?: continue
                snapshots.add(CompanionSnapshot(contactId, contactJson, metadata))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error exporting companions", e)
        }
        return snapshots
    }

    fun restoreCompanion(snapshot: CompanionSnapshot): Long? {
        val contact = try {
            companionJson.decodeFromString<Contact>(snapshot.contactJson)
        } catch (_: Exception) {
            return null
        }
        return ensureCompanion(snapshot.contactId, contact)
    }

    // ── Internal ─────────────────────────────────────────────────────────

    private fun createCompanion(contactId: String, contact: Contact): Long? {
        try {
            val ops = ArrayList<ContentProviderOperation>()

            // 1. RawContact under shadow account
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, ShadowConstants.ACCOUNT_NAME)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, ShadowConstants.ACCOUNT_TYPE)
                    .build()
            )

            // 2. Metadata: tag
            ops.add(metadataOp(0, "tag", COMPANION_TAG))

            // 3. Metadata: companion_for
            ops.add(metadataOp(0, "companion_for", contactId))

            // 4. Metadata: contact_json (full contact snapshot)
            ops.add(metadataOp(0, "contact_json", companionJson.encodeToString(contact)))

            // 5. Metadata: updated_at
            ops.add(metadataOp(0, "updated_at", System.currentTimeMillis().toString()))

            val results = cr.applyBatch(ContactsContract.AUTHORITY, ops)
            val rawContactId = results.firstOrNull()?.uri?.let { ContentUris.parseId(it) }
                ?: return null

            aggregateWithContact(rawContactId, contactId)
            shadowContactsManager.claimContact(CLAIMANT, rawContactId)

            Log.i(TAG, "Companion created for contact $contactId: rawContactId=$rawContactId")
            return rawContactId
        } catch (e: Exception) {
            Log.e(TAG, "Error creating companion for contact $contactId", e)
            return null
        }
    }

    private fun updateCompanionData(rawContactId: Long, contact: Contact) {
        try {
            setMetadata(rawContactId, "contact_json", companionJson.encodeToString(contact))
            setMetadata(rawContactId, "updated_at", System.currentTimeMillis().toString())
        } catch (e: Exception) {
            Log.e(TAG, "Error updating companion $rawContactId", e)
        }
    }

    private fun metadataOp(rawContactInsertIndex: Int, key: String, value: String): ContentProviderOperation {
        return ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
            .withValue(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
            .withValue(ContactsContract.Data.DATA1, key)
            .withValue(ContactsContract.Data.DATA2, value)
            .build()
    }

    private fun setMetadata(rawContactId: Long, key: String, value: String) {
        val updated = cr.update(
            ContactsContract.Data.CONTENT_URI,
            ContentValues().apply { put(ContactsContract.Data.DATA2, value) },
            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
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
    }

    private fun aggregateWithContact(companionRawContactId: Long, contactId: String) {
        val originalRawContactId = findPrimaryRawContactId(contactId) ?: return
        try {
            val values = ContentValues().apply {
                put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, originalRawContactId)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, companionRawContactId)
            }
            cr.update(ContactsContract.AggregationExceptions.CONTENT_URI, values, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Could not aggregate companion with contact $contactId: ${e.message}")
        }
    }

    private fun findPrimaryRawContactId(contactId: String): Long? {
        try {
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} != ?",
                arrayOf(contactId, ShadowConstants.ACCOUNT_TYPE),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return cursor.getLong(cursor.getColumnIndex(ContactsContract.RawContacts._ID))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding primary raw contact for $contactId", e)
        }
        return null
    }

    fun findCompanionRawContactId(contactId: String): Long? {
        try {
            cr.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND " +
                    "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND " +
                    "${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(contactId, ShadowConstants.ACCOUNT_TYPE),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(idCol)
                    val meta = loadMetadata(rawId)
                    if (meta["tag"] == COMPANION_TAG) return rawId
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding companion for contact $contactId", e)
        }
        return null
    }

    private fun loadMetadata(rawContactId: Long): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DATA1, ContactsContract.Data.DATA2),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val key = cursor.getString(0) ?: continue
                    val value = cursor.getString(1) ?: ""
                    result[key] = value
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading metadata for $rawContactId", e)
        }
        return result
    }
}
