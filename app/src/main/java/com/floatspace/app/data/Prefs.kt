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

    var wallpaper by mutableStateOf(sp.getString(KEY_WALL, "black") ?: "black")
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

    private companion object {
        const val NAME = "floatspace_preferences"
        const val KEY_FAV = "favorite_packages"
        const val KEY_RECENT = "recent_packages"
        const val KEY_WALL = "wallpaper"
        const val KEY_WALL_URI = "wallpaper_uri"
        const val KEY_GLASS = "glass"
        const val KEY_SHAPE = "bubble_shape"
        const val KEY_SIZE = "bubble_size"
        const val KEY_SNAP = "bubble_snap"
        const val KEY_BUBBLES = "bubbles_on"
        const val KEY_WINDOW = "window_size"
    }
}
