package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.CutoffStatus
import com.example.accessoriesmanager.model.CutoffsState
import com.example.accessoriesmanager.model.currentCutoff
import com.example.accessoriesmanager.model.cutoffStatus
import com.example.accessoriesmanager.model.overlappingCutoffs
import com.example.accessoriesmanager.repository.CutoffRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Pantalla "Gestionar cortes": lista de todos los cortes con su estado. */
@HiltViewModel
class CutoffsViewModel @Inject constructor(
    private val repository: CutoffRepository
) : ViewModel() {

    /** @property overlaps comparte días con otro corte (creado en otro teléfono): hay que corregir uno. */
    data class Row(val cutoff: Cutoff, val status: CutoffStatus, val overlaps: Boolean)

    data class ListUi(val rows: List<Row>, val loaded: Boolean)

    /** Más recientes primero, cada uno marcado como vigente, próximo o pasado. */
    val list: StateFlow<ListUi> = repository.state
        .map(::toListUi)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toListUi(repository.state.value))

    suspend fun create(from: LocalDate, to: LocalDate): String? = repository.create(from, to)

    suspend fun update(cutoff: Cutoff, from: LocalDate, to: LocalDate): String? =
        repository.update(cutoff, from, to)

    fun delete(cutoff: Cutoff) {
        viewModelScope.launch { repository.delete(cutoff) }
    }

    /** Qué corte quedaría vigente si se borra [cutoff] (para avisarlo antes de confirmar). */
    fun currentAfterDeleting(cutoff: Cutoff): Cutoff? =
        currentCutoff(repository.state.value.cutoffs - cutoff, LocalDate.now())

    private fun toListUi(state: CutoffsState): ListUi {
        val today = LocalDate.now()
        val overlapping = overlappingCutoffs(state.cutoffs)
        val rows = state.cutoffs.map { Row(it, cutoffStatus(it, state.cutoffs, today), it in overlapping) }
        return ListUi(rows, state.loaded)
    }
}
