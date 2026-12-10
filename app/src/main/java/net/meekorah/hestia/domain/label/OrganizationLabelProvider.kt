package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class OrganizationLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.ORGANIZATION

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        return contact.organizations
            .map { it.company.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .map { company ->
                SyntheticLabel(
                    id = "org:${company.lowercase()}",
                    displayName = company,
                    source = LabelSource.ORGANIZATION
                )
            }
    }
}
