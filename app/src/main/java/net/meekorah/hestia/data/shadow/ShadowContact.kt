package net.meekorah.hestia.data.shadow

import net.meekorah.hestia.domain.model.Contact

data class ShadowContact(
    val rawContactId: Long,
    val contactId: String? = null,
    val tags: List<String> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
    val contact: Contact,
    val createdAt: Long? = null,
    val claimants: Set<String> = emptySet()
)
