package net.meekorah.hestia.domain.label

import androidx.compose.runtime.Immutable

enum class LabelSource {
    COMMUNITY, MESSENGER, CITY, COUNTRY, ORGANIZATION, ACCOUNT, GROUP
}

enum class SourceFilterMode {
    OFF, AND, OR, EXCLUSIVE
}

@Immutable
data class SyntheticLabel(
    val id: String,
    val displayName: String,
    val source: LabelSource,
    val iconHint: String? = null
)
