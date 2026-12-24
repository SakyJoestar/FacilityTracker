package com.example.accessoriesmanager.ui

import android.content.Context

/** Recuerda qué tutoriales ya vio el usuario en este teléfono. */
object OnboardingPrefs {
    const val MAIN = "main_tour_seen"
    const val INSTALLATION_FORM = "installation_form_tour_seen"
    const val ACCESSORIES = "accessories_tour_seen"
    const val VEHICLES = "vehicles_tour_seen"
    const val HEADQUARTERS = "headquarters_tour_seen"
    const val ACCESSORY_FORM = "accessory_form_tour_seen"
    const val VEHICLE_FORM = "vehicle_form_tour_seen"
    const val HEADQUARTER_FORM = "headquarter_form_tour_seen"
    const val CUTOFFS = "cutoffs_tour_seen"
    const val SETTINGS = "settings_tour_seen"

    private fun prefs(context: Context) = context.getSharedPreferences("onboarding", Context.MODE_PRIVATE)

    fun isSeen(context: Context, key: String): Boolean = prefs(context).getBoolean(key, false)

    fun markSeen(context: Context, key: String) = prefs(context).edit().putBoolean(key, true).apply()

    /** "Ver los tutoriales de nuevo": cada pantalla vuelve a mostrar el suyo al abrirla. */
    fun reset(context: Context) = prefs(context).edit().clear().apply()
}
