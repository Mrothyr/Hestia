package net.meekorah.hestia.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class WebCommunity(
    val name: String,
    val urlPrefix: String
)
