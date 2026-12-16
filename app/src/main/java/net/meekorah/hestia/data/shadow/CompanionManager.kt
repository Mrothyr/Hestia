package net.meekorah.hestia.data.shadow

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import net.meekorah.hestia.domain.model.WebsiteEntry

class CompanionManager(
    private val context: Context,
    private val shadowAccountManager: ShadowAccountManager
) {
    companion object {
        private const val TAG = "CompanionMgr"
        const val COMPANION_TAG = "hestia.companion"
    }

    private val cr get() = context.contentResolver

    fun ensureCompanion(contactId: String, websites: List<WebsiteEntry>): Long? {
        shadowAccountManager.ensureAccountExists()
        val existing = findCompanionRawContactId(contactId)
        return if (existing != null) {
            updateCompanionData(existing, websites)
            existing
        } else {
            createCompanion(contactId, websites)
        }
    }

    fun removeCompanion(contactId: String): Boolean {
        val rawContactId = findCompanionRawContactId(contactId) ?: return false
        return try {
            val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawContactId)
            cr.delete(uri, null, null) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error removing companion for contact $contactId", e)
            false
        }
    }

    fun getCompanionWebsites(contactId: String): List<WebsiteEntry> {
        val rawContactId = findCompanionRawContactId(contactId) ?: return emptyList()
        return loadWebsites(rawContactId)
    }

    fun getAllCompanions(): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.RAW_CONTACT_ID, ContactsContract.Data.DATA1),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
                arrayOf(ShadowConstants.METADATA_MIMETYPE, "companion_for"),
                null
            )?.use { cursor ->
                val rawIdCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val valueCol = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(rawIdCol)
                    // DATA2 holds the contact ID value
                    val contactId = cursor.getString(cursor.getColumnIndex(ContactsContract.Data.DATA2)) ?: continue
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
        val websites: List<WebsiteEntry>,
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
                val websites = loadWebsites(rawId)
                snapshots.add(CompanionSnapshot(contactId, websites, metadata))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error exporting companions", e)
        }
        return snapshots
    }

    fun restoreCompanion(snapshot: CompanionSnapshot): Long? {
        return ensureCompanion(snapshot.contactId, snapshot.websites)
    }

    // ── Internal ─────────────────────────────────────────────────────────

    private fun createCompanion(contactId: String, websites: List<WebsiteEntry>): Long? {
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
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
                    .withValue(ContactsContract.Data.DATA1, "tag")
                    .withValue(ContactsContract.Data.DATA2, COMPANION_TAG)
                    .build()
            )

            // 3. Metadata: companion_for (link to original contact)
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
                    .withValue(ContactsContract.Data.DATA1, "companion_for")
                    .withValue(ContactsContract.Data.DATA2, contactId)
                    .build()
            )

            // 4. Websites
            for (ws in websites) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Website.URL, ws.url)
                        .withValue(ContactsContract.CommonDataKinds.Website.TYPE, ws.type)
                        .withValue(ContactsContract.CommonDataKinds.Website.LABEL, ws.label)
                        .build()
                )
            }

            val results = cr.applyBatch(ContactsContract.AUTHORITY, ops)
            val rawContactId = results.firstOrNull()?.uri?.let { ContentUris.parseId(it) }
                ?: return null

            // Aggregate with original contact
            aggregateWithContact(rawContactId, contactId)

            Log.i(TAG, "Companion created for contact $contactId: rawContactId=$rawContactId")
            return rawContactId
        } catch (e: Exception) {
            Log.e(TAG, "Error creating companion for contact $contactId", e)
            return null
        }
    }

    private fun updateCompanionData(rawContactId: Long, websites: List<WebsiteEntry>) {
        try {
            // Delete existing websites
            cr.delete(
                ContactsContract.Data.CONTENT_URI,
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
            )

            // Re-insert
            val ops = ArrayList<ContentProviderOperation>()
            for (ws in websites) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Website.URL, ws.url)
                        .withValue(ContactsContract.CommonDataKinds.Website.TYPE, ws.type)
                        .withValue(ContactsContract.CommonDataKinds.Website.LABEL, ws.label)
                        .build()
                )
            }
            if (ops.isNotEmpty()) {
                cr.applyBatch(ContactsContract.AUTHORITY, ops)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating companion $rawContactId", e)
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
            // Find shadow raw contacts for this contact that have companion_for metadata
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

    private fun loadWebsites(rawContactId: Long): List<WebsiteEntry> {
        val result = mutableListOf<WebsiteEntry>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Website.URL,
                    ContactsContract.CommonDataKinds.Website.TYPE,
                    ContactsContract.CommonDataKinds.Website.LABEL
                ),
                "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val url = cursor.getString(0) ?: continue
                    val type = cursor.getInt(1)
                    val label = cursor.getString(2)
                    result.add(WebsiteEntry(url, type, label))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading websites for $rawContactId", e)
        }
        return result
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
