package net.meekorah.hestia.data.shadow

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ContactPrefsManager(
    private val context: Context,
    private val shadowAccountManager: ShadowAccountManager,
    private val shadowContactsManager: ShadowContactsManager
) {
    companion object {
        private const val TAG = "ContactPrefsMgr"
        private const val PREFS_TAG = "hestia.prefs"
        private const val CLAIMANT = "net.meekorah.hestia"

        private const val KEY_VIEW_COUNT = "view_count"
        private const val KEY_LAST_VIEWED = "last_viewed"
        private const val KEY_PREFERRED_PHONE = "preferred_phone"
        private const val KEY_PREFERRED_EMAIL = "preferred_email"
        private const val KEY_PREFERRED_SIM = "preferred_sim"
        private const val KEY_LAST_USED_NUMBER = "last_used_number"

        private val _viewTrackingVersion = MutableStateFlow(0)
        val viewTrackingVersion: StateFlow<Int> = _viewTrackingVersion.asStateFlow()
    }

    private val cr get() = context.contentResolver

    // ── View tracking ───────────────────────────────────────────────────

    fun recordContactView(contactId: String) {
        val count = getContactViewCount(contactId) + 1
        val rawId = findOrCreatePrefsRawContact(contactId) ?: return
        setMetadata(rawId, KEY_VIEW_COUNT, count.toString())
        setMetadata(rawId, KEY_LAST_VIEWED, System.currentTimeMillis().toString())
        _viewTrackingVersion.update { it + 1 }
    }

    fun getContactLastViewed(contactId: String): Long =
        getMetadataValue(contactId, KEY_LAST_VIEWED)?.toLongOrNull() ?: 0L

    fun getContactViewCount(contactId: String): Int =
        getMetadataValue(contactId, KEY_VIEW_COUNT)?.toIntOrNull() ?: 0

    // ── Preferred phone ─────────────────────────────────────────────────

    fun getPreferredPhone(contactId: String): String? =
        getMetadataValue(contactId, KEY_PREFERRED_PHONE)

    fun setPreferredPhone(contactId: String, number: String?) =
        setMetadataValue(contactId, KEY_PREFERRED_PHONE, number)

    // ── Preferred email ─────────────────────────────────────────────────

    fun getPreferredEmail(contactId: String): String? =
        getMetadataValue(contactId, KEY_PREFERRED_EMAIL)

    fun setPreferredEmail(contactId: String, email: String?) =
        setMetadataValue(contactId, KEY_PREFERRED_EMAIL, email)

    // ── Preferred SIM ───────────────────────────────────────────────────

    fun getPreferredSim(contactId: String): String? =
        getMetadataValue(contactId, KEY_PREFERRED_SIM)

    fun setPreferredSim(contactId: String, simHandle: String?) =
        setMetadataValue(contactId, KEY_PREFERRED_SIM, simHandle)

    // ── Last used number ────────────────────────────────────────────────

    fun getLastUsedNumber(contactId: String): String? =
        getMetadataValue(contactId, KEY_LAST_USED_NUMBER)

    fun setLastUsedNumber(contactId: String, number: String?) =
        setMetadataValue(contactId, KEY_LAST_USED_NUMBER, number)

    // ── Migration ───────────────────────────────────────────────────────

    fun migrateFromSharedPreferences(prefs: android.content.SharedPreferences, contactIds: Collection<String>) {
        var migrated = 0
        for (id in contactIds) {
            var hadData = false
            val viewCount = prefs.getInt("contact_view_count_$id", 0)
            val lastViewed = prefs.getLong("contact_last_viewed_$id", 0L)
            val favNum = prefs.getString("favorite_number_$id", null)
            val favEmail = prefs.getString("favorite_email_$id", null)
            val favSim = prefs.getString("contact_default_sim_$id", null)
                ?: prefs.getString("favorite_sim_$id", null)
            val lastUsed = prefs.getString("last_used_number_$id", null)

            if (viewCount > 0 || lastViewed > 0 || favNum != null || favEmail != null || favSim != null || lastUsed != null) {
                hadData = true
                val rawId = findOrCreatePrefsRawContact(id) ?: continue
                if (viewCount > 0) setMetadata(rawId, KEY_VIEW_COUNT, viewCount.toString())
                if (lastViewed > 0) setMetadata(rawId, KEY_LAST_VIEWED, lastViewed.toString())
                if (favNum != null) setMetadata(rawId, KEY_PREFERRED_PHONE, favNum)
                if (favEmail != null) setMetadata(rawId, KEY_PREFERRED_EMAIL, favEmail)
                if (favSim != null) setMetadata(rawId, KEY_PREFERRED_SIM, favSim)
                if (lastUsed != null) setMetadata(rawId, KEY_LAST_USED_NUMBER, lastUsed)
            }

            if (hadData) {
                prefs.edit()
                    .remove("contact_view_count_$id")
                    .remove("contact_last_viewed_$id")
                    .remove("favorite_number_$id")
                    .remove("favorite_email_$id")
                    .remove("contact_default_sim_$id")
                    .remove("favorite_sim_$id")
                    .remove("last_used_number_$id")
                    .apply()
                migrated++
            }
        }
        Log.i(TAG, "Migrated per-contact prefs for $migrated contacts")
    }

    data class ViewData(val lastViewed: Long = 0L, val viewCount: Int = 0)

    fun loadAllViewData(): Map<String, ViewData> {
        val rawIdToContactId = mutableMapOf<Long, String>()
        val rawIdToData = mutableMapOf<Long, MutableMap<String, String>>()
        try {
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.RAW_CONTACT_ID,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA2
                ),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} IN (?, ?, ?)",
                arrayOf(
                    ShadowConstants.METADATA_MIMETYPE,
                    "tag", "prefs_for", KEY_VIEW_COUNT
                ),
                null
            )?.use { cursor ->
                val rawIdCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val keyCol = cursor.getColumnIndex(ContactsContract.Data.DATA1)
                val valCol = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(rawIdCol)
                    val key = cursor.getString(keyCol) ?: continue
                    val value = cursor.getString(valCol) ?: continue
                    rawIdToData.getOrPut(rawId) { mutableMapOf() }[key] = value
                }
            }
            // Second query for last_viewed (IN clause limited to 4 params above)
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.RAW_CONTACT_ID,
                    ContactsContract.Data.DATA2
                ),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
                arrayOf(ShadowConstants.METADATA_MIMETYPE, KEY_LAST_VIEWED),
                null
            )?.use { cursor ->
                val rawIdCol = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
                val valCol = cursor.getColumnIndex(ContactsContract.Data.DATA2)
                while (cursor.moveToNext()) {
                    val rawId = cursor.getLong(rawIdCol)
                    val value = cursor.getString(valCol) ?: continue
                    rawIdToData.getOrPut(rawId) { mutableMapOf() }[KEY_LAST_VIEWED] = value
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error bulk-loading view data", e)
            return emptyMap()
        }

        val result = mutableMapOf<String, ViewData>()
        for ((rawId, data) in rawIdToData) {
            if (data["tag"] != PREFS_TAG) continue
            val contactId = data["prefs_for"] ?: continue
            result[contactId] = ViewData(
                lastViewed = data[KEY_LAST_VIEWED]?.toLongOrNull() ?: 0L,
                viewCount = data[KEY_VIEW_COUNT]?.toIntOrNull() ?: 0
            )
        }
        return result
    }

    // ── Internal ────────────────────────────────────────────────────────

    private fun getMetadataValue(contactId: String, key: String): String? {
        val rawId = findPrefsRawContactId(contactId) ?: return null
        return loadMetadata(rawId)[key]
    }

    private fun setMetadataValue(contactId: String, key: String, value: String?) {
        if (value == null) {
            val rawId = findPrefsRawContactId(contactId) ?: return
            deleteMetadata(rawId, key)
        } else {
            val rawId = findOrCreatePrefsRawContact(contactId) ?: return
            setMetadata(rawId, key, value)
        }
    }

    private fun findPrefsRawContactId(contactId: String): Long? {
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
                    if (meta["tag"] == PREFS_TAG) return rawId
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding prefs for contact $contactId", e)
        }
        return null
    }

    private fun findOrCreatePrefsRawContact(contactId: String): Long? {
        return findPrefsRawContactId(contactId) ?: createPrefsRawContact(contactId)
    }

    private fun createPrefsRawContact(contactId: String): Long? {
        try {
            shadowAccountManager.ensureAccountExists()
            val ops = ArrayList<ContentProviderOperation>()

            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, ShadowConstants.ACCOUNT_NAME)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, ShadowConstants.ACCOUNT_TYPE)
                    .build()
            )

            ops.add(metadataOp(0, "tag", PREFS_TAG))
            ops.add(metadataOp(0, "prefs_for", contactId))

            val results = cr.applyBatch(ContactsContract.AUTHORITY, ops)
            val rawContactId = results.firstOrNull()?.uri?.let { ContentUris.parseId(it) }
                ?: return null

            aggregateWithContact(rawContactId, contactId)
            shadowContactsManager.claimContact(CLAIMANT, rawContactId)

            Log.i(TAG, "Prefs raw contact created for contact $contactId: rawContactId=$rawContactId")
            return rawContactId
        } catch (e: Exception) {
            Log.e(TAG, "Error creating prefs raw contact for contact $contactId", e)
            return null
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

    private fun deleteMetadata(rawContactId: Long, key: String) {
        cr.delete(
            ContactsContract.Data.CONTENT_URI,
            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
            arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE, key)
        )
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
            Log.e(TAG, "Error loading metadata for rawContact $rawContactId", e)
        }
        return result
    }

    private fun aggregateWithContact(prefsRawContactId: Long, contactId: String) {
        val originalRawContactId = findPrimaryRawContactId(contactId) ?: return
        try {
            val values = ContentValues().apply {
                put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, originalRawContactId)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, prefsRawContactId)
            }
            cr.update(ContactsContract.AggregationExceptions.CONTENT_URI, values, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Could not aggregate prefs with contact $contactId: ${e.message}")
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
}
