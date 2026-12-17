package com.example.accessoriesmanager.viewmodel

import com.example.accessoriesmanager.report.ReportRange
import java.time.LocalDate
import java.time.YearMonth

// Lógica pura (sin Android) del corte y del filtro de fecha, para poder probarla con tests unitarios.

/**
 * Estado del rango de corte que filtra la pantalla de Instalaciones. Reemplaza al viejo filtro
 * fijo de "últimos 7 días": el usuario elige un rango (desde/hasta) que queda siempre editable.
 * Los rangos ya usados (ver [InstallationViewModel.startNewCutoff]) no se pueden repetir, para
 * no reportar dos veces la misma instalación en cortes distintos.
 */
sealed class CutoffUi {
    object NoCutoff : CutoffUi()
    data class Active(val from: LocalDate, val to: LocalDate) : CutoffUi()
}

/**
 * Un rango de fechas elegido por el usuario. Lo usan, cada uno con su propia selección, el filtro
 * visual de la lista y el modal de exportar a Excel. No toca el corte vigente ni su historial.
 */
sealed class DateFilterUi {
    /** Por defecto: sigue al corte vigente. */
    object UseCutoff : DateFilterUi()
    data class SpecificCutoff(val from: LocalDate, val to: LocalDate) : DateFilterUi()
    data class Custom(val from: LocalDate, val to: LocalDate) : DateFilterUi()

    /** Solo se ofrece al exportar. */
    data class Month(val year: Int, val month: Int) : DateFilterUi()
    object Last7Days : DateFilterUi()
    object Last30Days : DateFilterUi()
    object Today : DateFilterUi()
    object AllTime : DateFilterUi()
}

/** Resultado de combinar el corte vigente con el rango elegido. */
internal sealed class EffectiveDateFilter {
    object ShowAll : EffectiveDateFilter()
    object ShowNone : EffectiveDateFilter()
    data class Range(val from: LocalDate, val to: LocalDate) : EffectiveDateFilter()
}

internal fun effectiveDateFilter(
    cutoff: CutoffUi,
    dateFilter: DateFilterUi,
    today: LocalDate = LocalDate.now()
): EffectiveDateFilter = when (dateFilter) {
    DateFilterUi.UseCutoff -> (cutoff as? CutoffUi.Active)
        ?.let { EffectiveDateFilter.Range(it.from, it.to) }
        ?: EffectiveDateFilter.ShowNone
    is DateFilterUi.SpecificCutoff -> EffectiveDateFilter.Range(dateFilter.from, dateFilter.to)
    is DateFilterUi.Custom -> {
        val (from, to) = normalizeRange(dateFilter.from, dateFilter.to)
        EffectiveDateFilter.Range(from, to)
    }
    is DateFilterUi.Month -> {
        val month = YearMonth.of(dateFilter.year, dateFilter.month)
        EffectiveDateFilter.Range(month.atDay(1), month.atEndOfMonth())
    }
    DateFilterUi.Last7Days -> EffectiveDateFilter.Range(today.minusDays(6), today)
    DateFilterUi.Last30Days -> EffectiveDateFilter.Range(today.minusDays(29), today)
    DateFilterUi.Today -> EffectiveDateFilter.Range(today, today)
    DateFilterUi.AllTime -> EffectiveDateFilter.ShowAll
}

/**
 * Traduce la selección del modal de exportar al rango del reporte.
 *
 * @return `null` si se pidió el corte vigente y no hay ninguno: en ese caso no se debe exportar
 * (antes se exportaba todo sin avisar).
 */
internal fun reportRangeFor(
    cutoff: CutoffUi,
    selection: DateFilterUi,
    today: LocalDate = LocalDate.now()
): ReportRange? {
    if (selection is DateFilterUi.Month) return ReportRange.Month(selection.year, selection.month)
    return when (val effective = effectiveDateFilter(cutoff, selection, today)) {
        EffectiveDateFilter.ShowNone -> null
        EffectiveDateFilter.ShowAll -> ReportRange.All
        is EffectiveDateFilter.Range -> ReportRange.Range(effective.from, effective.to)
    }
}

/** Ordena el rango si el usuario eligió "desde" posterior a "hasta". */
internal fun normalizeRange(from: LocalDate, to: LocalDate): Pair<LocalDate, LocalDate> =
    if (from.isAfter(to)) to to from else from to to

/**
 * Corte ya usado con el que chocaría el rango [from]..[to], o `null` si no hay solape.
 *
 * @param editingCurrent `true` al editar el corte vigente: no se compara consigo mismo (se está
 * reemplazando), pero sí con todo el historial. Al crear uno nuevo se compara también con el vigente.
 */
internal fun findCutoffConflict(
    history: List<Pair<LocalDate, LocalDate>>,
    current: Pair<LocalDate, LocalDate>?,
    from: LocalDate,
    to: LocalDate,
    editingCurrent: Boolean
): Pair<LocalDate, LocalDate>? {
    val toCheck = if (editingCurrent || current == null) history else history + current
    return findOverlap(toCheck, from, to)
}

/** Primer rango de [used] que comparte al menos un día con [from]..[to] (ambos inclusive). */
internal fun findOverlap(
    used: List<Pair<LocalDate, LocalDate>>,
    from: LocalDate,
    to: LocalDate
): Pair<LocalDate, LocalDate>? =
    used.firstOrNull { (usedFrom, usedTo) -> !from.isAfter(usedTo) && !usedFrom.isAfter(to) }
