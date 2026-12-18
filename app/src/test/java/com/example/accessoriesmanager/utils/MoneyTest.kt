package com.example.accessoriesmanager.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun `cero y valores chicos`() {
        assertEquals("$ 0", formatMoney(0))
        assertEquals("$ 950", formatMoney(950))
    }

    @Test
    fun `los miles se separan con punto como en Colombia`() {
        assertEquals("$ 45.000", formatMoney(45_000))
        assertEquals("$ 1.250.000", formatMoney(1_250_000))
    }

    @Test
    fun `los valores negativos conservan el signo`() {
        assertEquals("$ -10.000", formatMoney(-10_000))
    }

    @Test
    fun `varios hilos a la vez no mezclan resultados`() {
        val errors = java.util.Collections.synchronizedList(mutableListOf<String>())
        (1..8).map { i ->
            Thread {
                repeat(500) {
                    val got = formatMoney(1_000L * i)
                    if (got != "$ $i.000") errors += got
                }
            }
        }.onEach { it.start() }.forEach { it.join() }
        assertEquals(emptyList<String>(), errors)
    }
}
