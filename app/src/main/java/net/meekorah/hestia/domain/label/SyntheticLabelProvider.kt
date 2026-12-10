package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.WebCommunity

data class ProviderContext(
    val webCommunities: List<WebCommunity> = emptyList()
)

interface SyntheticLabelProvider {
    val source: LabelSource
    fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel>
}
