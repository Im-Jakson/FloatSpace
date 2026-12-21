package com.floatspace.app.data

import android.content.Context
import android.provider.Settings

/**
 * Menyalakan lagi layanan aksesibilitas FloatSpace kalau sistem mematikannya (misalnya setelah aplikasi
 * dihapus dari recents atau dibersihkan). Butuh Shizuku, karena menulis pengaturan aman lewat shell.
 */
object A11yAuto {
    private const val SERVICE = "com.floatspace.app.overlay.FloatAccessibilityService"
    private var lastTry = 0L

    fun enabled(context: Context): Boolean {
        val cr = context.contentResolver
        val list = Settings.Secure.getString(cr, "enabled_accessibility_services") ?: ""
        val on = Settings.Secure.getInt(cr, "accessibility_enabled", 0) == 1
        return on && list.split(':').any { it.startsWith(context.packageName + "/") }
    }

    /** Jangan dipanggil dari thread utama. Mengembalikan true kalau layanan sudah atau jadi menyala. */
    @Synchronized
    fun ensure(context: Context): Boolean {
        if (enabled(context)) return true
        if (!Shizu.granted()) return false
        val now = System.currentTimeMillis()
        if (now - lastTry < 10_000) return false
        lastTry = now
        val cr = context.contentResolver
        val component = context.packageName + "/" + SERVICE
        val current = (Settings.Secure.getString(cr, "enabled_accessibility_services") ?: "")
            .split(':').filter { it.isNotBlank() && !it.startsWith(context.packageName + "/") }
        val value = (current + component).joinToString(":")
        FloatLog.add("Aksesibilitas mati, dinyalakan lagi lewat Shizuku")
        Shizu.exec("settings put secure enabled_accessibility_services '$value'", log = false)
        Shizu.exec("settings put secure accessibility_enabled 1", log = false)
        return enabled(context)
    }
}
