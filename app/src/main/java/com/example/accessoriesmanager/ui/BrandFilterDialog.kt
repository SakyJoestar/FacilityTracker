package com.example.accessoriesmanager.ui

import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.core.view.children
import androidx.fragment.app.Fragment
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.model.BrandFilterState
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * Modal para elegir una o varias marcas. [onApply] recibe las elegidas; vacío = sin filtro.
 * Quitar todas y tocar "Aplicar" hace lo mismo que "Limpiar filtro".
 */
fun Fragment.showBrandFilterDialog(state: BrandFilterState, onApply: (Set<String>) -> Unit) {
    val view = layoutInflater.inflate(R.layout.dialog_brand_filter, null)
    val group = view.findViewById<ChipGroup>(R.id.cgFilterBrands)
    state.options.forEach { brand ->
        val chip = LayoutInflater.from(group.context).inflate(R.layout.item_choice_chip, group, false) as Chip
        chip.text = brand
        chip.isChecked = brand in state.selected
        group.addView(chip)
    }

    AlertDialog.Builder(requireContext())
        .setTitle(getString(R.string.filtrar_por_marca))
        .setIcon(requireContext().tintedIcon(R.drawable.ic_filter, R.color.primary))
        .setView(view)
        .setPositiveButton(getString(R.string.aplicar)) { _, _ ->
            onApply(group.children.filterIsInstance<Chip>().filter { it.isChecked }.map { it.text.toString() }.toSet())
        }
        .setNeutralButton(getString(R.string.limpiar_filtro)) { _, _ -> onApply(emptySet()) }
        .setNegativeButton(getString(R.string.cancelar), null)
        .show()
}
