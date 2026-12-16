package net.meekorah.hestia.presentation.screens.contacts

import android.accounts.Account
import android.net.Uri
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.data.shadow.ShadowContact
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.data.backup.ContactBackupManager
import net.meekorah.hestia.data.shadow.CompanionManager
import net.meekorah.hestia.domain.label.LabelGroupSyncManager
import net.meekorah.hestia.domain.model.WebsiteEntry
import net.meekorah.hestia.domain.profile.OwnProfileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.util.Collections

class ContactsViewModel(
    private val contactsRepo: IContactsRepository,
    private val preferenceManager: PreferenceManager,
    private val context: android.content.Context,
    private val contactBackupManager: ContactBackupManager,
    private val ownProfileManager: OwnProfileManager,
    private val labelGroupSyncManager: LabelGroupSyncManager,
    private val companionManager: CompanionManager
) : ViewModel() {

    private val recentlyDeletedIds = Collections.synchronizedSet(mutableSetOf<String>())
    private var debounceJob: Job? = null
    private var isObserverRegistered = false

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleRefresh(delayMs = 400)
        }
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleRefresh(delayMs = 400)
        }
    }

    fun registerObserver() {
        if (isObserverRegistered) return
        try {
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                contentObserver
            )
            isObserverRegistered = true
        } catch (e: Exception) {
            // READ_CONTACTS permission might not be granted yet
        }
    }

    fun unregisterObserver() {
        if (!isObserverRegistered) return
        try {
            context.contentResolver.unregisterContentObserver(contentObserver)
            isObserverRegistered = false
        } catch (e: Exception) {
        }
    }

    fun scheduleRefresh(delayMs: Long = 400) {
        contactsRepo.invalidateCache()
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch(Dispatchers.IO) {
            delay(delayMs)
            fetchContactsInternal()
        }
    }

    private val _allContacts = MutableStateFlow<List<Contact>>(emptyList())
    val allContacts: StateFlow<List<Contact>> = _allContacts.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<List<Contact>>>(emptyList())
    val duplicateGroups: StateFlow<List<List<Contact>>> = _duplicateGroups.asStateFlow()

    private val _trashedContacts = MutableStateFlow<List<ShadowContact>>(emptyList())
    val trashedContacts: StateFlow<List<ShadowContact>> = _trashedContacts.asStateFlow()

    private val _isMerging = MutableStateFlow(false)
    val isMerging: StateFlow<Boolean> = _isMerging.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _standardizeProgress = MutableStateFlow<Float?>(null)
    val standardizeProgress: StateFlow<Float?> = _standardizeProgress.asStateFlow()

    private val _availableAccounts = MutableStateFlow<List<Account>>(emptyList())
    val availableAccounts = _availableAccounts.asStateFlow()

    private val _selectedAccount = MutableStateFlow<Account?>(null)
    val selectedAccount = _selectedAccount.asStateFlow()

    private val _showLocalOnly = MutableStateFlow(false)
    val showLocalOnly = _showLocalOnly.asStateFlow()

    private val _visibleAccounts = MutableStateFlow<Set<String>?>(preferenceManager.getVisibleAccounts())
    val visibleAccountsFlow = _visibleAccounts.asStateFlow()

    private val _sortOrder = MutableStateFlow(preferenceManager.getInt(PreferenceManager.KEY_CONTACT_SORT_ORDER, 0))
    val sortOrder = _sortOrder.asStateFlow()

    private val _displayOrder = MutableStateFlow(preferenceManager.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0))
    val displayOrder = _displayOrder.asStateFlow()

    private val _ownProfile = MutableStateFlow<Contact?>(null)
    val ownProfile: StateFlow<Contact?> = _ownProfile.asStateFlow()

    private val _ownProfileContactIds = MutableStateFlow<Set<String>>(emptySet())
    val ownProfileContactIds: StateFlow<Set<String>> = _ownProfileContactIds.asStateFlow()

    val filteredContacts = combine(
        _allContacts,
        _selectedAccount,
        _showLocalOnly,
        _visibleAccounts,
        _sortOrder,
        _availableAccounts
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val contacts = args[0] as List<Contact>
        val account = args[1] as Account?
        val localOnly = args[2] as Boolean
        @Suppress("UNCHECKED_CAST")
        val visibleAccounts = args[3] as Set<String>?
        val sortOrder = args[4] as Int
        @Suppress("UNCHECKED_CAST")
        val availableAccountsList = args[5] as List<Account>

        // Filter out own_profile tagged contacts from normal list
        val ownProfileIds = _ownProfileContactIds.value
        val nonProfileContacts = if (ownProfileIds.isEmpty()) contacts
            else contacts.filter { it.id !in ownProfileIds }

        val baseFiltered = when {
            localOnly -> nonProfileContacts.filter { ContactUtils.isContactLocal(it, availableAccountsList) }
            account == null -> {
                if (visibleAccounts == null) nonProfileContacts
                else nonProfileContacts.filter { contact ->
                    val isLocal = ContactUtils.isContactLocal(contact, availableAccountsList)
                    val isLocalVisible = isLocal && visibleAccounts.contains("local|local")
                    val hasVisibleAccount = contact.linkedAccounts.any { acc ->
                        if (ContactUtils.isLocalAccount(acc.type, acc.name, availableAccountsList)) {
                            visibleAccounts.contains("local|local")
                        } else {
                            visibleAccounts.contains("${acc.type}|${acc.name}")
                        }
                    }
                    val isPrimaryVisible = if (contact.accountType == null || ContactUtils.isLocalAccount(contact.accountType, contact.accountName, availableAccountsList)) {
                        visibleAccounts.contains("local|local")
                    } else {
                        visibleAccounts.contains("${contact.accountType}|${contact.accountName}")
                    }
                    isLocalVisible || hasVisibleAccount || isPrimaryVisible
                }
            }
            else -> nonProfileContacts.filter { contact ->
                (contact.accountName == account.name && contact.accountType == account.type) ||
                        contact.linkedAccounts.any { it.name == account.name && it.type == account.type }
            }
        }

        sortContacts(baseFiltered, sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val groupedContacts = combine(filteredContacts, _sortOrder) { contacts, sortOrder ->
        groupContacts(contacts, sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** All contacts ignoring account visibility (auth bypass), sorted like [filteredContacts]. */
    val unfilteredContacts = combine(_allContacts, _sortOrder) { contacts, sortOrder ->
        val ownProfileIds = _ownProfileContactIds.value
        val nonProfileContacts = if (ownProfileIds.isEmpty()) contacts
            else contacts.filter { it.id !in ownProfileIds }
        sortContacts(nonProfileContacts, sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val unfilteredGroupedContacts = combine(unfilteredContacts, _sortOrder) { contacts, sortOrder ->
        groupContacts(contacts, sortOrder)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun sortKey(contact: Contact, sortOrder: Int): String {
        val name = if (sortOrder == 1) {
            when {
                !contact.familyName.isNullOrBlank() -> contact.familyName
                !contact.givenName.isNullOrBlank() -> contact.givenName
                else -> contact.name.split(" ").lastOrNull() ?: contact.name
            }
        } else {
            when {
                !contact.givenName.isNullOrBlank() -> contact.givenName
                else -> contact.name
            }
        }
        return ContactUtils.stripTitlePrefix(name)
    }

    private fun sortContacts(contacts: List<Contact>, sortOrder: Int): List<Contact> =
        contacts.sortedBy { sortKey(it, sortOrder).lowercase() }

    /** Groups by first letter of the sort key, so section headers match the sort order. */
    private fun groupContacts(contacts: List<Contact>, sortOrder: Int): Map<Char, List<Contact>> {
        val mainGroups = contacts.groupBy { contact ->
            val firstChar = sortKey(contact, sortOrder).firstOrNull()?.uppercaseChar() ?: '#'
            if (firstChar.isLetter()) firstChar else '#'
        }

        val finalMap = linkedMapOf<Char, List<Contact>>()
        mainGroups.keys.filter { it.isLetter() }.sorted().forEach { char ->
            finalMap[char] = mainGroups.getValue(char)
        }
        mainGroups['#']?.let { finalMap['#'] = it }
        return finalMap
    }

    val contactsByNumber: StateFlow<Map<String, Contact>> = _allContacts.map { contacts ->
        val map = mutableMapOf<String, Contact>()
        for (c in contacts) {
            for (p in c.phoneNumbers) {
                ContactUtils.getLookupKeys(p).forEach { key ->
                    map.putIfAbsent(key, c)
                }
            }
        }
        map
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val contactsById: StateFlow<Map<String, Contact>> = _allContacts.map { contacts ->
        contacts.associateBy { it.id }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        fetchAccounts()
        registerObserver()
        fetchContacts()
        refreshOwnProfile()
    }

    fun fetchContacts(forceRefresh: Boolean = false) {
        if (forceRefresh) {
            contactsRepo.invalidateCache()
        }
        registerObserver()
        if (_allContacts.value.isEmpty()) {
            _isLoading.value = true
        }
        fetchContactsInternal()
        triggerLabelGroupSync()
    }

    private fun fetchContactsInternal() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = contactsRepo.getContacts()
                val filteredResult = if (recentlyDeletedIds.isEmpty()) {
                    result
                } else {
                    result.filter { !recentlyDeletedIds.contains(it.id) }
                }
                _allContacts.value = filteredResult
                _isLoading.value = false
                refreshDuplicates()
                // Sync picks up profile edits made elsewhere (other apps, account web UI);
                // hash comparison makes it a no-op when nothing changed
                if (preferenceManager.isOwnProfileSyncEnabled()) triggerProfileSync() else refreshOwnProfile()
            } catch (e: Exception) {
                _isLoading.value = false
                android.util.Log.e("ContactsVM", "Error in fetchContactsInternal", e)
            }
        }
    }

    fun refreshDuplicates() {
        viewModelScope.launch(Dispatchers.IO) {
            val dupes = contactsRepo.findDuplicates()
            _duplicateGroups.value = dupes
        }
    }

    suspend fun getFullContactById(contactId: String): Contact? {
        return withContext(Dispatchers.IO) {
            contactsRepo.getContactById(contactId)
        }
    }

    suspend fun getFullContactByNumber(number: String): Contact? {
        return withContext(Dispatchers.IO) {
            contactsRepo.getContactByNumber(number)
        }
    }

    fun refreshOwnProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _ownProfile.value = ownProfileManager.getOwnProfile()
                _ownProfileContactIds.value = ownProfileManager.getOwnProfileContactIds()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error refreshing own profile", e)
            }
        }
    }

    /** Saves the device profile, then propagates it to the tagged account copies. */
    suspend fun saveOwnProfile(contact: Contact): Boolean {
        return withContext(Dispatchers.IO) {
            val success = contactsRepo.saveOwnProfile(contact)
            if (success) {
                try {
                    ownProfileManager.performSync()
                } catch (e: Exception) {
                    android.util.Log.e("ContactsVM", "Error syncing profile after save", e)
                }
                _ownProfile.value = ownProfileManager.getOwnProfile()
                _ownProfileContactIds.value = ownProfileManager.getOwnProfileContactIds()
                scheduleRefresh(delayMs = 500)
            }
            success
        }
    }

    suspend fun getProfileSyncAccounts(): List<Account> =
        withContext(Dispatchers.IO) { ownProfileManager.getSyncTargetAccounts() }

    fun triggerProfileSync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                ownProfileManager.performSync()
                refreshOwnProfile()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error syncing profile", e)
            }
        }
    }

    fun triggerLabelGroupSync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                labelGroupSyncManager.performSync()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error syncing label groups", e)
            }
        }
    }

    fun fetchAccounts() {
        viewModelScope.launch(Dispatchers.IO) {
            _availableAccounts.value = contactsRepo.getAvailableAccounts()
        }
    }

    fun selectAccount(account: Account?) {
        _selectedAccount.value = account
        if (account != null) {
            _showLocalOnly.value = false
        }
    }

    fun setShowLocalOnly(show: Boolean) {
        _showLocalOnly.value = show
        if (show) {
            _selectedAccount.value = null
        }
    }

    fun setVisibleAccounts(accounts: Set<String>?) {
        if (accounts == null) {
            preferenceManager.setString(PreferenceManager.KEY_VISIBLE_ACCOUNTS, null)
        } else {
            preferenceManager.setVisibleAccounts(accounts)
        }
        _visibleAccounts.value = accounts
    }

    fun setSortOrder(order: Int) {
        preferenceManager.setInt(PreferenceManager.KEY_CONTACT_SORT_ORDER, order)
        _sortOrder.value = order
    }

    fun setDisplayOrder(order: Int) {
        preferenceManager.setInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, order)
        _displayOrder.value = order
    }

    fun toggleFavorite(contact: Contact) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val newFavStatus = !contact.isFavorite

                withContext(Dispatchers.Main) {
                    _allContacts.value = _allContacts.value.map {
                        if (it.id == contact.id) it.copy(isFavorite = newFavStatus) else it
                    }
                }

                contactsRepo.toggleFavorite(contact.id, newFavStatus)

                val currentOrder = preferenceManager.getFavoritesOrder().toMutableList()
                if (newFavStatus) {
                    if (!currentOrder.contains(contact.id)) {
                        currentOrder.add(contact.id)
                        preferenceManager.setFavoritesOrder(currentOrder)
                    }
                } else {
                    if (currentOrder.contains(contact.id)) {
                        currentOrder.remove(contact.id)
                        preferenceManager.setFavoritesOrder(currentOrder)
                    }
                }

                // Delay refresh to let ContentProvider commit the STARRED update
                delay(500)
                contactsRepo.invalidateCache()
                fetchContactsInternal()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error toggling favorite", e)
            }
        }
    }

    suspend fun saveContact(contact: Contact, companionWebsites: List<WebsiteEntry> = emptyList()): Boolean {
        return withContext(Dispatchers.IO) {
            val isNew = contact.id.isEmpty() || contact.id == "0" || contact.id == "null"
            val (success, savedId) = contactsRepo.saveContactWithResult(contact)
            if (success) {
                preferenceManager.setString(PreferenceManager.KEY_LAST_USED_ACCOUNT_NAME, contact.accountName)
                preferenceManager.setString(PreferenceManager.KEY_LAST_USED_ACCOUNT_TYPE, contact.accountType)

                val finalId = savedId ?: contact.id
                if (companionWebsites.isNotEmpty()) {
                    try {
                        companionManager.ensureCompanion(finalId, companionWebsites)
                    } catch (e: Exception) {
                        android.util.Log.w("ContactsVM", "Companion save failed", e)
                    }
                }

                val updatedContact = contact.copy(id = finalId)

                withContext(Dispatchers.Main) {
                    val currentList = _allContacts.value
                    if (isNew) {
                        _allContacts.value = listOf(updatedContact) + currentList.filter { it.id != finalId }
                    } else {
                        _allContacts.value = currentList.map {
                            if (it.id == contact.id || it.id == finalId) updatedContact else it
                        }
                    }
                }
                triggerAutoBackup()
                scheduleRefresh(delayMs = 500)
            }
            success
        }
    }

    private fun triggerAutoBackup() {
        if (preferenceManager.isContactAutoExportEnabled()) {
            try {
                contactBackupManager.exportAutomatic(context)
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Automatic contact backup failed", e)
            }
        }
    }

    fun getLastUsedAccount(): Account? {
        val name = preferenceManager.getString(PreferenceManager.KEY_LAST_USED_ACCOUNT_NAME, null)
        val type = preferenceManager.getString(PreferenceManager.KEY_LAST_USED_ACCOUNT_TYPE, null)
        return if (name != null && type != null) {
            Account(name, type)
        } else {
            null
        }
    }

    fun fetchTrashedContacts() {
        viewModelScope.launch(Dispatchers.IO) {
            _trashedContacts.value = contactsRepo.getTrashedContacts()
        }
    }

    fun restoreTrashedContact(rawContactId: Long, onDone: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            contactsRepo.restoreTrashedContact(rawContactId)
            _trashedContacts.value = contactsRepo.getTrashedContacts()
            fetchContacts()
            triggerAutoBackup()
            withContext(Dispatchers.Main) {
                onDone?.invoke()
            }
        }
    }

    fun permanentlyDeleteTrashedContact(rawContactId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contactsRepo.permanentlyDeleteTrashedContact(rawContactId)
            _trashedContacts.value = contactsRepo.getTrashedContacts()
        }
    }

    fun emptyTrash(onDone: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            contactsRepo.emptyTrash()
            _trashedContacts.value = emptyList()
            withContext(Dispatchers.Main) {
                onDone?.invoke()
            }
        }
    }

    fun deleteContact(contactId: String) {
        if (contactId.isBlank() || contactId == "0" || contactId == "null") {
            android.util.Log.w("ContactsVM", "Ignored deleteContact for invalid ID: ''")
            return
        }
        recentlyDeletedIds.add(contactId)
        _allContacts.value = _allContacts.value.filter { it.id != contactId && !recentlyDeletedIds.contains(it.id) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (preferenceManager.isContactsTrashEnabled()) {
                    val fullContact = contactsRepo.getContactById(contactId)
                    if (fullContact != null) {
                        contactsRepo.trashContact(fullContact)
                    }
                }
                val currentOrder = preferenceManager.getFavoritesOrder().toMutableList()
                if (currentOrder.contains(contactId)) {
                    currentOrder.remove(contactId)
                    preferenceManager.setFavoritesOrder(currentOrder)
                }

                contactsRepo.deleteContact(contactId)
                triggerAutoBackup()

                viewModelScope.launch {
                    delay(5000)
                    recentlyDeletedIds.remove(contactId)
                }

                fetchTrashedContacts()
                scheduleRefresh(delayMs = 600)
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error deleting contact", e)
            }
        }
    }

    fun deleteContacts(contactIds: List<String>) {
        val idSet = contactIds.filter { it.isNotBlank() && it != "0" && it != "null" }.toSet()
        if (idSet.isEmpty()) return
        recentlyDeletedIds.addAll(idSet)
        _allContacts.value = _allContacts.value.filter { it.id !in idSet && !recentlyDeletedIds.contains(it.id) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (preferenceManager.isContactsTrashEnabled()) {
                    for (id in contactIds) {
                        val fullContact = contactsRepo.getContactById(id) ?: continue
                        contactsRepo.trashContact(fullContact)
                    }
                }
                contactsRepo.deleteContacts(contactIds)
                triggerAutoBackup()

                val currentOrder = preferenceManager.getFavoritesOrder().toMutableList()
                var changed = false
                contactIds.forEach { id ->
                    if (currentOrder.contains(id)) {
                        currentOrder.remove(id)
                        changed = true
                    }
                }
                if (changed) {
                    preferenceManager.setFavoritesOrder(currentOrder)
                }

                viewModelScope.launch {
                    delay(5000)
                    recentlyDeletedIds.removeAll(idSet)
                }

                fetchTrashedContacts()
                scheduleRefresh(delayMs = 600)
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error deleting contacts", e)
            }
        }
    }

    fun moveContacts(contactIds: List<String>, account: Account?) {
        val idSet = contactIds.toSet()
        _allContacts.value = _allContacts.value.map { contact ->
            if (contact.id in idSet) {
                contact.copy(accountName = account?.name, accountType = account?.type)
            } else contact
        }
        viewModelScope.launch(Dispatchers.IO) {
            contactsRepo.moveContacts(contactIds, account?.name, account?.type)
            scheduleRefresh(delayMs = 600)
        }
    }

    fun findDuplicates(onResult: (List<List<Contact>>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val duplicates = contactsRepo.findDuplicates()
            withContext(Dispatchers.Main) {
                onResult(duplicates)
            }
        }
    }

    fun mergeContacts(targetId: String, sourceIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            _isMerging.value = true
            try {
                contactsRepo.mergeContacts(targetId, sourceIds)
                fetchContacts()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error merging contacts", e)
            } finally {
                _isMerging.value = false
            }
        }
    }

    fun mergeDuplicateGroup(primaryId: String, sourceIds: List<String>) {
        mergeContacts(primaryId, sourceIds)
    }

    fun mergeAllDuplicates() {
        viewModelScope.launch(Dispatchers.IO) {
            _isMerging.value = true
            try {
                val currentDupes = contactsRepo.findDuplicates()
                for (group in currentDupes) {
                    if (!isActive) break
                    if (group.size > 1) {
                        try {
                            val primary = group.first()
                            val sources = group.drop(1).map { it.id }
                            contactsRepo.mergeContacts(primary.id, sources)
                        } catch (e: Exception) {
                            android.util.Log.e("ContactsVM", "Error merging group", e)
                        }
                        kotlinx.coroutines.delay(40)
                    }
                }
                _duplicateGroups.value = emptyList()
                fetchContacts()
            } catch (e: Exception) {
                android.util.Log.e("ContactsVM", "Error merging all duplicates", e)
            } finally {
                _isMerging.value = false
            }
        }
    }

    fun dismissDuplicateGroup(group: List<Contact>) {
        val groupIds = group.map { it.id }.toSet()
        _duplicateGroups.value = _duplicateGroups.value.filter { g ->
            g.map { it.id }.toSet() != groupIds
        }
    }

    fun moveContactsToStorage(contactIds: List<String>, accountName: String?, accountType: String?, onComplete: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            contactsRepo.moveContacts(contactIds, accountName, accountType)
            fetchContacts()
            _isLoading.value = false
            withContext(Dispatchers.Main) {
                onComplete?.invoke()
            }
        }
    }

    fun setCustomRingtone(contactId: String, ringtoneUri: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            contactsRepo.setCustomRingtone(contactId, ringtoneUri)
        }
    }

    fun formatAllPhoneNumbers() {
        viewModelScope.launch(Dispatchers.IO) {
            _standardizeProgress.value = 0f
            contactsRepo.formatAllPhoneNumbers { current, total ->
                _standardizeProgress.value = if (total > 0) current.toFloat() / total else 1f
            }
            fetchContacts()
            _standardizeProgress.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        debounceJob?.cancel()
        unregisterObserver()
    }
}
