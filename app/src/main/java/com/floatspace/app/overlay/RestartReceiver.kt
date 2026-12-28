package com.floatspace.app.overlay

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Prefs

/** Menghidupkan lagi sidebar setelah aplikasi dihapus dari recents, HP restart, atau aplikasi diperbarui. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!Prefs(context).sidebarOn || !Settings.canDrawOverlays(context)) return
        runCatching { FloatService.start(context) }
            .onSuccess { FloatLog.add("Sidebar dihidupkan lagi (${intent?.action})") }
            .onFailure { FloatLog.add("Sidebar gagal dihidupkan lagi: " + it.javaClass.simpleName) }
    }

    companion object {
        private const val ACTION = "com.floatspace.app.action.RESTART"

        fun schedule(context: Context, delayMs: Long) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pi = PendingIntent.getBroadcast(
                    context, 7, Intent(context, RestartReceiver::class.java).setAction(ACTION),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delayMs, pi)
            }
        }
    }
}
