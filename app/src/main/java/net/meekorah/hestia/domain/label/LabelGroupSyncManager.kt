package net.meekorah.hestia.domain.label

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager

class LabelGroupSyncManager(
    private val context: Context,
    private val contactsRepo: IContactsRepository,
    private val labelEngine: SyntheticLabelEngine,
    private val preferenceManager: PreferenceManager
) {
    companion object {
        private const val TAG = "LabelGroupSync"
        private const val GROUP_PREFIX = "Hestia: "
        private const val BATCH_CHUNK_SIZE = 200
        private const val MIN_SYNC_INTERVAL_MS = 5000L
    }

    @Volatile
    var isSyncInProgress = false
        private set

    private var lastSyncTime = 0L

    /**
     * Main sync entry point. Computes messenger + community labels,
     * diffs against current groups, batch-writes changes.
     */
    fun performSync() {
        if (!preferenceManager.isLabelGroupSyncEnabled()) return
        if (isSyncInProgress) return

        val now = System.currentTimeMillis()
        if (now - lastSyncTime < MIN_SYNC_INTERVAL_MS) return

        isSyncInProgress = true
        try {
            lastSyncTime = now

            // 1. Load non-private contacts and compute labels
            val contacts = contactsRepo.getContacts(
                includePrivate = false,
                includeHidden = false
            )
            val ctx = ProviderContext(
                webCommunities = preferenceManager.getWebCommunities()
            )
            val allLabels = labelEngine.computeAllLabels(contacts, ctx)

            // 2. Filter to MESSENGER + COMMUNITY only, invert to label→contactIds
            val labelToContactIds = mutableMapOf<SyntheticLabel, MutableSet<String>>()
            for ((contactId, labels) in allLabels) {
                for (label in labels) {
                    if (label.source == LabelSource.MESSENGER || label.source == LabelSource.COMMUNITY) {
                        labelToContactIds.getOrPut(label) { mutableSetOf() }.add(contactId)
                    }
                }
            }

            // 3. Per writable account: sync groups
            val writableAccounts = getWritableAccounts()
            for (account in writableAccounts) {
                syncAccountGroups(account, labelToContactIds)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
        } finally {
            isSyncInProgress = false
        }
    }

    /**
     * Remove all Hestia-managed groups from all accounts.
     * Handles both prefixed ("Hestia: X") and unprefixed (synced label names) groups.
     * Called when feature is disabled.
     */
    fun removeAllHestiaGroups() {
        try {
            val cr = context.contentResolver
            val ops = ArrayList<ContentProviderOperation>()
            val syncedNames = preferenceManager.getSyncedLabelNames()

            cr.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE),
                "${ContactsContract.Groups.DELETED} = 0",
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Groups._ID)
                val titleCol = cursor.getColumnIndex(ContactsContract.Groups.TITLE)
                while (cursor.moveToNext()) {
                    val title = cursor.getString(titleCol) ?: continue
                    if (title.startsWith(GROUP_PREFIX) || title in syncedNames) {
                        val groupId = cursor.getLong(idCol)
                        ops.add(
                            ContentProviderOperation.newDelete(
                                ContactsContract.Groups.CONTENT_URI.buildUpon()
                                    .appendPath(groupId.toString())
                                    .build()
                            ).build()
                        )
                    }
                }
            }

            applyBatched(ops)
            preferenceManager.setSyncedLabelNames(emptySet())
        } catch (e: Exception) {
            Log.e(TAG, "Error removing Hestia groups", e)
        }
    }

    /**
     * Re-sync groups after the prefix setting changes.
     * Removes old-style groups and re-creates with the new naming convention.
     */
    fun resyncAfterPrefixChange() {
        if (!preferenceManager.isLabelGroupSyncEnabled()) return
        try {
            // Remove all existing managed groups (both prefixed and unprefixed)
            removeAllHestiaGroups()
            // Re-sync with the new setting
            performSync()
        } catch (e: Exception) {
            Log.e(TAG, "Error resyncing after prefix change", e)
        }
    }

    private fun syncAccountGroups(
        account: Account,
        labelToContactIds: Map<SyntheticLabel, Set<String>>
    ) {
        val cr = context.contentResolver
        val ops = ArrayList<ContentProviderOperation>()
        val withoutPrefix = preferenceManager.isLabelSyncWithoutPrefix()

        // Load existing managed groups for this account
        val existingGroups = mutableMapOf<String, Long>() // title → groupId
        cr.query(
            ContactsContract.Groups.CONTENT_URI,
            arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE),
            "${ContactsContract.Groups.ACCOUNT_NAME} = ? AND ${ContactsContract.Groups.ACCOUNT_TYPE} = ? AND ${ContactsContract.Groups.DELETED} = 0",
            arrayOf(account.name, account.type),
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(ContactsContract.Groups._ID)
            val titleCol = cursor.getColumnIndex(ContactsContract.Groups.TITLE)
            while (cursor.moveToNext()) {
                val title = cursor.getString(titleCol) ?: continue
                if (withoutPrefix) {
                    // In unprefixed mode, track all non-deleted groups
                    existingGroups[title] = cursor.getLong(idCol)
                } else {
                    if (title.startsWith(GROUP_PREFIX)) {
                        existingGroups[title] = cursor.getLong(idCol)
                    }
                }
            }
        }

        // Build raw contact lookup: contactId → rawContactIds for this account
        val rawContactMap = buildRawContactMap(account)

        val activeGroupTitles = mutableSetOf<String>()
        val syncedLabelDisplayNames = mutableSetOf<String>()

        // Per label: find/create group, diff memberships
        for ((label, contactIds) in labelToContactIds) {
            val groupTitle = if (withoutPrefix) label.displayName else "$GROUP_PREFIX${label.displayName}"
            activeGroupTitles.add(groupTitle)
            syncedLabelDisplayNames.add(label.displayName)

            val groupId = existingGroups[groupTitle]
                ?: createGroup(account, groupTitle)
                ?: continue

            // Get current members of this group (as rawContactIds)
            val currentMembers = getGroupMembers(groupId)

            // Desired members: rawContactIds belonging to this account for contacts in set
            val desiredMembers = mutableSetOf<Long>()
            for (contactId in contactIds) {
                rawContactMap[contactId]?.let { desiredMembers.addAll(it) }
            }

            // Add missing
            val toAdd = desiredMembers - currentMembers
            for (rawContactId in toAdd) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE
                        )
                        .withValue(
                            ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID,
                            groupId
                        )
                        .build()
                )
            }

            // Remove stale
            val toRemove = currentMembers - desiredMembers
            for (rawContactId in toRemove) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?",
                            arrayOf(
                                rawContactId.toString(),
                                ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE,
                                groupId.toString()
                            )
                        )
                        .build()
                )
            }
        }

        // Delete stale managed groups that have no matching label anymore
        val previousSyncedNames = preferenceManager.getSyncedLabelNames()
        for ((title, groupId) in existingGroups) {
            if (title !in activeGroupTitles) {
                // Only delete groups we manage: prefixed ones, or unprefixed ones we previously synced
                val isPrefixed = title.startsWith(GROUP_PREFIX)
                val wasSynced = title in previousSyncedNames
                if (isPrefixed || wasSynced) {
                    ops.add(
                        ContentProviderOperation.newDelete(
                            ContactsContract.Groups.CONTENT_URI.buildUpon()
                                .appendPath(groupId.toString())
                                .build()
                        ).build()
                    )
                }
            }
        }

        applyBatched(ops)
        preferenceManager.setSyncedLabelNames(syncedLabelDisplayNames)
    }

    private fun createGroup(account: Account, title: String): Long? {
        val cr = context.contentResolver
        val values = ContentValues().apply {
            put(ContactsContract.Groups.TITLE, title)
            put(ContactsContract.Groups.ACCOUNT_NAME, account.name)
            put(ContactsContract.Groups.ACCOUNT_TYPE, account.type)
            put(ContactsContract.Groups.GROUP_VISIBLE, 1)
        }
        return try {
            val uri = cr.insert(ContactsContract.Groups.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (e: Exception) {
            Log.e(TAG, "Error creating group '$title' for ${account.name}", e)
            null
        }
    }

    /**
     * Returns set of rawContactIds that are members of given group.
     */
    private fun getGroupMembers(groupId: Long): Set<Long> {
        val members = mutableSetOf<Long>()
        val cr = context.contentResolver
        cr.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?",
            arrayOf(
                ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE,
                groupId.toString()
            ),
            null
        )?.use { cursor ->
            val col = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
            while (cursor.moveToNext()) {
                members.add(cursor.getLong(col))
            }
        }
        return members
    }

    /**
     * Builds contactId → list of rawContactIds for given account.
     */
    private fun buildRawContactMap(account: Account): Map<String, List<Long>> {
        val map = mutableMapOf<String, MutableList<Long>>()
        val cr = context.contentResolver
        cr.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.CONTACT_ID),
            "${ContactsContract.RawContacts.ACCOUNT_NAME} = ? AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
            arrayOf(account.name, account.type),
            null
        )?.use { cursor ->
            val rawIdCol = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
            val contactIdCol = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
            while (cursor.moveToNext()) {
                val rawId = cursor.getLong(rawIdCol)
                val contactId = cursor.getString(contactIdCol) ?: continue
                map.getOrPut(contactId) { mutableListOf() }.add(rawId)
            }
        }
        return map
    }

    private fun getWritableAccounts(): List<Account> {
        return try {
            AccountManager.get(context).accounts.filter { account ->
                !ContactUtils.isSyncAdapterType(account.type) &&
                    !isSIMAccount(account) &&
                    !isReadOnlyAccount(account)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting writable accounts", e)
            emptyList()
        }
    }

    private fun isSIMAccount(account: Account): Boolean {
        val type = account.type.lowercase()
        return type.contains("sim") || type.contains("uicc")
    }

    private fun isReadOnlyAccount(account: Account): Boolean {
        val type = account.type.lowercase()
        return type.contains("ldap") || type.contains("directory")
    }

    private fun applyBatched(ops: ArrayList<ContentProviderOperation>) {
        if (ops.isEmpty()) return
        val cr = context.contentResolver
        try {
            for (chunk in ops.chunked(BATCH_CHUNK_SIZE)) {
                cr.applyBatch(ContactsContract.AUTHORITY, ArrayList(chunk))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error applying batch operations", e)
        }
    }
}
