package net.meekorah.hestia.domain.`interface`

import android.accounts.Account
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.data.db.TrashedContactEntity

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

    fun getTrashedContacts(): List<TrashedContactEntity>
    fun restoreTrashedContact(localId: Long): Boolean
    fun permanentlyDeleteTrashedContact(localId: Long)
    fun emptyTrash()
    fun pruneOldTrash()
    fun invalidateCache() {}

    // Own profile
    fun getOwnProfile(): Contact?
    fun getOwnProfileContactIds(): Set<String>
}
