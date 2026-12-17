package com.example.accessoriesmanager.form

import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.fragment.app.Fragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Wires an [AutoCompleteTextView] to a reactive catalog: keeps its dropdown options in sync
 * with [Flow]<List<T>> updates, and applies [onSelected] (plus the usual dismiss-keyboard
 * housekeeping) when the user picks an entry. Used for the installation form's Sede/Vehículo
 * pickers; not a fit for a fixed, non-reactive list like Condición.
 */
class CatalogDropdownController<T>(
    private val fragment: Fragment,
    private val dropdown: AutoCompleteTextView,
    private val labelOf: (T) -> String,
    private val onSelected: (T) -> Unit,
) {
    fun observe(scope: CoroutineScope, items: Flow<List<T>>) {
        scope.launch {
            items.collect { list ->
                val labeled = list.map { LabeledOption(it, labelOf(it)) }
                dropdown.setAdapter(
                    ArrayAdapter(fragment.requireContext(), android.R.layout.simple_list_item_1, labeled)
                )
            }
        }

        // ✅ idx es la posición en la lista FILTRADA que el adapter muestra, no en la lista
        // completa: hay que leer el objeto que el adapter tiene en esa posición (vía
        // getItemAtPosition), no indexar la lista sin filtrar con ese idx.
        dropdown.setOnItemClickListener { parent, _, idx, _ ->
            @Suppress("UNCHECKED_CAST")
            (parent.getItemAtPosition(idx) as? LabeledOption<T>)?.let { onSelected(it.value) }
            hideKeyboard()
            dropdown.clearFocus()
        }
    }

    private fun hideKeyboard() {
        val imm = fragment.requireContext()
            .getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(dropdown.windowToken, 0)
    }
}

/** Envuelve un item del catálogo para que el adapter conserve el objeto real en cada posición. */
private class LabeledOption<T>(val value: T, private val label: String) {
    override fun toString(): String = label
}
