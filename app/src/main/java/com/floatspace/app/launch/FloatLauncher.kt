package com.floatspace.app.launch

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect

/** Meminta Android membuka aplikasi dalam jendela dengan ukuran tertentu (freeform), memakai API resmi. */
object FloatLauncher {
    fun launch(context: Context, packageName: String, windowSize: Int): Result<Unit> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: error("Aplikasi ini tidak punya layar utama")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val m = context.resources.displayMetrics
        val fraction = when (windowSize) { 0 -> 0.5f; 2 -> 0.85f; else -> 0.68f }
        val margin = (20 * m.density).toInt()
        val top = (64 * m.density).toInt()
        val bottom = (m.heightPixels * fraction).toInt()
            .coerceAtLeast(top + (300 * m.density).toInt())
            .coerceAtMost(m.heightPixels - margin)
        val bounds = Rect(margin, top, (m.widthPixels - margin).coerceAtLeast(margin + 1), bottom)
        val options = ActivityOptions.makeBasic().setLaunchBounds(bounds)
        context.startActivity(intent, options.toBundle())
    }
}
