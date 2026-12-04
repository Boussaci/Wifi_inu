package com.boussaci.appwifi

import android.content.Context

/**
 * Gère le thème choisi : 0 = doré, 1 = coloré, 2 = hacker, 3 = matrix (thème principal par défaut).
 */
object ThemeHelper {
    const val PREFS = "settings"
    const val THEME_COUNT = 4

    fun themeIndex(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("theme", 3)

    fun themeRes(index: Int): Int = when (index) {
        0 -> R.style.Theme_AppWifi
        1 -> R.style.Theme_AppWifi_Colorful
        2 -> R.style.Theme_AppWifi_Hacker
        else -> R.style.Theme_AppWifi_Matrix
    }
}
