package net.meekorah.hestia.domain.`interface`

import android.accounts.Account
import net.meekorah.hestia.data.shadow.ShadowContact
import net.meekorah.hestia.domain.model.Contact

interface IContactsRepository {
    fun getContacts(): List<Contact>
    fun getContactById(contactId: String): Contact?
    fun getContactByNumber(number: String): Contact?
    fun toggleFavorite(contactId: String, isFavorite: Boolean)
    fun saveContact(contact: Contact): Boolean
    fun saveContactWithResult(contact: Contact): Pair<Boolean, String?> = Pair(saveContact(contact), null)
    fun deleteContact(contactId: String)
    fun deleteContacts(contactIds: List<String>)
    fun moveContacts(contactIds: List<String>, accountName: String?, accountType: String?)
    fun getAvailableAccounts(): List<Account>
    fun findDuplicates(): List<List<Contact>>
    fun mergeContacts(targetContactId: String, sourceContactIds: List<String>)
    fun setCustomRingtone(contactId: String, ringtoneUri: String?)
    fun formatAllPhoneNumbers(onProgress: ((current: Int, total: Int) -> Unit)? = null)
    fun saveNormalizedNumbers(contactId: String, oldToNew: Map<String, String>)

    fun getTrashedContacts(): List<ShadowContact>
    fun trashContact(contact: Contact): Boolean
    fun restoreTrashedContact(rawContactId: Long): Boolean
    fun permanentlyDeleteTrashedContact(rawContactId: Long)
    fun emptyTrash()
    fun pruneOldTrash()
    fun invalidateCache() {}

    // Own profile
    fun getOwnProfile(): Contact?
    fun saveOwnProfile(contact: Contact): Boolean
    fun getOwnProfileContactIds(): Set<String>
}
