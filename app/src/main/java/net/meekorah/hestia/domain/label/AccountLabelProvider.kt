package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class AccountLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.ACCOUNT

    private val typeSubstringDisplayNames = listOf(
        "whatsapp" to "WhatsApp",
        "telegram" to "Telegram",
        "xiaomi" to "Mi Account",
        "sim" to "SIM",
    )

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        val accName = contact.accountName
        val accType = contact.accountType
        if (accName.isNullOrBlank()) return emptyList()

        val displayName = resolveDisplayName(accName, accType ?: "")
        return listOf(
            SyntheticLabel(
                id = "account:${accType}|${accName}",
                displayName = displayName,
                source = LabelSource.ACCOUNT
            )
        )
    }

    private fun resolveDisplayName(name: String, type: String): String {
        val typeLower = type.lowercase()
        for ((substring, display) in typeSubstringDisplayNames) {
            if (substring in typeLower) return display
        }
        return name
    }
}
