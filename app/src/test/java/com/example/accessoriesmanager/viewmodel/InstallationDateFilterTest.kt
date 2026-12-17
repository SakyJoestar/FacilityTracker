package com.example.accessoriesmanager.viewmodel

import com.example.accessoriesmanager.report.ReportRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class InstallationDateFilterTest {

    private val today = LocalDate.of(2026, 12, 17)
    private fun day(d: Int) = LocalDate.of(2026, 12, d)
    private val cutoff = CutoffUi.Active(day(1), day(15))

    // ---------- Filtro efectivo ----------

    @Test
    fun `sin corte vigente el filtro por defecto no muestra nada`() {
        assertEquals(
            EffectiveDateFilter.ShowNone,
            effectiveDateFilter(CutoffUi.NoCutoff, DateFilterUi.UseCutoff, today)
        )
    }

    @Test
    fun `el filtro por defecto usa el corte vigente`() {
        assertEquals(
            EffectiveDateFilter.Range(day(1), day(15)),
            effectiveDateFilter(cutoff, DateFilterUi.UseCutoff, today)
        )
    }

    @Test
    fun `todo el tiempo funciona aunque no haya corte`() {
        assertEquals(
            EffectiveDateFilter.ShowAll,
            effectiveDateFilter(CutoffUi.NoCutoff, DateFilterUi.AllTime, today)
        )
    }

    @Test
    fun `ultimos 7 y 30 dias incluyen hoy`() {
        assertEquals(
            EffectiveDateFilter.Range(day(11), today),
            effectiveDateFilter(cutoff, DateFilterUi.Last7Days, today)
        )
        assertEquals(
            EffectiveDateFilter.Range(LocalDate.of(2026, 11, 18), today),
            effectiveDateFilter(cutoff, DateFilterUi.Last30Days, today)
        )
    }

    @Test
    fun `un rango personalizado con las fechas al reves se ordena`() {
        assertEquals(
            EffectiveDateFilter.Range(day(3), day(9)),
            effectiveDateFilter(cutoff, DateFilterUi.Custom(day(9), day(3)), today)
        )
    }

    @Test
    fun `un mes cubre hasta su ultimo dia incluso en bisiesto`() {
        assertEquals(
            EffectiveDateFilter.Range(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)),
            effectiveDateFilter(cutoff, DateFilterUi.Month(2028, 2), today)
        )
    }

    // ---------- Rango del reporte ----------

    @Test
    fun `exportar el corte vigente sin tener corte no exporta todo`() {
        assertNull(reportRangeFor(CutoffUi.NoCutoff, DateFilterUi.UseCutoff, today))
    }

    @Test
    fun `cada seleccion se traduce a su rango de reporte`() {
        assertEquals(
            ReportRange.Range(day(1), day(15)),
            reportRangeFor(cutoff, DateFilterUi.UseCutoff, today)
        )
        assertEquals(
            ReportRange.Range(day(16), day(17)),
            reportRangeFor(cutoff, DateFilterUi.SpecificCutoff(day(16), day(17)), today)
        )
        assertEquals(ReportRange.Month(2026, 11), reportRangeFor(cutoff, DateFilterUi.Month(2026, 11), today))
        assertEquals(ReportRange.All, reportRangeFor(cutoff, DateFilterUi.AllTime, today))
    }

    // ---------- Solape entre cortes ----------

    @Test
    fun `cortes seguidos no se solapan`() {
        assertNull(findOverlap(listOf(day(1) to day(15)), day(16), day(31)))
    }

    @Test
    fun `compartir un solo dia ya es solape`() {
        assertEquals(day(1) to day(15), findOverlap(listOf(day(1) to day(15)), day(15), day(31)))
    }

    @Test
    fun `un corte que contiene a otro o queda dentro se solapa`() {
        val used = listOf(day(5) to day(10))
        assertEquals(used[0], findOverlap(used, day(1), day(31)))
        assertEquals(used[0], findOverlap(used, day(6), day(7)))
    }

    // ---------- Validación al crear y al editar ----------

    private val history = listOf(LocalDate.of(2026, 3, 1) to day(9))
    private val current = day(10) to day(17)

    @Test
    fun `editar el corte vigente encima del historial se rechaza`() {
        // El caso reportado: vigente 03/12-17/12 contra el archivado 01/03-09/12
        assertEquals(
            history[0],
            findCutoffConflict(history, current, day(3), day(17), editingCurrent = true)
        )
    }

    @Test
    fun `editar el corte vigente no choca consigo mismo`() {
        assertNull(findCutoffConflict(history, current, day(10), day(20), editingCurrent = true))
    }

    @Test
    fun `crear un corte nuevo encima del vigente se rechaza`() {
        assertEquals(current, findCutoffConflict(history, current, day(15), day(31), editingCurrent = false))
        assertNull(findCutoffConflict(history, current, day(18), day(31), editingCurrent = false))
    }
}
