package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class MessengerLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.MESSENGER

    private val accountTypeToMessenger = mapOf(
        "whatsapp" to "WhatsApp",
        "telegram" to "Telegram",
        "securesms" to "Signal",
        "signal" to "Signal",
        "viber" to "Viber",
        "skype" to "Skype"
    )

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        val linkedTypes = contact.linkedAccounts.mapNotNull { it.type?.lowercase() }
        if (linkedTypes.isEmpty()) return emptyList()

        val detected = linkedMapOf<String, String>() // id -> displayName
        for (accountType in linkedTypes) {
            for ((substring, displayName) in accountTypeToMessenger) {
                if (substring in accountType) {
                    detected.putIfAbsent(displayName.lowercase(), displayName)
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
