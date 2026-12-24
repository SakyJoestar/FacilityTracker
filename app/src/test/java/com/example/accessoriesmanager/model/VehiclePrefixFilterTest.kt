package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehiclePrefixFilterTest {

    private val vehicles = listOf(
        Vehicle(id = "1", make = "Ford", model = "Fiesta"),
        Vehicle(id = "2", make = "Toyota", model = "Corolla"),
        Vehicle(id = "3", make = "Citroën", model = "C3"),
        Vehicle(id = "4", make = "Mazda", model = "Ford"),
    )

    private fun ids(vararg prefixes: String) = vehicles.filterByPrefixes(prefixes.toList()).map { it.id }

    @Test
    fun `sin prefijos salen todos`() {
        assertEquals(listOf("1", "2", "3", "4"), ids())
        assertEquals(listOf("1", "2", "3", "4"), ids("  "))
    }

    @Test
    fun `solo los que empiezan por el prefijo, no los que lo contienen`() {
        assertEquals(listOf("1"), ids("Ford"))
    }

    @Test
    fun `con varios prefijos basta cumplir uno`() {
        assertEquals(listOf("1", "2"), ids("Ford", "Toyota"))
    }

    @Test
    fun `no importan mayusculas, tildes ni espacios`() {
        assertEquals(listOf("3"), ids(" CITROEN "))
    }

    @Test
    fun `se puede filtrar por marca y modelo, con guion o sin el`() {
        assertEquals(listOf("1"), ids("Ford Fie"))
        assertEquals(listOf("1"), ids("Ford - Fie"))
    }

    @Test
    fun `el vehiculo ya elegido se compara por su texto`() {
        assertTrue(matchesVehiclePrefixes("Ford - Fiesta", listOf("Ford")))
        assertFalse(matchesVehiclePrefixes("Toyota - Corolla", listOf("Ford")))
    }

    @Test
    fun `agregar limpia el texto y no repite`() {
        assertEquals(listOf("Ford", "Kia"), listOf("Ford").plusPrefix("  Kia "))
        assertEquals(listOf("Ford"), listOf("Ford").plusPrefix("FORD"))
        assertEquals(listOf("Ford"), listOf("Ford").plusPrefix("   "))
    }

    @Test
    fun `se reutilizan los prefijos de todas las sedes, sin repetir y ordenados`() {
        val headquarters = listOf(
            Headquarter(name = "Ford Novena", vehiclePrefixes = listOf("Ford")),
            Headquarter(name = "Norte", vehiclePrefixes = listOf("Toyota", "ford", "Chevrolet")),
            Headquarter(name = "Sur"),
        )
        assertEquals(listOf("Chevrolet", "Ford", "Toyota"), headquarters.usedVehiclePrefixes())
    }
}
