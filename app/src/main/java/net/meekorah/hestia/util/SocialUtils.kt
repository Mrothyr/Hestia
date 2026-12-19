package net.meekorah.hestia.util

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import net.meekorah.hestia.domain.model.Contact
import java.util.Locale

data class SocialAppInfo(
    val id: String,
    val name: String,
    val packageName: String,
    val iconDrawable: Drawable? = null,
    val assetIcon: String? = null,
    val action: (Context, String) -> Unit
)

object SocialUtils {

    internal val ACCOUNT_TYPE_TO_SOCIAL_ID = mapOf(
        "whatsapp" to "whatsapp",
        "telegram" to "telegram",
        "securesms" to "signal",
        "signal" to "signal",
        "viber" to "viber",
        "skype" to "skype",
    )

    fun socialIdToDisplayName(socialId: String): String =
        SOCIAL_APP_DEFS.firstOrNull { it.id == socialId }?.fallbackName ?: socialId.replaceFirstChar { it.uppercase() }

    private val APPS_WITHOUT_SYNC_ADAPTER = setOf("wechat", "line", "meet", "truecaller")

    fun getLinkedSocialIds(contact: Contact): Set<String> {
        val linkedTypes = contact.linkedAccounts.mapNotNull { it.type?.lowercase() }
        return buildSet {
            for (accountType in linkedTypes) {
                for ((substring, socialId) in ACCOUNT_TYPE_TO_SOCIAL_ID) {
                    if (substring in accountType) {
                        add(socialId)
                    }
                }
            }
        }
    }

    fun getAvailableAppsForContact(
        contact: Contact,
        installedApps: List<SocialAppInfo>,
        displayMode: Int = 0
    ): List<SocialAppInfo> {
        val contactSocialIds = getLinkedSocialIds(contact)

        return when (displayMode) {
            1 -> {
                // Linked only: hide everything when no linked accounts
                if (contactSocialIds.isEmpty()) return emptyList()
                installedApps.filter { app ->
                    app.id in APPS_WITHOUT_SYNC_ADAPTER || app.id in contactSocialIds
                }
            }
            else -> {
                // Mode 0 (all) and mode 2 (distinguish) — return all when empty,
                // otherwise filter to linked + sync-adapterless
                if (contactSocialIds.isEmpty()) return installedApps
                installedApps.filter { app ->
                    app.id in APPS_WITHOUT_SYNC_ADAPTER || app.id in contactSocialIds
                }
            }
        }
    }

    fun formatInternationalNumber(context: Context, rawNumber: String): String {
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty()) return ""

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val countryIso = tm?.simCountryIso?.uppercase()?.ifBlank { null }
            ?: tm?.networkCountryIso?.uppercase()?.ifBlank { null }
            ?: Locale.getDefault().country.uppercase().ifBlank { "US" }

        val e164 = try {
            PhoneNumberUtils.formatNumberToE164(trimmed, countryIso)
        } catch (_: Exception) {
            null
        }

        if (!e164.isNullOrBlank()) {
            return e164
        }

