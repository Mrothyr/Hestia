package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.util.SocialUtils

class MessengerLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.MESSENGER

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        val linkedTypes = contact.linkedAccounts.mapNotNull { it.type?.lowercase() }
        if (linkedTypes.isEmpty()) return emptyList()

        val detected = linkedMapOf<String, String>()
        for (accountType in linkedTypes) {
            for ((substring, socialId) in SocialUtils.ACCOUNT_TYPE_TO_SOCIAL_ID) {
                if (substring in accountType) {
                    detected.putIfAbsent(socialId, SocialUtils.socialIdToDisplayName(socialId))
                }
            }
        }

        return detected.map { (id, displayName) ->
            SyntheticLabel(
                id = "messenger:$id",
                displayName = displayName,
                source = LabelSource.MESSENGER,
                iconHint = "messenger:$id"
            )
        }
    }
}
