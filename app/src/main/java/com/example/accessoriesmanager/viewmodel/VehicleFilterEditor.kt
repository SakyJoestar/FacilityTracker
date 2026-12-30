package com.example.accessoriesmanager.viewmodel

import com.example.accessoriesmanager.model.distinctPrefixes
import com.example.accessoriesmanager.model.normalizeForPrefix
import com.example.accessoriesmanager.model.plusPrefix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** [options]: marcas que se pueden marcar; [selected]: las elegidas (vacío = todas). */
data class VehicleFilterState(
    val options: List<String> = emptyList(),
    val selected: List<String> = emptyList()
)

/**
 * Las marcas que se eligen en un formulario. Lo comparten el de sedes y el de accesorios, cada uno
 * con el suyo dentro de su ViewModel, para que lo elegido no se pierda al girar el teléfono.
 */
class VehicleFilterEditor {

    private val _state = MutableStateFlow(VehicleFilterState())
    val state: StateFlow<VehicleFilterState> = _state

    /** Agrega marcas ya usadas en otra parte, para no volver a escribirlas. No marca ninguna. */
    fun offer(prefixes: List<String>) = _state.update { state ->
        val options = prefixes.distinctPrefixes().plusAll(state.options)
        VehicleFilterState(options, options.matching(state.selected))
    }

    /** Muestra lo que ya estaba guardado (al editar). */
    fun load(prefixes: List<String>) = _state.update { state ->
        val options = state.options.plusAll(prefixes)
        VehicleFilterState(options, options.matching(prefixes))
    }

    /** Agrega una marca y la deja elegida; si ya estaba en la lista, solo la elige. */
    fun add(raw: String) = _state.update { state ->
        val options = state.options.plusPrefix(raw)
        val added = options.firstOrNull { normalizeForPrefix(it) == normalizeForPrefix(raw) }
        state.copy(options = options, selected = if (added == null) state.selected else state.selected.plusPrefix(added))
    }

    fun setSelected(prefix: String, isSelected: Boolean) = _state.update { state ->
        state.copy(selected = if (isSelected) state.selected.plusPrefix(prefix) else state.selected - prefix)
    }

    /** "Todas": quita las marcas elegidas; siguen en la lista. */
    fun clear() = _state.update { it.copy(selected = emptyList()) }

    /** Las opciones que equivalen a [prefixes], con el texto de la lista: la guardada puede decir "ford" y la lista "Ford". */
    private fun List<String>.matching(prefixes: List<String>): List<String> {
        val wanted = prefixes.map(::normalizeForPrefix)
        return filter { normalizeForPrefix(it) in wanted }
    }

    private fun List<String>.plusAll(prefixes: List<String>) = prefixes.fold(this) { acc, p -> acc.plusPrefix(p) }
}
