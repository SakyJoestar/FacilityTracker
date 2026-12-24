package com.example.accessoriesmanager.view.fragment

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.model.EmptyReason

/**
 * Parte de arriba que comparten Accesorios, Vehículos y Sedes (`view_catalog_header.xml`): el
 * buscador y el mensaje cuando la lista no tiene nada que mostrar.
 */
class CatalogHeader(root: View, @StringRes private val noDataText: Int, onQueryChanged: (String) -> Unit) {

    val searchField: View = root.findViewById(R.id.tilCatalogSearch)
    private val tvEmpty: TextView = root.findViewById(R.id.tvCatalogEmpty)

    init {
        root.findViewById<EditText>(R.id.etCatalogSearch)
            .doAfterTextChanged { onQueryChanged(it?.toString().orEmpty()) }
    }

    fun render(empty: EmptyReason?) {
        // Sin nada guardado no hay qué buscar
        searchField.isVisible = empty != EmptyReason.NO_DATA
        tvEmpty.isVisible = empty != null
        when (empty) {
            EmptyReason.NO_DATA -> tvEmpty.setText(noDataText)
            EmptyReason.NO_RESULTS -> tvEmpty.setText(R.string.sin_resultados)
            null -> Unit
        }
    }
}
