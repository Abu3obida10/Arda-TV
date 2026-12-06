package com.uobidah.madridtv

import android.content.Context
import android.content.Intent
import com.uobidah.madridtv.screenhome.DockTile

/**
 * The installed apps that can be launched from the home. Only apps with a launcher entry are listed, and this app is
 * left out of its own list. Labels and icons are the system's own; nothing here is invented.
 */
class AppCatalog(private val context: Context) {

    fun apps(): List<DockTile> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri ->
                DockTile(
                    id = ri.activityInfo.packageName + "/" + ri.activityInfo.name,
                    label = runCatching { ri.loadLabel(pm).toString().trim() }
                        .getOrNull()?.takeIf { it.isNotEmpty() }
                        ?: packageLabel(ri.activityInfo.packageName),
                    iconRes = "",
                    icon = runCatching { ri.loadIcon(pm) }.getOrNull(),
                    pkg = ri.activityInfo.packageName,
                    cls = ri.activityInfo.name
                )
            }
            .filter { it.label.isNotEmpty() }
            .distinctBy { it.id }
            .sortedBy { it.label }
            .toList()
    }

    /** The row: the first [max] launchable apps, in label order. */
    fun dock(max: Int = DOCK_MAX): List<DockTile> = apps().take(max)

    companion object {
        const val DOCK_MAX = 5

        /** A package name is not a name a person reads. When the system has no label, its last segment stands in. */
        internal fun packageLabel(pkg: String): String =
            pkg.substringAfterLast('.').replace('_', ' ').trim().ifEmpty { pkg }
    }
}
