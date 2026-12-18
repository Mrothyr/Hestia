package net.meekorah.hestia.domain.profile

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.util.PreferenceManager

class OwnProfileManager(
    private val context: Context,
    private val contactsRepo: IContactsRepository,
    private val preferenceManager: PreferenceManager
) {
    companion object {
        private const val TAG = "OwnProfileManager"
        private const val SOURCE_KEY_PROFILE = "system_profile"
        private const val GROUP_TITLE = "own_profile"
        private const val NOTE_TOKEN = "[own_profile]"
    }

    @Volatile
    var isSyncInProgress = false
        private set

    /**
     * Returns the own profile Contact if available, or null.
     */
    fun getOwnProfile(): Contact? {
        if (!preferenceManager.isOwnProfileSyncEnabled()) return null
        return try {
            contactsRepo.getOwnProfile()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting own profile", e)
            null
        }
    }

    /**
     * Returns contact IDs that are tagged as own_profile across accounts.
     * Used to filter them from normal contact list.
     */
    fun getOwnProfileContactIds(): Set<String> {
        return try {
            contactsRepo.getOwnProfileContactIds()
        } catch (e: Exception) {
            Log.e(TAG, "Error getting own profile contact IDs", e)
            emptySet()
        }
    }

    /**
     * Main sync entry point. Bidirectional sync between system profile and tagged contacts.
     *
     * Algorithm:
     * 1. Read system profile → compute hash
     * 2. Per writable account: find tagged contact → compute hash
     * 3. Load stored hashes from Room
     * 4. Compare: who actually changed? (hash != stored)
     * 5. Determine winner (last-edit-wins if multiple diverge)
     * 6. Write winner to all divergent targets
     * 7. Update all hashes → next observer trigger finds no change → no loop
     */
    fun performSync() {
        if (!preferenceManager.isOwnProfileSyncEnabled()) return
        if (isSyncInProgress) return

        isSyncInProgress = true
        try {
            val systemProfile = contactsRepo.getOwnProfile()
            val systemHash = systemProfile?.let { ProfileContentHasher.computeHash(it) } ?: ""

            val storedStates = preferenceManager.getProfileSyncStates()
            val storedProfileHash = storedStates[SOURCE_KEY_PROFILE]?.contentHash ?: ""

            val profileChanged = systemHash.isNotEmpty() && systemHash != storedProfileHash

            // Find tagged contacts in writable accounts
            val writableAccounts = getWritableAccounts()
            data class AccountSource(
                val account: Account,
                val contact: Contact?,
                val hash: String,
                val sourceKey: String,
                val changed: Boolean
            )

            val accountSources = writableAccounts.map { account ->
                val sourceKey = "account:${account.type}|${account.name}"
                val taggedContact = findTaggedContact(account)
                val hash = taggedContact?.let { ProfileContentHasher.computeHash(it) } ?: ""
                val storedHash = storedStates[sourceKey]?.contentHash ?: ""
                val changed = hash.isNotEmpty() && hash != storedHash
                AccountSource(account, taggedContact, hash, sourceKey, changed)
            }

            // Determine winner
            val changedSources = mutableListOf<Pair<String, Contact>>()
            if (profileChanged && systemProfile != null) {
                changedSources.add(SOURCE_KEY_PROFILE to systemProfile)
            }
            accountSources.filter { it.changed && it.contact != null }.forEach {
                changedSources.add(it.sourceKey to it.contact!!)
            }

            if (changedSources.isEmpty()) {
                // No changes detected, but if system profile exists and no tags exist yet,
                // create initial tags
                if (systemProfile != null && accountSources.all { it.contact == null }) {
                    createInitialTags(systemProfile, writableAccounts)
                    saveHash(SOURCE_KEY_PROFILE, systemHash)
                }
                return
            }

            // Last-edit-wins: use system profile if it changed, otherwise first changed account
            val winner = if (profileChanged && systemProfile != null) {
                systemProfile
            } else {
                changedSources.first().second
            }

            val winnerHash = ProfileContentHasher.computeHash(winner)

            // Write winner to system profile if it wasn't the winner source
            if (!profileChanged || changedSources.size > 1) {
                writeToSystemProfile(winner)
            }

            // Write winner to all accounts that don't match
            for (source in accountSources) {
                if (source.hash != winnerHash) {
                    writeToAccountContact(winner, source.account)
                }
            }

            // Store hashes of what was actually persisted (re-read), not the winner hash:
            // if the provider normalizes a field differently, the next run must not see
            // a phantom change — that would trigger an endless write/observe loop.
            val persistedProfile = contactsRepo.getOwnProfile()
            saveHash(SOURCE_KEY_PROFILE, persistedProfile?.let { ProfileContentHasher.computeHash(it) } ?: winnerHash)
            accountSources.forEach { source ->
                val persisted = findTaggedContact(source.account)
                saveHash(source.sourceKey, persisted?.let { ProfileContentHasher.computeHash(it) } ?: winnerHash)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
        } finally {
            isSyncInProgress = false
        }
    }

    /** Accounts that receive a tagged copy of the profile. */
    fun getSyncTargetAccounts(): List<Account> = getWritableAccounts()

    private fun getWritableAccounts(): List<Account> {
        return try {
            val accounts = AccountManager.get(context).accounts
            accounts.filter { account ->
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

    /**
     * Find a contact tagged with own_profile in a specific account.
     */
    private fun findTaggedContact(account: Account): Contact? {
        try {
            // First check group membership
            val groupId = findOrCreateOwnProfileGroup(account, createIfMissing = false)
            if (groupId != null) {
                val contactId = findContactInGroup(groupId)
                if (contactId != null) {
                    return contactsRepo.getContactById(contactId)?.copy(isOwnProfile = true)
                }
            }

            // Fallback: check note token
            val cr = context.contentResolver
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.RAW_CONTACT_ID),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.Data.DATA1} LIKE ? AND ${ContactsContract.RawContacts.ACCOUNT_NAME} = ? AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} = ?",
                arrayOf(
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                    "%$NOTE_TOKEN%",
                    account.name,
                    account.type
                ),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val contactId = cursor.getString(0)
                    if (contactId != null) {
                        return contactsRepo.getContactById(contactId)?.copy(isOwnProfile = true)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding tagged contact for ${account.name}", e)
        }
        return null
    }

    private fun findContactInGroup(groupId: Long): String? {
        val cr = context.contentResolver
        cr.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID} = ?",
            arrayOf(
                ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE,
                groupId.toString()
            ),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0)
            }
        }
        return null
    }

    private fun findOrCreateOwnProfileGroup(account: Account, createIfMissing: Boolean = true): Long? {
        val cr = context.contentResolver

        // Find existing
        cr.query(
            ContactsContract.Groups.CONTENT_URI,
            arrayOf(ContactsContract.Groups._ID),
            "${ContactsContract.Groups.TITLE} = ? AND ${ContactsContract.Groups.ACCOUNT_NAME} = ? AND ${ContactsContract.Groups.ACCOUNT_TYPE} = ? AND ${ContactsContract.Groups.DELETED} = 0",
            arrayOf(GROUP_TITLE, account.name, account.type),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getLong(0)
            }
        }

        if (!createIfMissing) return null

        // Create new group
        val values = ContentValues().apply {
            put(ContactsContract.Groups.TITLE, GROUP_TITLE)
            put(ContactsContract.Groups.ACCOUNT_NAME, account.name)
            put(ContactsContract.Groups.ACCOUNT_TYPE, account.type)
            put(ContactsContract.Groups.GROUP_VISIBLE, 0)
        }

        return try {
            val uri = cr.insert(ContactsContract.Groups.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (e: Exception) {
            Log.e(TAG, "Error creating own_profile group for ${account.name}", e)
            null
        }
    }

    private fun createInitialTags(profile: Contact, accounts: List<Account>) {
        for (account in accounts) {
            try {
                writeToAccountContact(profile, account)
            } catch (e: Exception) {
                Log.e(TAG, "Error creating initial tag for ${account.name}", e)
            }
        }
    }

    private fun writeToSystemProfile(source: Contact) {
        val ok = contactsRepo.saveOwnProfile(
            source.copy(notes = stripOwnProfileToken(source.notes), isOwnProfile = true)
        )
        if (!ok) Log.e(TAG, "Writing system profile failed")
    }

    private fun writeToAccountContact(source: Contact, account: Account) {
        try {
            val cr = context.contentResolver
            val existingContact = findTaggedContact(account)

            if (existingContact != null) {
                // Update existing tagged contact
                updateTaggedContact(existingContact, source)
            } else {
                // Create new tagged contact in account
                createTaggedContact(source, account)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error writing to account contact ${account.name}", e)
        }
    }

    private fun createTaggedContact(source: Contact, account: Account) {
        val cr = context.contentResolver
        val ops = ArrayList<ContentProviderOperation>()

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, account.name)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, account.type)
                .build()
        )

        // Tag: group membership, or note token as fallback
        val groupId = findOrCreateOwnProfileGroup(account)
        val cleanNotes = stripOwnProfileToken(source.notes)
        val notes = if (groupId != null) cleanNotes
            else listOfNotNull(cleanNotes, NOTE_TOKEN).joinToString(" ")

        ContactDataRows.build(source, notes, context = context, normalizePhones = preferenceManager.isPhoneNormalizationEnabled()).forEach { values ->
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValues(values)
                    .build()
            )
        }

        if (groupId != null) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, groupId)
                    .build()
            )
        }

        try {
            cr.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating tagged contact for ${account.name}", e)
        }
    }

    private fun updateTaggedContact(existing: Contact, source: Contact) {
        try {
            // Use the standard saveContact mechanism with updated data
            val updated = existing.copy(
                name = source.name,
                givenName = source.givenName,
                familyName = source.familyName,
                middleName = source.middleName,
                prefix = source.prefix,
                suffix = source.suffix,
                nickname = source.nickname,
                phones = source.phones,
                phoneNumbers = source.phoneNumbers,
                emailEntries = source.emailEntries,
                emails = source.emails,
                addressEntries = source.addressEntries,
                addresses = source.addresses,
                organizations = source.organizations,
                websites = source.websites,
                events = source.events,
                relations = source.relations,
                notes = preserveOwnProfileToken(existing.notes, source.notes),
                isOwnProfile = false
            )
            contactsRepo.saveContact(updated)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating tagged contact ${existing.id}", e)
        }
    }

    /**
     * Preserve [own_profile] token when updating notes.
     */
    private fun preserveOwnProfileToken(existingNotes: String?, newNotes: String?): String? {
        val hadToken = existingNotes?.contains(NOTE_TOKEN) == true
        val cleanNew = newNotes?.replace(NOTE_TOKEN, "")?.trim()
        return if (hadToken) {
            if (cleanNew.isNullOrBlank()) NOTE_TOKEN
            else "$cleanNew $NOTE_TOKEN"
        } else {
            cleanNew
        }
    }

    /**
     * Strip [own_profile] token for display.
     */
    fun stripOwnProfileToken(notes: String?): String? {
        if (notes == null) return null
        val stripped = notes.replace(NOTE_TOKEN, "").trim()
        return stripped.ifBlank { null }
    }

    private fun saveHash(sourceKey: String, hash: String) {
        preferenceManager.setProfileSyncState(sourceKey, hash)
    }
}
