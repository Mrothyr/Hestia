package net.meekorah.hestia.util

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import android.content.pm.PackageManager
import net.meekorah.hestia.R

fun getAppVersion(context: Context): Pair<String, Long> {
    return try {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }

        val versionName = packageInfo.versionName ?: context.getString(R.string.label_unknown)
        val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)

        Pair(versionName, versionCode)
    } catch (e: Exception) {
        Pair(context.getString(R.string.label_unknown), 0L)
    }
}
