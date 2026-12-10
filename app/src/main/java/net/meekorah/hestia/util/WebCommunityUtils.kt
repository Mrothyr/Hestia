package net.meekorah.hestia.util

import android.net.Uri
import net.meekorah.hestia.domain.model.Contact
import net.meekorah.hestia.domain.model.WebCommunity

object WebCommunityUtils {

    data class MatchedCommunity(
        val community: WebCommunity,
        val contactUrl: String,
        val faviconUrl: String
    )

    fun getMatchedCommunities(
        contact: Contact,
        communities: List<WebCommunity>
    ): List<MatchedCommunity> {
        if (communities.isEmpty()) return emptyList()
        val websites = contact.websites.filter { it.url.isNotBlank() }
        if (websites.isEmpty()) return emptyList()

        return websites.mapNotNull { website ->
            val match = communities.find { community ->
                website.url.startsWith(community.urlPrefix, ignoreCase = true)
            }
            if (match != null) {
                MatchedCommunity(
                    community = match,
                    contactUrl = website.url,
                    faviconUrl = getFaviconUrl(match.urlPrefix)
                )
            } else null
        }
    }

    fun getFaviconUrl(urlPrefix: String): String {
        val domain = try {
            Uri.parse(urlPrefix).host ?: urlPrefix
        } catch (_: Exception) {
            urlPrefix
        }
        return "https://www.google.com/s2/favicons?domain=$domain&sz=64"
    }
}
