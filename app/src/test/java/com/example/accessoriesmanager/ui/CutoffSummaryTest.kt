package com.example.accessoriesmanager.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Lógica del resumen bajo las fechas del diálogo de corte (el texto sale de strings.xml). */
class CutoffSummaryTest {

    private val today = LocalDate.of(2026, 12, 17)
    private fun d(day: Int, month: Int = 12) = LocalDate.of(2026, month, day)

    @Test
    fun `los dias cuentan el primero y el ultimo`() {
        assertEquals(8, cutoffDays(d(10), d(17)))
        assertEquals(1, cutoffDays(d(1), d(1)))
    }

    @Test
    fun `los dias cruzan meses`() {
        assertEquals(34, cutoffDays(d(28, 11), d(31))) // 3 días de noviembre + 31 de diciembre
    }

    @Test
    fun `corte que contiene hoy`() {
        assertEquals(CutoffTiming.INCLUDES_TODAY, cutoffTiming(d(10), d(17), today))
    }

    @Test
    fun `corte que termina hoy o empieza hoy incluye hoy`() {
        assertEquals(CutoffTiming.INCLUDES_TODAY, cutoffTiming(d(17), d(20), today))
        assertEquals(CutoffTiming.INCLUDES_TODAY, cutoffTiming(d(1), d(17), today))
    }

    @Test
    fun `corte futuro`() {
        assertEquals(CutoffTiming.STARTS_LATER, cutoffTiming(d(18), d(31), today))
    }

    @Test
    fun `corte pasado`() {
        assertEquals(CutoffTiming.ENDED, cutoffTiming(d(1), d(16), today))
    }
}
