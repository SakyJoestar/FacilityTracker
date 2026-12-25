package com.example.accessoriesmanager.ui

import android.app.UiModeManager
import android.content.Context
import androidx.core.content.edit

/** Preferencia de tema claro/oscuro, guardada en el dispositivo. */
object ThemePreference {
    private const val PREFS = "settings"
    private const val KEY_DARK = "dark_mode"

    fun isDark(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DARK, false)

    /** Guarda y aplica: Android recrea las pantallas abiertas con el tema nuevo. */
    fun set(context: Context, dark: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_DARK, dark) }
        apply(context, dark)
    }

    /**
     * Usa la función de Android y no la de AppCompat, que solo vale con la app abierta: la pantalla
     * de inicio la dibuja el sistema antes, y si no conoce este tema usa el del teléfono.
     */
    fun apply(context: Context, dark: Boolean) {
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
            if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
        )
    }
}
