package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Test

class InstallationLabelsTest {

    // -------------------- headquarterLabelFromAny --------------------

    @Test
    fun `headquarterLabelFromAny with null returns empty string`() {
        assertEquals("", headquarterLabelFromAny(null))
    }

    @Test
    fun `headquarterLabelFromAny with plain string trims it`() {
        assertEquals("Sede Norte", headquarterLabelFromAny("  Sede Norte  "))
    }

    @Test
    fun `headquarterLabelFromAny with legacy map reads the name field`() {
        val legacy = mapOf("name" to " Sede Sur ", "increment" to 1000L)
        assertEquals("Sede Sur", headquarterLabelFromAny(legacy))
    }

    @Test
    fun `headquarterLabelFromAny with map missing name returns empty string`() {
        assertEquals("", headquarterLabelFromAny(mapOf("increment" to 1000L)))
    }

    // -------------------- vehicleLabelFromAny --------------------

    @Test
    fun `vehicleLabelFromAny with null returns empty string`() {
        assertEquals("", vehicleLabelFromAny(null))
    }

    @Test
    fun `vehicleLabelFromAny with plain string trims it`() {
        assertEquals("Toyota Hilux", vehicleLabelFromAny("  Toyota Hilux  "))
    }

    @Test
    fun `vehicleLabelFromAny with legacy map joins make and model`() {
        val legacy = mapOf("make" to " Toyota ", "model" to " Hilux ")
        assertEquals("Toyota - Hilux", vehicleLabelFromAny(legacy))
    }

    @Test
    fun `vehicleLabelFromAny with only make in map skips the separator`() {
        val legacy = mapOf("make" to "Toyota", "model" to null)
        assertEquals("Toyota", vehicleLabelFromAny(legacy))
    }

    @Test
    fun `vehicleLabelFromAny with empty map returns empty string`() {
        assertEquals("", vehicleLabelFromAny(emptyMap<String, Any?>()))
    }

    // -------------------- Título y subtítulo de la tarjeta --------------------

    @Test
    fun `el titulo usa el primer identificador en orden Orden Serie Placa`() {
        assertEquals("Orden 9001", installationTitle(9001, "S-4411", "ABC123"))
        assertEquals("Serie S-4411", installationTitle(null, "S-4411", "ABC123"))
        assertEquals("Placa ABC123", installationTitle(null, "  ", "ABC123"))
    }

    @Test
    fun `sin ningun identificador el titulo no queda en blanco`() {
        assertEquals("Sin identificador", installationTitle(null, null, ""))
    }

    @Test
    fun `el subtitulo lleva el vehiculo y los identificadores que no son titulo`() {
        assertEquals(
            "Toyota - Corolla · Serie S-4411 · Placa ABC123",
            installationSubtitle("Toyota - Corolla", 9001, "S-4411", "ABC123")
        )
        assertEquals("Toyota - Corolla", installationSubtitle("Toyota - Corolla", null, null, "ABC123"))
        assertEquals("Placa ABC123", installationSubtitle("", null, "S-4411", "ABC123"))
    }
}
