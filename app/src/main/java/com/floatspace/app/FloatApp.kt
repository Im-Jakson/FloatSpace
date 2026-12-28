package com.floatspace.app

import android.app.Application
import android.content.Context
import com.floatspace.app.data.FloatLog

/** Mencatat penyebab crash ke file, lalu menampilkannya di Setup > Log pada pembukaan berikutnya. */
class FloatApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val file = java.io.File(filesDir, "crash.txt")
        runCatching {
            if (file.exists()) {
                FloatLog.add("CRASH SEBELUMNYA: " + file.readText().take(900).replace('\n', ' '))
                file.delete()
            }
        }
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                file.writeText("thread ${t.name}: " + android.util.Log.getStackTraceString(e).take(1500))
            }
            old?.uncaughtException(t, e)
        }
    }
}
