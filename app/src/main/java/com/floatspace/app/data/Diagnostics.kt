package com.floatspace.app.data

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class Diagnostics(
    val overlay: Boolean,
    val notifications: Boolean,
    val battery: Boolean,
    val freeform: Boolean,
    val secondaryDisplay: Boolean,
    val displayCount: Int,
    val androidVersion: String,
    val device: String,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val accessibility: Boolean = false,
)

fun readDiagnostics(context: Context): Diagnostics {
    val pm = context.packageManager
    val featureFreeform = pm.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
    val settingFreeform = runCatching {
        Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) == 1
    }.getOrDefault(false)
    val nm = context.getSystemService(NotificationManager::class.java)
    val power = context.getSystemService(PowerManager::class.java)
    val dm = context.getSystemService(DisplayManager::class.java)
    return Diagnostics(
        overlay = Settings.canDrawOverlays(context),
        notifications = nm?.areNotificationsEnabled() ?: true,
        battery = power?.isIgnoringBatteryOptimizations(context.packageName) ?: false,
        freeform = featureFreeform || settingFreeform,
        secondaryDisplay = pm.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS),
        displayCount = dm?.displays?.size ?: 1,
        androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        device = "${Build.MANUFACTURER} ${Build.MODEL}",
        shizukuInstalled = Shizu.installed(context),
        shizukuRunning = Shizu.running(),
        shizukuGranted = Shizu.granted(),
        accessibility = runCatching {
            (Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
                .split(':').any { it.startsWith(context.packageName + "/") }
        }.getOrDefault(false),
    )
}
