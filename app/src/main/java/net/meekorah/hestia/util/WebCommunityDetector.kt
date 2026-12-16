package net.meekorah.hestia.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.serialization.json.Json
import net.meekorah.hestia.domain.model.WebCommunity

object WebCommunityDetector {

    private var cachedBuiltIn: List<WebCommunity>? = null

    private fun loadBuiltInCommunities(context: Context): List<WebCommunity> {
        cachedBuiltIn?.let { return it }
        val list = try {
            val json = context.assets.open("builtin_communities.json")
                .bufferedReader().use { it.readText() }
            Json.decodeFromString<List<WebCommunity>>(json)
        } catch (_: Exception) {
            emptyList()
        }
        cachedBuiltIn = list
        return list
    }

    fun getDetectedCommunities(context: Context): List<WebCommunity> {
        val pm = context.packageManager
        return loadBuiltInCommunities(context).filter { community ->
            hasAppForDomain(pm, community.urlPrefix)
        }
    }

    fun getAllCommunities(
        context: Context,
        manualCommunities: List<WebCommunity>
    ): List<WebCommunity> {
        val detected = getDetectedCommunities(context)
        val manualPrefixes = manualCommunities.map { it.urlPrefix.lowercase() }.toSet()
        val unique = detected.filter { it.urlPrefix.lowercase() !in manualPrefixes }
        return manualCommunities + unique
    }

    private fun hasAppForDomain(pm: PackageManager, urlPrefix: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlPrefix + "test"))
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved.any { resolveInfo ->
            val packageName = resolveInfo.activityInfo?.packageName ?: return@any false
            !isBrowser(packageName)
        }
    }

    private fun isBrowser(packageName: String): Boolean {
        return packageName.contains("browser", ignoreCase = true) ||
            packageName.contains("chrome", ignoreCase = true) ||
            packageName.contains("firefox", ignoreCase = true) ||
            packageName.contains("opera", ignoreCase = true) ||
            packageName.contains("samsung.android.app.sbrowser", ignoreCase = true) ||
            packageName.contains("webview", ignoreCase = true) ||
            packageName == "com.android.htmlviewer" ||
            packageName == "com.brave.browser" ||
            packageName == "com.vivaldi.browser" ||
            packageName == "com.duckduckgo.mobile.android" ||
            packageName == "org.mozilla.focus"
    }
}
