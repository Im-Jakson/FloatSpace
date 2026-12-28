package com.floatspace.app.overlay

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Prefs

/**
 * Layanan aksesibilitas ringan: tidak membaca isi layar. Fungsinya menjaga proses FloatSpace tetap hidup
 * (tidak ikut mati saat dihapus dari recents) dan memastikan sidebar muncul lagi saat pindah aplikasi atau game.
 */
class FloatAccessibilityService : AccessibilityService() {
    private var last = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        FloatLog.add("Aksesibilitas tersambung")
        ensure()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 1500) return
        last = now
        ensure()
    }

    override fun onInterrupt() {}

    private fun ensure() {
        if (Prefs(this).sidebarOn && Settings.canDrawOverlays(this)) FloatService.ensure(this)
    }
}
