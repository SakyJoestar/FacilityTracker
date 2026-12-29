package com.example.accessoriesmanager.form

import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.viewmodel.VehicleFilterEditor
import com.example.accessoriesmanager.viewmodel.VehicleFilterState
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Lista de marcas con check y campo para agregar otra (`view_vehicle_filter.xml`), compartida por los
 * formularios de sede y de accesorio. [allLabel] es el texto de la primera fila ("Todas las marcas").
 * Se crea desde `onViewCreated`.
 */
class VehicleFilterController(
    private val fragment: Fragment,
    root: View,
    private val editor: VehicleFilterEditor,
    @StringRes private val allLabel: Int
) {
    val rows: LinearLayout = root.findViewById(R.id.layoutVehicleFilters)
    private val etNew: TextInputEditText = root.findViewById(R.id.etVehicleFilter)

    init {
        root.findViewById<View>(R.id.btnAddVehicleFilter).setOnClickListener { addTyped() }
        etNew.setOnEditorActionListener { _, _, _ -> addTyped(); true }

        fragment.viewLifecycleOwner.lifecycleScope.launch {
            fragment.viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                editor.state.collect(::render)
            }
        }
    }

    /** También se llama al guardar: si escribió una marca y no tocó +, se agrega igual en vez de perderla. */
    fun addTyped() {
        editor.add(etNew.text?.toString().orEmpty())
        etNew.setText("")
    }

    /**
     * Una fila por opción, con "Todas" de primera. "Todas" está marcada justo cuando no hay ninguna
     * marca elegida; al tocarla se quitan las demás.
     */
    private fun render(state: VehicleFilterState) {
        rows.removeAllViews()

        addRow(fragment.getString(allLabel), state.selected.isEmpty()) {
            // Tocarla estando marcada no cambia el estado (no se redibuja): se deja marcada aquí
            it.isChecked = true
            editor.clear()
        }
        state.options.forEach { prefix ->
            addRow(prefix, prefix in state.selected) { editor.setSelected(prefix, it.isChecked) }
        }
    }

    private fun addRow(text: String, checked: Boolean, onClick: (CheckBox) -> Unit) {
        val row = fragment.layoutInflater.inflate(R.layout.item_vehicle_filter_check, rows, false) as CheckBox
        // Sin guardar su estado: las filas se crean de nuevo desde el ViewModel
        row.isSaveEnabled = false
        row.text = text
        row.isChecked = checked
        row.setOnClickListener { onClick(row) }
        rows.addView(row)
    }
}
