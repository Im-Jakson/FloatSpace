package com.floatspace.app.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class LaunchableApp(val label: String, val packageName: String, val icon: Drawable)

fun loadApps(context: Context): List<LaunchableApp> = runCatching {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    val found = pm.queryIntentActivities(intent, 0)
    found
        .map { LaunchableApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())
