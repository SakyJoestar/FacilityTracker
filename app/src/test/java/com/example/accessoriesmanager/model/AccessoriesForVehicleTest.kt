package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessoriesForVehicleTest {

    private val catalog = listOf(
        Accessory(id = "1", name = "Estribos", vehiclePrefixes = listOf("Suzuki")),
        Accessory(id = "2", name = "Platón", vehiclePrefixes = listOf("Chevrolet", "Ford")),
        Accessory(id = "3", name = "Pernos"), // todas las marcas
    )

    private fun offered(vehicle: String, fromCatalog: Boolean = true) =
        catalog.forVehicle(vehicle, fromCatalog).offered.map { it.name }

    private fun hidden(vehicle: String, fromCatalog: Boolean = true) =
        catalog.forVehicle(vehicle, fromCatalog).hidden.map { it.name }

    @Test
    fun `se ofrecen los de la marca del vehiculo y los de todas las marcas`() {
        assertEquals(listOf("Estribos", "Pernos"), offered("Suzuki - Swift"))
        assertEquals(listOf("Platón"), hidden("Suzuki - Swift"))
        assertEquals(listOf("Platón", "Pernos"), offered("Ford - Fiesta"))
    }

    @Test
    fun `una marca sin accesorios propios solo ofrece los de todas las marcas`() {
        assertEquals(listOf("Pernos"), offered("Toyota - Corolla"))
    }

    @Test
    fun `sin vehiculo se ofrecen todos`() {
        assertEquals(catalog, catalog.forVehicle("", fromCatalog = false).offered)
        assertEquals(emptyList<String>(), hidden("  "))
    }

    @Test
    fun `un vehiculo escrito a mano filtra si empieza por una marca conocida`() {
        assertEquals(listOf("Estribos", "Pernos"), offered("suzuki alto", fromCatalog = false))
    }

    @Test
    fun `un vehiculo escrito a mano sin marca conocida no esconde nada`() {
        assertEquals(emptyList<String>(), hidden("Suz", fromCatalog = false))
        assertEquals(emptyList<String>(), hidden("Swift", fromCatalog = false))
    }

    @Test
    fun `de los ya agregados se avisan los que no son para el vehiculo`() {
        val installed = listOf(
            InstalledAccessory(accessoryId = "1", name = "Estribos", price = 90_000, isPaid = true),
            InstalledAccessory(accessoryId = "1", name = "Estribos"),
            InstalledAccessory(accessoryId = "3", name = "Pernos"),
            InstalledAccessory(name = "Escrito a mano"),
            InstalledAccessory(),
        )
        assertEquals(listOf("Estribos"), installed.namesIn(catalog.forVehicle("Ford - Fiesta", true).hidden))
        assertEquals(emptyList<String>(), installed.namesIn(catalog.forVehicle("Suzuki - Swift", true).hidden))
    }
}
