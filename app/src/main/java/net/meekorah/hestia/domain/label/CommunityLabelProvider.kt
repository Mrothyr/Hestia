package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.WebCommunityUtils

class CommunityLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.COMMUNITY

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        if (context.webCommunities.isEmpty()) return emptyList()

        val matches = WebCommunityUtils.getMatchedCommunities(contact, context.webCommunities)
        return matches.map { match ->
            val nameNormalized = match.community.name.lowercase().replace(Regex("[^a-z0-9]"), "")
            SyntheticLabel(
                id = "community:$nameNormalized",
                displayName = match.community.name,
                source = LabelSource.COMMUNITY,
                iconHint = "community_favicon:${match.faviconUrl}"
            )
        }.distinctBy { it.id }
    }
}
