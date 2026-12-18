package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PayStateTest {

    private fun inst(state: String? = null, total: Long? = null, paid: Long? = null, unpaid: Long? = null) =
        Installation(state = state, totalWorked = total, totalPaid = paid, totalUnpaid = unpaid)

    @Test
    fun `los estados que guarda la app se reconocen`() {
        assertEquals(PayState.PAID, payStateOf(inst("PAGADO")))
        assertEquals(PayState.INCOMPLETE, payStateOf(inst("PARCIAL")))
        assertEquals(PayState.UNPAID, payStateOf(inst("NO_PAGADO")))
    }

    @Test
    fun `los nombres viejos tambien se reconocen sin importar mayusculas ni espacios`() {
        assertEquals(PayState.PAID, payStateOf(inst("  Paid ")))
        assertEquals(PayState.INCOMPLETE, payStateOf(inst("Abonado")))
        assertEquals(PayState.UNPAID, payStateOf(inst("pendiente")))
        assertEquals(PayState.UNPAID, payStateOf(inst("No Pagado")))
    }

    @Test
    fun `el estado guardado manda sobre los totales`() {
        assertEquals(PayState.PAID, payStateOf(inst("pagado", total = 100, paid = 0, unpaid = 100)))
    }

    @Test
    fun `sin estado reconocido se deduce de los totales`() {
        assertEquals(PayState.PAID, payStateOf(inst(total = 100, paid = 100, unpaid = 0)))
        assertEquals(PayState.INCOMPLETE, payStateOf(inst("raro", total = 100, paid = 40, unpaid = 60)))
        assertEquals(PayState.UNPAID, payStateOf(inst(total = 100, paid = 0, unpaid = 100)))
    }

    @Test
    fun `sin total trabajado queda como no pagado`() {
        assertEquals(PayState.UNPAID, payStateOf(inst()))
        assertEquals(PayState.UNPAID, payStateOf(inst(total = 0, paid = 0, unpaid = 0)))
    }
}
