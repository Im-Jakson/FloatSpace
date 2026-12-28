package com.floatspace.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** [icon] dipakai overlay (View), [bitmap] dipakai daftar Compose agar ringan saat scroll. */
data class LaunchableApp(val label: String, val packageName: String, val icon: Drawable, val bitmap: ImageBitmap)

private fun toBitmap(d: Drawable, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    d.setBounds(0, 0, px, px)
    d.draw(c)
    return bmp
}

/** Panggil dari thread background: merender ikon butuh waktu. */
fun loadApps(context: Context): List<LaunchableApp> = runCatching {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    val found = pm.queryIntentActivities(intent, 0)
    found
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            val icon = it.loadIcon(pm)
            val bmp = runCatching { toBitmap(icon, 120).asImageBitmap() }
                .getOrElse { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap() }
            LaunchableApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, icon, bmp)
        }
        .sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())
