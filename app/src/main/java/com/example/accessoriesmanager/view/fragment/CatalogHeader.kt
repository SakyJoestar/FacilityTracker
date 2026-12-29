package com.example.accessoriesmanager.view.fragment

import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.model.BrandFilterState
import com.example.accessoriesmanager.model.EmptyReason

/**
 * Parte de arriba que comparten Accesorios, Vehículos y Sedes (`view_catalog_header.xml`): el
 * buscador, el filtro por marcas (solo en las que llaman a [setUpBrandFilter]) y el mensaje cuando
 * la lista no tiene nada que mostrar.
 */
class CatalogHeader(
    root: View,
    @StringRes private val noDataText: Int,
    onQueryChanged: (String) -> Unit,
    @StringRes private val noResultsText: Int = R.string.sin_resultados
) {

    val searchField: View = root.findViewById(R.id.tilCatalogSearch)
    val filterButton: View = root.findViewById(R.id.btnCatalogFilter)
    private val rowSearch: View = root.findViewById(R.id.rowCatalogSearch)
    private val rowFilter: View = root.findViewById(R.id.rowCatalogFilter)
    private val tvFilter: TextView = root.findViewById(R.id.tvCatalogFilter)
    private val btnClearFilter: View = root.findViewById(R.id.btnClearCatalogFilter)
    private val tvEmpty: TextView = root.findViewById(R.id.tvCatalogEmpty)

    init {
        root.findViewById<EditText>(R.id.etCatalogSearch)
            .doAfterTextChanged { onQueryChanged(it?.toString().orEmpty()) }
    }

    fun setUpBrandFilter(onOpen: () -> Unit, onClear: () -> Unit) {
        filterButton.setOnClickListener { onOpen() }
        btnClearFilter.setOnClickListener { onClear() }
    }

    fun render(empty: EmptyReason?) {
        // Sin nada guardado no hay qué buscar
        rowSearch.isVisible = empty != EmptyReason.NO_DATA
        tvEmpty.isVisible = empty != null
        when (empty) {
            EmptyReason.NO_DATA -> tvEmpty.setText(noDataText)
            EmptyReason.NO_RESULTS -> tvEmpty.setText(noResultsText)
            null -> Unit
        }
    }

    fun renderBrandFilter(state: BrandFilterState) {
        filterButton.isVisible = state.options.isNotEmpty()
        rowFilter.isVisible = state.selected.isNotEmpty()
        tvFilter.text = tvFilter.context.getString(R.string.viendo_filtros, state.selected.joinToString(", "))
    }
}
