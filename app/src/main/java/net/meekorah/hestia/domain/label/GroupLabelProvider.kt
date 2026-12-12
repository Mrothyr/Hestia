package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class GroupLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.GROUP

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        return contact.groups
            .filter { it.isNotBlank() }
            .distinct()
            .map { group ->
                val normalized = group.lowercase().replace(Regex("[^a-z0-9]"), "")
                SyntheticLabel(
                    id = "group:$normalized",
                    displayName = group,
                    source = LabelSource.GROUP
                )
            }
    }
}
