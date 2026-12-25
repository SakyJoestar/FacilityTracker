package com.example.accessoriesmanager.ui

import android.app.DatePickerDialog
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.accessoriesmanager.R
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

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
    onConfirm: suspend (from: LocalDate, to: LocalDate) -> String?
) {
    val view = layoutInflater.inflate(R.layout.dialog_cutoff_range, null)
    val etFrom = view.findViewById<TextInputEditText>(R.id.etCutoffFrom)
    val etTo = view.findViewById<TextInputEditText>(R.id.etCutoffTo)
    val tvError = view.findViewById<TextView>(R.id.tvCutoffError)
    val tvSummary = view.findViewById<TextView>(R.id.tvCutoffSummary)

    var selectedFrom = prefill?.first
    var selectedTo = prefill?.second
    selectedFrom?.let { etFrom.setText(it.format(uiDate)) }
    selectedTo?.let { etTo.setText(it.format(uiDate)) }

    // Debajo de las fechas: cuántos días tiene el corte y si es futuro, ya pasó o incluye hoy
    fun refreshSummary() {
        val from = selectedFrom
        val to = selectedTo
        tvSummary.isVisible = from != null && to != null
        if (from == null || to == null) return
        val start = minOf(from, to)
        val end = maxOf(from, to)
        val days = cutoffDays(start, end)
        val timing = when (cutoffTiming(start, end, LocalDate.now())) {
            CutoffTiming.STARTS_LATER -> getString(R.string.empieza_el, start.format(uiDate))
            CutoffTiming.ENDED -> getString(R.string.ya_termino)
            CutoffTiming.INCLUDES_TODAY -> getString(R.string.incluye_hoy)
        }
        tvSummary.text = getString(
            R.string.resumen_corte, resources.getQuantityString(R.plurals.dias, days, days), timing
        )
    }
    refreshSummary()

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
        pickDate(getString(R.string.desde), selectedFrom) { selectedFrom = it; etFrom.setText(it.format(uiDate)); refreshSummary() }
    }
    etTo.setOnClickListener {
        pickDate(getString(R.string.hasta), selectedTo ?: selectedFrom) { selectedTo = it; etTo.setText(it.format(uiDate)); refreshSummary() }
    }

    val dialog = AlertDialog.Builder(requireContext())
        .setTitle(title)
        .setIcon(requireContext().tintedIcon(R.drawable.ic_calendar, R.color.primary))
        .setView(view)
        .setPositiveButton(getString(R.string.guardar), null)
        .setNegativeButton(getString(R.string.cancelar), null)
        .create()

    // El botón positivo se reemplaza para que un error no cierre el modal
    dialog.setOnShowListener {
        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        button.setOnClickListener {
            val from = selectedFrom
            val to = selectedTo
            button.isEnabled = false // dos toques seguidos no deben guardar dos veces
            viewLifecycleOwner.lifecycleScope.launch {
                val error = if (from == null || to == null) getString(R.string.selecciona_las_dos_fechas) else onConfirm(from, to)
                if (error != null) {
                    tvError.text = error
                    tvError.isVisible = true
                    button.isEnabled = true
                } else {
                    dialog.dismiss()
                }
            }
        }
    }
    dialog.show()
}

/** Cuántos días tiene el corte, contando el primero y el último (10/12 a 17/12 = 8). */
internal fun cutoffDays(from: LocalDate, to: LocalDate): Int =
    (ChronoUnit.DAYS.between(from, to) + 1).toInt()

/** Dónde queda el corte respecto a hoy; el texto sale de strings.xml en el diálogo. */
internal enum class CutoffTiming { STARTS_LATER, ENDED, INCLUDES_TODAY }

internal fun cutoffTiming(from: LocalDate, to: LocalDate, today: LocalDate): CutoffTiming = when {
    from.isAfter(today) -> CutoffTiming.STARTS_LATER
    to.isBefore(today) -> CutoffTiming.ENDED
    else -> CutoffTiming.INCLUDES_TODAY
}
