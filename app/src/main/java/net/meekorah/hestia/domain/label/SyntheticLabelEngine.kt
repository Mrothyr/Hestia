package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.TagOverride

class SyntheticLabelEngine(private val providers: List<SyntheticLabelProvider>) {

    fun computeLabelsForContact(contact: Contact, ctx: ProviderContext): List<SyntheticLabel> {
        return providers.flatMap { it.computeLabels(contact, ctx) }
    }

    fun computeLabelsForContact(
        contact: Contact,
        ctx: ProviderContext,
        overrides: Map<String, TagOverride>
    ): List<SyntheticLabel> {
        return applyOverrides(computeLabelsForContact(contact, ctx), overrides)
    }

    fun computeAllLabels(
        contacts: List<Contact>,
        ctx: ProviderContext
    ): Map<String, List<SyntheticLabel>> {
        return contacts.associate { contact ->
            contact.id to computeLabelsForContact(contact, ctx)
        }
    }

    fun computeAllLabels(
        contacts: List<Contact>,
        ctx: ProviderContext,
        overrides: Map<String, TagOverride>
    ): Map<String, List<SyntheticLabel>> {
        return contacts.associate { contact ->
            contact.id to computeLabelsForContact(contact, ctx, overrides)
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

    fun getAvailableLabels(
        contacts: List<Contact>,
        ctx: ProviderContext,
        overrides: Map<String, TagOverride>
    ): List<SyntheticLabel> {
        return contacts
            .flatMap { computeLabelsForContact(it, ctx, overrides) }
            .distinctBy { it.id }
            .sortedWith(compareBy({ it.source.ordinal }, { it.displayName.lowercase() }))
    }

    private fun applyOverrides(
        labels: List<SyntheticLabel>,
        overrides: Map<String, TagOverride>
    ): List<SyntheticLabel> {
        if (overrides.isEmpty()) return labels
        return labels.mapNotNull { label ->
            val override = overrides[label.id]
            when {
                override == null -> label
                override.hidden -> null
                override.displayName != null -> label.copy(displayName = override.displayName)
                else -> label
            }
        }
    }
}
