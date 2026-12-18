package com.example.accessoriesmanager.ui

import android.content.Context

/** Recuerda qué tutoriales ya vio el usuario en este teléfono. */
object OnboardingPrefs {
    const val MAIN = "main_tour_seen"
    const val INSTALLATION_FORM = "installation_form_tour_seen"

    private fun prefs(context: Context) = context.getSharedPreferences("onboarding", Context.MODE_PRIVATE)

    fun isSeen(context: Context, key: String): Boolean = prefs(context).getBoolean(key, false)

    fun markSeen(context: Context, key: String) = prefs(context).edit().putBoolean(key, true).apply()

    /** "Ver el tutorial de nuevo": vuelven a salir el principal y el del formulario. */
    fun reset(context: Context) = prefs(context).edit().clear().apply()
}