        return if (trimmed.startsWith("+")) {
            "+" + trimmed.drop(1).replace(Regex("[^0-9]"), "")
        } else {
            trimmed.replace(Regex("[^0-9]"), "")
        }
    }

    fun cleanDigitsOnly(context: Context, rawNumber: String): String {
        val intl = formatInternationalNumber(context, rawNumber)
        return intl.replace(Regex("[^0-9]"), "")
    }

    fun openWhatsApp(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        if (digits.isBlank()) return
        val url = "https://api.whatsapp.com/send?phone=$digits"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            when {
                isPackageInstalled(context, "com.whatsapp") -> setPackage("com.whatsapp")
                isPackageInstalled(context, "com.whatsapp.w4b") -> setPackage("com.whatsapp.w4b")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                intent.setPackage(null)
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    fun openTelegram(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        if (digits.isBlank()) return
        val url = "https://t.me/+$digits"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            when {
                isPackageInstalled(context, "org.telegram.messenger") -> setPackage("org.telegram.messenger")
                isPackageInstalled(context, "org.thunderdog.challegram") -> setPackage("org.thunderdog.challegram")
                isPackageInstalled(context, "org.telegram.plus") -> setPackage("org.telegram.plus")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                intent.setPackage(null)
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    fun openSignal(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        if (digits.isBlank()) return
        val url = "sgnl://signal.me/#p/+$digits"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (isPackageInstalled(context, "org.thoughtcrime.securesms")) {
                setPackage("org.thoughtcrime.securesms")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://signal.me/#p/+$digits")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(fallbackIntent)
            } catch (_: Exception) {}
        }
    }

    fun openViber(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        if (digits.isBlank()) return
        val url = "viber://chat?number=%2B$digits"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (isPackageInstalled(context, "com.viber.voip")) {
                setPackage("com.viber.voip")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                intent.setPackage(null)
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    fun openSkype(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        if (digits.isBlank()) return
        val url = "skype:+$digits?chat"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (isPackageInstalled(context, "com.skype.raider")) {
                setPackage("com.skype.raider")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                intent.setPackage(null)
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }

    fun openWeChat(context: Context, @Suppress("UNUSED_PARAMETER") number: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.tencent.mm")
        if (launchIntent != null) {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            try {
                context.startActivity(launchIntent)
            } catch (_: Exception) {}
        }
    }

    fun openLine(context: Context, @Suppress("UNUSED_PARAMETER") number: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("jp.naver.line.android")
        if (launchIntent != null) {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            try {
                context.startActivity(launchIntent)
            } catch (_: Exception) {}
        }
    }

    fun openMeet(context: Context, @Suppress("UNUSED_PARAMETER") number: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.tachyon")
        if (launchIntent != null) {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            try {
                context.startActivity(launchIntent)
            } catch (_: Exception) {}
        }
    }

    fun openTruecaller(context: Context, number: String) {
        val digits = cleanDigitsOnly(context, number)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("truecaller://search?q=$digits")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (isPackageInstalled(context, "com.truecaller")) {
                setPackage("com.truecaller")
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage("com.truecaller")
            launchIntent?.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            launchIntent?.let { runCatching { context.startActivity(it) } }
        }
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Volatile
    private var cachedSocialApps: List<SocialAppInfo>? = null

    private data class SocialAppDef(
        val id: String,
        val fallbackName: String,
        val packages: List<String>,
        val assetIcon: String? = null,
        val action: (Context, String) -> Unit
    )

    private val SOCIAL_APP_DEFS = listOf(
        SocialAppDef("whatsapp", "WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"),
            "file:///android_asset/icons/whatsapp.png") { ctx, num -> openWhatsApp(ctx, num) },
        SocialAppDef("telegram", "Telegram", listOf("org.telegram.messenger", "org.thunderdog.challegram", "org.telegram.plus"),
            "file:///android_asset/icons/telegram.png") { ctx, num -> openTelegram(ctx, num) },
        SocialAppDef("signal", "Signal", listOf("org.thoughtcrime.securesms"),
            "file:///android_asset/icons/signal.png") { ctx, num -> openSignal(ctx, num) },
        SocialAppDef("viber", "Viber", listOf("com.viber.voip")) { ctx, num -> openViber(ctx, num) },
        SocialAppDef("skype", "Skype", listOf("com.skype.raider")) { ctx, num -> openSkype(ctx, num) },
        SocialAppDef("wechat", "WeChat", listOf("com.tencent.mm")) { ctx, num -> openWeChat(ctx, num) },
        SocialAppDef("line", "LINE", listOf("jp.naver.line.android")) { ctx, num -> openLine(ctx, num) },
        SocialAppDef("meet", "Meet", listOf("com.google.android.apps.tachyon")) { ctx, num -> openMeet(ctx, num) },
        SocialAppDef("truecaller", "Truecaller", listOf("com.truecaller")) { ctx, num -> openTruecaller(ctx, num) },
    )

    fun getInstalledSocialApps(context: Context, forceRefresh: Boolean = false): List<SocialAppInfo> {
        if (!forceRefresh) {
            cachedSocialApps?.let { return it }
        }
        val pm = context.packageManager
        val list = mutableListOf<SocialAppInfo>()

        for (def in SOCIAL_APP_DEFS) {
            val installedPkg = def.packages.firstOrNull { isPackageInstalled(context, it) } ?: continue
            val appInfo = runCatching { pm.getApplicationInfo(installedPkg, 0) }.getOrNull()
            val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: def.fallbackName
            val icon = appInfo?.let { pm.getApplicationIcon(it) }
            list.add(
                SocialAppInfo(
                    id = def.id,
                    name = label,
                    packageName = installedPkg,
                    iconDrawable = icon,
                    assetIcon = def.assetIcon,
                    action = def.action
                )
            )
        }

        cachedSocialApps = list
        return list
    }
}
