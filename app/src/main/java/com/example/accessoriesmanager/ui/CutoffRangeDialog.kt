package com.example.accessoriesmanager.ui

import android.app.DatePickerDialog
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.accessoriesmanager.R
import com.google.android.material.textfield.TextInputEditText
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val uiDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Modal "desde / hasta" para crear o editar un corte. Lo usan Instalaciones y Gestionar cortes.
 *
 * @param onConfirm guarda el rango y devuelve `null` si salió bien, o el mensaje de error, que se
 * muestra dentro del modal sin cerrarlo (ej. "se solapa con otro corte").
 */
fun Fragment.showCutoffRangeDialog(
    title: String,
    prefill: Pair<LocalDate, LocalDate>?,
    onConfirm: (from: LocalDate, to: LocalDate) -> String?
) {
    val view = layoutInflater.inflate(R.layout.dialog_cutoff_range, null)
    val etFrom = view.findViewById<TextInputEditText>(R.id.etCutoffFrom)
    val etTo = view.findViewById<TextInputEditText>(R.id.etCutoffTo)
    val tvError = view.findViewById<TextView>(R.id.tvCutoffError)

    var selectedFrom = prefill?.first
    var selectedTo = prefill?.second
    selectedFrom?.let { etFrom.setText(it.format(uiDate)) }
    selectedTo?.let { etTo.setText(it.format(uiDate)) }

    fun pickDate(pickerTitle: String, initial: LocalDate?, onSelected: (LocalDate) -> Unit) {
        tvError.isVisible = false
        val start = initial ?: LocalDate.now()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day -> onSelected(LocalDate.of(year, month + 1, day)) },
            start.year, start.monthValue - 1, start.dayOfMonth
        ).apply { setTitle(pickerTitle) }.show()
    }

    etFrom.setOnClickListener {
        pickDate("Desde", selectedFrom) { selectedFrom = it; etFrom.setText(it.format(uiDate)) }
    }
    etTo.setOnClickListener {
        pickDate("Hasta", selectedTo ?: selectedFrom) { selectedTo = it; etTo.setText(it.format(uiDate)) }
    }

    val dialog = AlertDialog.Builder(requireContext())
        .setTitle(title)
        .setView(view)
        .setPositiveButton("Confirmar", null)
        .setNegativeButton("Cancelar", null)
        .create()

    // El botón positivo se reemplaza para que un error no cierre el modal
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val from = selectedFrom
            val to = selectedTo
            val error = if (from == null || to == null) "Selecciona las dos fechas." else onConfirm(from, to)
            if (error != null) {
                tvError.text = error
                tvError.isVisible = true
            } else {
                dialog.dismiss()
            }
        }
    }
    dialog.show()
}
