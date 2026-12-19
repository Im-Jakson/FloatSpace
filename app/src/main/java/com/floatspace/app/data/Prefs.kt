package com.floatspace.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Penyimpanan pengaturan FloatSpace (SharedPreferences) yang bisa dibaca langsung oleh Compose. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    val favorites = mutableStateListOf<String>().apply {
        addAll(sp.getStringSet(KEY_FAV, emptySet()) ?: emptySet())
    }
    val recents = mutableStateListOf<String>().apply {
        addAll((sp.getString(KEY_RECENT, "") ?: "").split("|").filter { it.isNotBlank() })
    }

    var wallpaper by mutableStateOf((sp.getString(KEY_WALL, "black") ?: "black").let { if (it == "phone") "black" else it })
        private set
    var wallpaperUri by mutableStateOf<String?>(sp.getString(KEY_WALL_URI, null))
        private set
    var glass by mutableIntStateOf(sp.getInt(KEY_GLASS, 1))
        private set
    var bubbleShape by mutableStateOf(sp.getString(KEY_SHAPE, "circle") ?: "circle")
        private set
    var bubbleSize by mutableIntStateOf(sp.getInt(KEY_SIZE, 1))
        private set
    var snapToEdge by mutableStateOf(sp.getBoolean(KEY_SNAP, true))
        private set
    var bubblesOn by mutableStateOf(sp.getBoolean(KEY_BUBBLES, false))
        private set
    var windowSize by mutableIntStateOf(sp.getInt(KEY_WINDOW, 1))
        private set

    val sidebarApps = mutableStateListOf<String>().apply {
        addAll((sp.getString(KEY_SIDEBAR_APPS, "") ?: "").split("|").filter { it.isNotBlank() })
    }
    var sidebarOn by mutableStateOf(sp.getBoolean(KEY_SIDEBAR_ON, false))
        private set
    var sidebarSide by mutableStateOf(sp.getString(KEY_SIDEBAR_SIDE, "left") ?: "left")
        private set
    var sidebarY by mutableStateOf(sp.getFloat(KEY_SIDEBAR_Y, 0.36f))
        private set
    var sidebarSize by mutableIntStateOf(sp.getInt(KEY_SIDEBAR_SIZE, 1))
        private set
    var windowMode by mutableStateOf(sp.getString(KEY_WINDOW_MODE, "container") ?: "container")
        private set
    var batteryManual by mutableStateOf(sp.getBoolean(KEY_BATT_MANUAL, false))
        private set

    fun toggleSidebarApp(pkg: String) {
        if (pkg in sidebarApps) sidebarApps.remove(pkg) else sidebarApps.add(pkg)
        sp.edit().putString(KEY_SIDEBAR_APPS, sidebarApps.joinToString("|")).apply()
    }

    fun updateWindowMode(v: String) { windowMode = v; sp.edit().putString(KEY_WINDOW_MODE, v).apply() }
    fun updateSidebarOn(v: Boolean) { sidebarOn = v; sp.edit().putBoolean(KEY_SIDEBAR_ON, v).apply() }
    fun updateSidebarSide(v: String) { sidebarSide = v; sp.edit().putString(KEY_SIDEBAR_SIDE, v).apply() }
    fun updateSidebarY(v: Float) { sidebarY = v; sp.edit().putFloat(KEY_SIDEBAR_Y, v).apply() }
    fun updateSidebarSize(v: Int) { sidebarSize = v; sp.edit().putInt(KEY_SIDEBAR_SIZE, v).apply() }
    fun updateBatteryManual(v: Boolean) { batteryManual = v; sp.edit().putBoolean(KEY_BATT_MANUAL, v).apply() }

    fun toggleFavorite(pkg: String) {
        if (pkg in favorites) favorites.remove(pkg) else favorites.add(pkg)
        sp.edit().putStringSet(KEY_FAV, favorites.toSet()).apply()
    }

    fun pushRecent(pkg: String) {
        recents.remove(pkg)
        recents.add(0, pkg)
        while (recents.size > 20) recents.removeAt(recents.lastIndex)
        sp.edit().putString(KEY_RECENT, recents.joinToString("|")).apply()
    }

    fun setWallpaper(key: String, uri: String? = null) {
        wallpaper = key
        val e = sp.edit()
        e.putString(KEY_WALL, key)
        if (uri != null) {
            wallpaperUri = uri
            e.putString(KEY_WALL_URI, uri)
        }
        e.apply()
    }

    fun updateGlass(v: Int) { glass = v; sp.edit().putInt(KEY_GLASS, v).apply() }
    fun updateBubbleShape(v: String) { bubbleShape = v; sp.edit().putString(KEY_SHAPE, v).apply() }
    fun updateBubbleSize(v: Int) { bubbleSize = v; sp.edit().putInt(KEY_SIZE, v).apply() }
    fun updateSnapToEdge(v: Boolean) { snapToEdge = v; sp.edit().putBoolean(KEY_SNAP, v).apply() }
    fun updateBubblesOn(v: Boolean) { bubblesOn = v; sp.edit().putBoolean(KEY_BUBBLES, v).apply() }
    fun updateWindowSize(v: Int) { windowSize = v; sp.edit().putInt(KEY_WINDOW, v).apply() }

    companion object {
        const val NAME = "floatspace_preferences"
        private const val KEY_FAV = "favorite_packages"
        private const val KEY_RECENT = "recent_packages"
        private const val KEY_WALL = "wallpaper"
        private const val KEY_WALL_URI = "wallpaper_uri"
        private const val KEY_GLASS = "glass"
        private const val KEY_SHAPE = "bubble_shape"
        private const val KEY_SIZE = "bubble_size"
        private const val KEY_SNAP = "bubble_snap"
        private const val KEY_BUBBLES = "bubbles_on"
        private const val KEY_WINDOW = "window_size"
        private const val KEY_SIDEBAR_APPS = "sidebar_apps"
        private const val KEY_SIDEBAR_ON = "sidebar_on"
        private const val KEY_SIDEBAR_SIDE = "sidebar_side"
        private const val KEY_BATT_MANUAL = "battery_manual"
        private const val KEY_SIDEBAR_Y = "sidebar_y"
        private const val KEY_SIDEBAR_SIZE = "sidebar_size"
        private const val KEY_WINDOW_MODE = "window_mode"
    }
}
