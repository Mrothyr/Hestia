package net.meekorah.hestia.data.shadow

data class ConnectorProfile(
    val label: String,
    val needsCompanion: Boolean
)

object ConnectorRegistry {

    private val profiles = mapOf(
        // Exchange — loses websites, relations, custom MIME types
        "com.microsoft.exchange" to ConnectorProfile("Exchange", needsCompanion = true),
        "com.microsoft.office.outlook" to ConnectorProfile("Outlook", needsCompanion = true),
        "com.android.exchange" to ConnectorProfile("Exchange (AOSP)", needsCompanion = true),
        "com.samsung.android.exchange" to ConnectorProfile("Exchange (Samsung)", needsCompanion = true),

        // Google — full support
        "com.google" to ConnectorProfile("Google", needsCompanion = false),

        // CardDAV — good vCard support
        "at.bitfire.davdroid" to ConnectorProfile("DAVx⁵", needsCompanion = false),
        "com.decsync.contacts" to ConnectorProfile("DecSync", needsCompanion = false),

        // Local
        "com.android.contacts" to ConnectorProfile("Local", needsCompanion = false),
        "phone" to ConnectorProfile("Local", needsCompanion = false),
        "local-phone" to ConnectorProfile("Local", needsCompanion = false)
    )

    fun getProfile(accountType: String?): ConnectorProfile {
        if (accountType.isNullOrBlank()) return ConnectorProfile("Unknown", needsCompanion = false)
        return profiles[accountType]
            ?: profiles.entries.firstOrNull { accountType.contains(it.key, ignoreCase = true) }?.value
            ?: ConnectorProfile(accountType, needsCompanion = false)
    }

    fun needsCompanion(accountType: String?): Boolean = getProfile(accountType).needsCompanion
}
