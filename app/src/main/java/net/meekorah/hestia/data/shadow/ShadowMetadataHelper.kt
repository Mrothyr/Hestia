package net.meekorah.hestia.data.shadow

import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log

class ShadowMetadataHelper(private val context: Context) {

    private val cr get() = context.contentResolver

    fun setMetadata(rawContactId: Long, key: String, value: String) {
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

    fun deleteMetadata(rawContactId: Long, key: String) {
        cr.delete(
            ContactsContract.Data.CONTENT_URI,
            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} = ?",
            arrayOf(rawContactId.toString(), ShadowConstants.METADATA_MIMETYPE, key)
        )
    }

    fun loadMetadata(rawContactId: Long): Map<String, String> {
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
            Log.e("ShadowMetadata", "Error loading metadata for rawContact $rawContactId", e)
        }
        return result
    }

    fun findPrimaryRawContactId(contactId: String): Long? {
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
            Log.e("ShadowMetadata", "Error finding primary raw contact for $contactId", e)
        }
        return null
    }

    fun aggregateWithContact(shadowRawContactId: Long, contactId: String) {
        val originalRawContactId = findPrimaryRawContactId(contactId) ?: return
        try {
            val values = ContentValues().apply {
                put(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, originalRawContactId)
                put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, shadowRawContactId)
            }
            cr.update(ContactsContract.AggregationExceptions.CONTENT_URI, values, null, null)
        } catch (e: Exception) {
            Log.w("ShadowMetadata", "Could not aggregate with contact $contactId: ${e.message}")
        }
    }

    fun metadataOp(rawContactInsertIndex: Int, key: String, value: String): ContentProviderOperation {
        return ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactInsertIndex)
            .withValue(ContactsContract.Data.MIMETYPE, ShadowConstants.METADATA_MIMETYPE)
            .withValue(ContactsContract.Data.DATA1, key)
            .withValue(ContactsContract.Data.DATA2, value)
            .build()
    }
}
