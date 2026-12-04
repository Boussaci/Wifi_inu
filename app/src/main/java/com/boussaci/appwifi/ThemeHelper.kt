package com.boussaci.appwifi

import android.content.Context

/**
 * Gère le thème choisi : 0 = doré, 1 = coloré, 2 = hacker, 3 = matrix.
 */
object ThemeHelper {
    const val PREFS = "settings"
    const val THEME_COUNT = 4

    fun themeIndex(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("theme", 0)

    fun themeRes(index: Int): Int = when (index) {
        1 -> R.style.Theme_AppWifi_Colorful
        2 -> R.style.Theme_AppWifi_Hacker
        3 -> R.style.Theme_AppWifi_Matrix
        else -> R.style.Theme_AppWifi
    }
}
