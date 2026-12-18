package com.example.accessoriesmanager.repository

import android.content.Context
import androidx.core.content.edit
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.cutoffOf
import com.example.accessoriesmanager.model.decodeCutoff
import com.example.accessoriesmanager.model.encodeCutoff
import com.example.accessoriesmanager.model.findCutoffConflict
import com.example.accessoriesmanager.model.mergeLegacyCutoffs
import com.example.accessoriesmanager.model.sortedNewestFirst
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lista de cortes, guardada solo en este teléfono (SharedPreferences; no se sincroniza).
 *
 * Es @Singleton para que la pantalla de Instalaciones y la de Gestionar cortes vean la misma lista:
 * lo que se cambia en una se refleja en la otra sin recargar.
 */
@Singleton
class CutoffRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val _cutoffs = MutableStateFlow(loadMigratingLegacy())

    /** Todos los cortes, más recientes primero. */
    val cutoffs: StateFlow<List<Cutoff>> = _cutoffs.asStateFlow()

    /** @return `null` si se guardó, o el mensaje de error si se solapa con otro corte. */
    fun create(from: LocalDate, to: LocalDate): String? {
        val candidate = cutoffOf(from, to)
        findCutoffConflict(_cutoffs.value, candidate)?.let { return overlapMessage(it) }
        save(_cutoffs.value + candidate)
        return null
    }

    /** @return `null` si se guardó, o el mensaje de error si se solapa con otro corte. */
    fun update(original: Cutoff, from: LocalDate, to: LocalDate): String? {
        val candidate = cutoffOf(from, to)
        findCutoffConflict(_cutoffs.value, candidate, replacing = original)
            ?.let { return overlapMessage(it) }
        save(_cutoffs.value.map { if (it == original) candidate else it })
        return null
    }

    /** Borra solo el rango de fechas: las instalaciones no se tocan. */
    fun delete(cutoff: Cutoff) = save(_cutoffs.value - cutoff)

    private fun overlapMessage(conflict: Cutoff): String =
        "Ese rango se solapa con otro corte (${conflict.from.format(fmt)} - ${conflict.to.format(fmt)})"

    private fun save(cutoffs: List<Cutoff>) {
        val sorted = sortedNewestFirst(cutoffs)
        prefs.edit { putStringSet(KEY_CUTOFFS, sorted.map(::encodeCutoff).toSet()) }
        _cutoffs.value = sorted
    }

    /**
     * Antes había un corte vigente guardado aparte (cutoff_from / cutoff_to) y un historial.
     * Ahora todos van en una sola lista y el vigente se calcula por fecha. La primera vez se unen
     * los dos y se borran las claves viejas; después ya solo existe la clave nueva.
     */
    private fun loadMigratingLegacy(): List<Cutoff> {
        prefs.getStringSet(KEY_CUTOFFS, null)?.let { stored ->
            return sortedNewestFirst(stored.mapNotNull(::decodeCutoff))
        }

        val legacyFrom = prefs.getLong(LEGACY_KEY_FROM, -1L)
        val legacyTo = prefs.getLong(LEGACY_KEY_TO, -1L)
        val legacyCurrent = if (legacyFrom >= 0 && legacyTo >= 0) {
            cutoffOf(LocalDate.ofEpochDay(legacyFrom), LocalDate.ofEpochDay(legacyTo))
        } else null
        val legacyHistory = prefs.getStringSet(LEGACY_KEY_HISTORY, emptySet()).orEmpty()
            .mapNotNull(::decodeCutoff)

        val merged = mergeLegacyCutoffs(legacyCurrent, legacyHistory)
        prefs.edit {
            putStringSet(KEY_CUTOFFS, merged.map(::encodeCutoff).toSet())
            remove(LEGACY_KEY_FROM)
            remove(LEGACY_KEY_TO)
            remove(LEGACY_KEY_HISTORY)
        }
        return merged
    }

    private companion object {
        const val PREFS_NAME = "installations_cutoff"
        const val KEY_CUTOFFS = "cutoffs"
        const val LEGACY_KEY_FROM = "cutoff_from"
        const val LEGACY_KEY_TO = "cutoff_to"
        const val LEGACY_KEY_HISTORY = "cutoff_history"
    }
}
