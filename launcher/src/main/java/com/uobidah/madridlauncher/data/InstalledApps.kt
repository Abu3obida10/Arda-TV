package com.uobidah.madridlauncher.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable? = null,
)

object InstalledApps {

    /**
     * Every app that advertises a launcher entry point, from both the phone
     * (CATEGORY_LAUNCHER) and TV (CATEGORY_LEANBACK_LAUNCHER) categories.
     * QUERY_ALL_PACKAGES in the manifest is what makes this list complete.
     */
    fun load(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val phone = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val tv = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val resolved = pm.queryIntentActivities(phone, 0) + pm.queryIntentActivities(tv, 0)
        return resolved.asSequence()
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                AppEntry(
                    packageName = info.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = runCatching { info.loadIcon(pm) }.getOrNull(),
                )
            }
            .sortedBy { it.label }
            .toList()
    }

    fun launch(context: Context, entry: AppEntry) {
        val intent = context.packageManager.getLaunchIntentForPackage(entry.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
