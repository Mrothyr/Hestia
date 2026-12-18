package net.meekorah.hestia.data.shadow

import net.meekorah.hestia.domain.model.Contact

data class ConnectorProfile(
    val label: String,
    val needsCompanion: Boolean,
    val photoMaxSize: Int = 0
)

object ConnectorRegistry {

    private val profiles = mapOf(
        // Exchange — loses websites, relations, custom MIME types; photo ~48KB limit
        "com.microsoft.exchange" to ConnectorProfile("Exchange", needsCompanion = true, photoMaxSize = 256),
        "com.microsoft.office.outlook" to ConnectorProfile("Outlook", needsCompanion = true, photoMaxSize = 256),
        "com.android.exchange" to ConnectorProfile("Exchange (AOSP)", needsCompanion = true, photoMaxSize = 256),
        "com.samsung.android.exchange" to ConnectorProfile("Exchange (Samsung)", needsCompanion = true, photoMaxSize = 256),

        // Google — downsizes to 720×720
        "com.google" to ConnectorProfile("Google", needsCompanion = false, photoMaxSize = 720),

        // CardDAV — varies by server
        "at.bitfire.davdroid" to ConnectorProfile("DAVx⁵", needsCompanion = false, photoMaxSize = 512),
        "com.decsync.contacts" to ConnectorProfile("DecSync", needsCompanion = false, photoMaxSize = 512),

        // Local — no sync, full res
        "com.android.contacts" to ConnectorProfile("Local", needsCompanion = false),
        "phone" to ConnectorProfile("Local", needsCompanion = false),
        "local-phone" to ConnectorProfile("Local", needsCompanion = false)
    )

    fun getProfile(accountType: String?): ConnectorProfile {
        if (accountType.isNullOrBlank()) return ConnectorProfile(Contact.SENTINEL_UNKNOWN, needsCompanion = false)
        return profiles[accountType]
            ?: profiles.entries.firstOrNull { accountType.contains(it.key, ignoreCase = true) }?.value
            ?: ConnectorProfile(accountType, needsCompanion = false)
    }

    fun needsCompanion(accountType: String?): Boolean = getProfile(accountType).needsCompanion
}
