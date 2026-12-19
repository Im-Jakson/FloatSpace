package com.floatspace.app.ui

/** Halaman aplikasi. [tab] = tab menu bawah yang aktif, [sub] = sub-halaman dari Setelan. */
enum class Screen(val tab: Int, val sub: Boolean) {
    HOME(0, false),
    APPS(1, false),
    SETTINGS(2, false),
    WALLPAPER(2, true),
    BUBBLE(2, true),
    SIDEBAR(2, true),
    SETUP(2, true),
}
