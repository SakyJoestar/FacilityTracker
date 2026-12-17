package com.example.accessoriesmanager.ui

import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import androidx.core.view.isVisible
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.viewmodel.DateFilterUi
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import java.time.LocalDate

/**
 * Maneja `view_date_filter_options.xml`, el bloque de opciones de fecha que comparten el modal de
 * filtrar la lista y el de exportar a Excel. Cada modal crea el suyo: comparten código, no selección.
 *
 * @param root vista del modal, que debe incluir ese layout.
 * @param cutoffRanges cortes vigentes y archivados que se pueden elegir.
 * @param showMonth si se ofrece la opción "Mes específico".
 * @param pickDate abre el selector de fecha del sistema.
 */
class DateFilterPicker(
    root: View,
    private val cutoffRanges: List<Pair<LocalDate, LocalDate>>,
    showMonth: Boolean,
    private val formatDate: (LocalDate) -> String,
    private val pickDate: (title: String, onSelected: (LocalDate) -> Unit) -> Unit
) {
    private val cgDate = root.findViewById<ChipGroup>(R.id.cgFilterDate)
    private val tilCutoffHistory = root.findViewById<View>(R.id.tilFilterCutoffHistory)
    private val spinnerCutoffHistory = root.findViewById<Spinner>(R.id.spinnerFilterCutoffHistory)
    private val containerCustom = root.findViewById<View>(R.id.containerFilterCustom)
    private val etFrom = root.findViewById<TextInputEditText>(R.id.etFilterFrom)
    private val etTo = root.findViewById<TextInputEditText>(R.id.etFilterTo)
    private val containerMonth = root.findViewById<View>(R.id.containerFilterMonth)
    private val spinnerMonth = root.findViewById<Spinner>(R.id.spinnerFilterMonth)
    private val spinnerYear = root.findViewById<Spinner>(R.id.spinnerFilterYear)
    private val tvError = root.findViewById<TextView>(R.id.tvFilterError)

    private val years: List<Int>
    private var customFrom: LocalDate? = null
    private var customTo: LocalDate? = null

    init {
        val today = LocalDate.now()
        years = (today.year downTo today.year - 4).toList()

        spinnerCutoffHistory.setOptions(
            cutoffRanges.map { "${formatDate(it.first)} - ${formatDate(it.second)}" }
                .ifEmpty { listOf("No hay cortes guardados") }
        )
        spinnerMonth.setOptions(MONTH_NAMES)
        spinnerMonth.setSelection(today.monthValue - 1)
        spinnerYear.setOptions(years.map { it.toString() })
        root.findViewById<View>(R.id.chipFilterMonth).isVisible = showMonth

        cgDate.setOnCheckedStateChangeListener { _, _ -> refresh() }
        etFrom.setOnClickListener {
            pickDate("Desde") { date ->
                customFrom = date
                etFrom.setText(formatDate(date))
                tvError.isVisible = false
            }
        }
        etTo.setOnClickListener {
            pickDate("Hasta") { date ->
                customTo = date
                etTo.setText(formatDate(date))
                tvError.isVisible = false
            }
        }
        refresh()
    }

    /** Deja marcada la opción [selection], incluido el corte o las fechas que tenía. */
    fun select(selection: DateFilterUi) {
        cgDate.check(
            when (selection) {
                DateFilterUi.UseCutoff -> R.id.chipFilterCutoff
                is DateFilterUi.SpecificCutoff -> {
                    val index = cutoffRanges.indexOf(selection.from to selection.to)
                    if (index >= 0) spinnerCutoffHistory.setSelection(index)
                    R.id.chipFilterCutoffHistory
                }
                is DateFilterUi.Custom -> {
                    customFrom = selection.from
                    customTo = selection.to
                    etFrom.setText(formatDate(selection.from))
                    etTo.setText(formatDate(selection.to))
                    R.id.chipFilterCustom
                }
                is DateFilterUi.Month -> {
                    spinnerMonth.setSelection(selection.month - 1)
                    spinnerYear.setSelection(years.indexOf(selection.year).coerceAtLeast(0))
                    R.id.chipFilterMonth
                }
                DateFilterUi.Last7Days -> R.id.chipFilterLast7
                DateFilterUi.Last30Days -> R.id.chipFilterLast30
                DateFilterUi.Today -> R.id.chipFilterToday
                DateFilterUi.AllTime -> R.id.chipFilterAllTime
            }
        )
    }

    /** Lo elegido, o `null` (mostrando el motivo dentro del modal) si falta completar algo. */
    fun selectionOrShowError(): DateFilterUi? = when (cgDate.checkedChipId) {
        R.id.chipFilterCutoffHistory -> cutoffRanges.getOrNull(spinnerCutoffHistory.selectedItemPosition)
            ?.let { DateFilterUi.SpecificCutoff(it.first, it.second) }
            ?: fail("No hay cortes guardados. Elige otra opción.")
        R.id.chipFilterCustom -> {
            val from = customFrom
            val to = customTo
            if (from != null && to != null) DateFilterUi.Custom(from, to)
            else fail("Selecciona las dos fechas.")
        }
        R.id.chipFilterMonth -> DateFilterUi.Month(
            year = years[spinnerYear.selectedItemPosition],
            month = spinnerMonth.selectedItemPosition + 1
        )
        R.id.chipFilterLast7 -> DateFilterUi.Last7Days
        R.id.chipFilterLast30 -> DateFilterUi.Last30Days
        R.id.chipFilterToday -> DateFilterUi.Today
        R.id.chipFilterAllTime -> DateFilterUi.AllTime
        else -> DateFilterUi.UseCutoff
    }

    fun showError(message: String) {
        tvError.text = message
        tvError.isVisible = true
    }

    private fun fail(message: String): DateFilterUi? {
        showError(message)
        return null
    }

    private fun refresh() {
        val checkedId = cgDate.checkedChipId
        tilCutoffHistory.isVisible = checkedId == R.id.chipFilterCutoffHistory
        containerCustom.isVisible = checkedId == R.id.chipFilterCustom
        containerMonth.isVisible = checkedId == R.id.chipFilterMonth
        tvError.isVisible = false
    }

    private companion object {
        val MONTH_NAMES = listOf(
            "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
        )
    }
}

/**
 * Llena un [ChipGroup] de una sola opción con [options] (texto visible → valor) y deja elegido
 * [selected]. Usado para el "Estado" de los modales de filtrar y exportar.
 */
fun ChipGroup.setSingleChoice(options: List<Pair<String, String>>, selected: String) {
    removeAllViews()
    options.forEach { (label, value) ->
        val chip = LayoutInflater.from(context).inflate(R.layout.item_choice_chip, this, false) as Chip
        chip.id = View.generateViewId()
        chip.text = label
        chip.tag = value
        addView(chip)
        if (value == selected) check(chip.id)
    }
    if (checkedChipId == View.NO_ID) getChildAt(0)?.let { check(it.id) }
}

/** Valor (no el texto) de la opción elegida en un grupo llenado con [setSingleChoice]. */
fun ChipGroup.selectedValue(): String? = findViewById<Chip>(checkedChipId)?.tag as? String

/** Llena un [Spinner] con textos usando los layouts estándar de Android. */
fun Spinner.setOptions(options: List<String>) {
    adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options)
        .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
}
