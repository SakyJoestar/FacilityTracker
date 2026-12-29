package com.example.accessoriesmanager.local.entity

import com.example.accessoriesmanager.model.Accessory
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.Headquarter
import com.example.accessoriesmanager.model.Installation
import com.example.accessoriesmanager.model.InstalledAccessory
import com.example.accessoriesmanager.model.Vehicle
import com.google.firebase.Timestamp
import com.google.gson.Gson
import java.time.LocalDate
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lo que se guarda en Room (modo sin conexión) debe volver igual al leerlo. */
class EntityMappersTest {

    // Room guarda milisegundos: se usa una fecha sin fracción por debajo del milisegundo
    private val created = Timestamp(Date(1_765_000_000_000))
    private val updated = Timestamp(Date(1_765_900_000_000))

    @Test
    fun `una instalacion vuelve igual despues de pasar por Room`() {
        val original = Installation(
            id = "abc", order = 324314, serie = "S1", plate = "P1", warehouse = "1",
            condition = "Nuevo", date = created, headquarter = "Palmira", headquarterId = "h1",
            increment = 10_000, vehicle = "Toyota - Corolla", vehicleId = "v1",
            accessories = listOf(InstalledAccessory(accessoryId = "a1", name = "Pernos", price = 10_000)),
            photos = listOf("https://foto"), state = "NO_PAGADO", totalWorked = 45_000,
            totalPaid = 0, totalUnpaid = 45_000, comment = "ok", createdAt = created, updatedAt = updated
        )
        assertEquals(original, original.toEntity().toModel())
    }

    @Test
    fun `sede y vehiculo viejos guardados como mapa se guardan como texto`() {
        val legacy = Installation(
            id = "x",
            headquarter = mapOf("name" to " Cali "),
            vehicle = mapOf("make" to "Mazda", "model" to "3")
        )
        val entity = legacy.toEntity()
        assertEquals("Cali", entity.headquarterLabel)
        assertEquals("Mazda - 3", entity.vehicleLabel)
    }

    @Test
    fun `sede y vehiculo vacios quedan nulos, no como texto vacio`() {
        val entity = Installation(id = "x", headquarter = " ", vehicle = null).toEntity()
        assertNull(entity.headquarterLabel)
        assertNull(entity.vehicleLabel)
        assertNull(entity.date)
    }

    @Test
    fun `sede guardada antes del filtro queda sin prefijos (todos los vehiculos)`() {
        val old = HeadquarterEntity(id = "h1", name = "Palmira", increment = 0, createdAt = null, updatedAt = null)
        assertEquals(emptyList<String>(), old.toModel().vehiclePrefixes)
    }

    @Test
    fun `accesorio guardado antes de las marcas queda para todas`() {
        val old = AccessoryEntity(id = "a1", name = "Pernos", price = 10_000, createdAt = null, updatedAt = null)
        assertEquals(emptyList<String>(), old.toModel().vehiclePrefixes)
    }

    @Test
    fun `accesorio en la cola conserva sus marcas, y uno encolado antes de las marcas queda para todas`() {
        val accessory = Accessory(id = "a1", name = "Pernos", price = 10_000, vehiclePrefixes = listOf("Suzuki"))
        assertEquals(accessory, Gson().fromJson(Gson().toJson(accessory), Accessory::class.java))

        val old = Gson().fromJson("""{"id":"a1","name":"Pernos","price":10000}""", Accessory::class.java)
        assertEquals(emptyList<String>(), old.vehiclePrefixes)
    }

    @Test
    fun `accesorio, vehiculo y sede vuelven iguales`() {
        val accessory = Accessory(id = "a1", name = "Pernos", price = 10_000, vehiclePrefixes = listOf("Suzuki"), createdAt = created, updatedAt = updated)
        val vehicle = Vehicle(id = "v1", make = "Toyota", model = "Corolla", createdAt = created, updatedAt = null)
        val headquarter = Headquarter(id = "h1", name = "Palmira", increment = 10_000, vehiclePrefixes = listOf("Ford", "Kia"), createdAt = null, updatedAt = updated)

        assertEquals(accessory, accessory.toEntity().toModel())
        assertEquals(vehicle, vehicle.toEntity().toModel())
        assertEquals(headquarter, headquarter.toEntity().toModel())
    }

    @Test
    fun `un corte vuelve igual, tambien despues de pasar por la cola`() {
        val cutoff = Cutoff(LocalDate.of(2026, 12, 16), LocalDate.of(2027, 1, 15), id = "c1")
        assertEquals(cutoff, cutoff.toEntity().toModel())

        val queued = Gson().toJson(cutoff.toEntity())
        assertEquals(cutoff, Gson().fromJson(queued, CutoffEntity::class.java).toModel())
    }

    @Test
    fun `sin id se guarda con id vacio`() {
        assertEquals("", Vehicle(make = "Kia").toEntity().id)
        assertEquals("", Headquarter(name = "Cali").toEntity().id)
    }
}
