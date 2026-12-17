package com.example.accessoriesmanager.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CutoffSummaryTest {

    private val today = LocalDate.of(2026, 12, 17)

    @Test
    fun `corte que incluye hoy cuenta los dos extremos`() {
        assertEquals("8 días · incluye hoy", cutoffSummary(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 17), today))
    }

    @Test
    fun `corte futuro dice cuando empieza`() {
        assertEquals("14 días · empieza el 18/12/2026", cutoffSummary(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 31), today))
    }

    @Test
    fun `corte pasado de un solo dia`() {
        assertEquals("1 día · ya terminó", cutoffSummary(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), today))
    }
}
