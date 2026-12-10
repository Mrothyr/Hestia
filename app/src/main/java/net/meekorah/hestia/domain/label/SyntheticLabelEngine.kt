package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class SyntheticLabelEngine(private val providers: List<SyntheticLabelProvider>) {

    fun computeLabelsForContact(contact: Contact, ctx: ProviderContext): List<SyntheticLabel> {
        return providers.flatMap { it.computeLabels(contact, ctx) }
    }

    fun computeAllLabels(
        contacts: List<Contact>,
        ctx: ProviderContext
    ): Map<String, List<SyntheticLabel>> {
        return contacts.associate { contact ->
            contact.id to computeLabelsForContact(contact, ctx)
        }
    }

    fun getAvailableLabels(
        contacts: List<Contact>,
        ctx: ProviderContext
    ): List<SyntheticLabel> {
        return contacts
            .flatMap { computeLabelsForContact(it, ctx) }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.source.ordinal }, { it.displayName.lowercase() }))
    }
}
