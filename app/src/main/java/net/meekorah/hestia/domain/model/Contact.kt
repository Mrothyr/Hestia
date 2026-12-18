package net.meekorah.hestia.domain.model

import android.provider.ContactsContract
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import net.meekorah.hestia.util.ContactUtils

@Immutable
@Serializable
data class ContactEvent(
    val type: Int,
    val label: String?,
    val date: String
)

@Immutable
@Serializable
data class PhoneNumberEntry(
    val number: String,
    val type: Int = 2,
    val label: String? = null
)

@Immutable
@Serializable
data class EmailEntry(
    val address: String,
    val type: Int = 1,
    val label: String? = null
)

@Immutable
@Serializable
data class AccountEntry(
    val name: String?,
    val type: String?
)

@Immutable
@Serializable
data class OrganizationEntry(
    val company: String,
    val title: String? = null,
    val department: String? = null
)

@Immutable
@Serializable
data class WebsiteEntry(
    val url: String,
    val type: Int = ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE,
    val label: String? = null
)

@Immutable
@Serializable
data class RelationEntry(
    val name: String,
    val type: Int = ContactsContract.CommonDataKinds.Relation.TYPE_FRIEND,
    val label: String? = null
)

@Immutable
@Serializable
data class PostalAddressEntry(
    val address: String,
    val type: Int = ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME,
    val label: String? = null,
    val street: String? = null,
    val city: String? = null,
    val region: String? = null,
    val postcode: String? = null,
    val country: String? = null
)

@Immutable
@Serializable
data class Contact(
    val id: String,
    val name: String,
    val prefix: String? = null,
    val givenName: String? = null,
    val middleName: String? = null,
    val familyName: String? = null,
    val suffix: String? = null,
    val nickname: String? = null,
    val phoneNumbers: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val phones: List<PhoneNumberEntry> = emptyList(),
    val emailEntries: List<EmailEntry> = emptyList(),
    val addresses: List<String> = emptyList(),
    val addressEntries: List<PostalAddressEntry> = emptyList(),
    val events: List<ContactEvent> = emptyList(),
    val organizations: List<OrganizationEntry> = emptyList(),
    val websites: List<WebsiteEntry> = emptyList(),
    val relations: List<RelationEntry> = emptyList(),
    val photoUri: String? = null,
    val isFavorite: Boolean = false,
    val customRingtone: String? = null,
    val accountName: String? = null,
    val accountType: String? = null,
    val isOwnProfile: Boolean = false,
    val notes: String? = null,
    val linkedAccounts: List<AccountEntry> = emptyList(),
    val groups: List<String> = emptyList()
) {
    val formattedDisplayName: String
        get() {
            val sanitized = ContactUtils.sanitizeStructuredName(
                prefix = prefix,
                givenName = givenName,
                middleName = middleName,
                familyName = familyName,
                suffix = suffix,
                fallbackFullName = name.takeIf { it.isValidContactName() }
            )
            return if (sanitized.fullName.isValidContactName()) {
                sanitized.fullName
            } else if (name.isValidContactName()) {
                ContactUtils.collapseAdjacentDuplicateTokens(name)
            } else if (!nickname.isNullOrBlank()) {
                nickname
            } else if (emails.isNotEmpty()) {
                emails.first()
            } else if (emailEntries.isNotEmpty()) {
                emailEntries.first().address
            } else if (phoneNumbers.isNotEmpty()) {
                phoneNumbers.first()
            } else {
                name.ifBlank { SENTINEL_UNNAMED }
            }
        }

    companion object {
        const val SENTINEL_UNNAMED = "Unnamed"
        const val SENTINEL_UNKNOWN = "Unknown"

        private val SENTINELS_LOWER = setOf("unnamed", "unknown")

        fun String?.isSentinelOrBlank(): Boolean =
            this.isNullOrBlank() || this.trim().lowercase() in SENTINELS_LOWER

        fun String?.isValidContactName(): Boolean =
            !isSentinelOrBlank()
    }
}
