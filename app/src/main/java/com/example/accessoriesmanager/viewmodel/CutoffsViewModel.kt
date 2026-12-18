package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.CutoffStatus
import com.example.accessoriesmanager.model.currentCutoff
import com.example.accessoriesmanager.model.cutoffStatus
import com.example.accessoriesmanager.repository.CutoffRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** Pantalla "Gestionar cortes": lista de todos los cortes con su estado. */
@HiltViewModel
class CutoffsViewModel @Inject constructor(
    private val repository: CutoffRepository
) : ViewModel() {

    data class Row(val cutoff: Cutoff, val status: CutoffStatus)

    /** Más recientes primero, cada uno marcado como vigente, próximo o pasado. */
    val rows: StateFlow<List<Row>> = repository.cutoffs
        .map(::toRows)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toRows(repository.cutoffs.value))

    fun create(from: LocalDate, to: LocalDate): String? = repository.create(from, to)

    fun update(cutoff: Cutoff, from: LocalDate, to: LocalDate): String? =
        repository.update(cutoff, from, to)

    fun delete(cutoff: Cutoff) = repository.delete(cutoff)

    /** Qué corte quedaría vigente si se borra [cutoff] (para avisarlo antes de confirmar). */
    fun currentAfterDeleting(cutoff: Cutoff): Cutoff? =
        currentCutoff(repository.cutoffs.value - cutoff, LocalDate.now())

    private fun toRows(cutoffs: List<Cutoff>): List<Row> {
        val today = LocalDate.now()
        return cutoffs.map { Row(it, cutoffStatus(it, cutoffs, today)) }
    }
}
