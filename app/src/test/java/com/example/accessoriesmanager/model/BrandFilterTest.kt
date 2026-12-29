package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrandFilterTest {

    private val vehicles = listOf(
        Vehicle(id = "1", make = "Suzuki", model = "Swift"),
        Vehicle(id = "2", make = "Suzuki", model = "Grand Vitara"),
        Vehicle(id = "3", make = "Ford", model = "Fiesta"),
        Vehicle(id = "4", make = "Mazda", model = "CX-30"),
    )

    private val headquarters = listOf(
        Headquarter(name = "Palmira", vehiclePrefixes = listOf("Suzuki")),
        Headquarter(name = "Cali", vehiclePrefixes = listOf("Suzuki", "Ford")),
        Headquarter(name = "Novena", vehiclePrefixes = listOf("Ford Fiesta")),
        Headquarter(name = "Norte", vehiclePrefixes = listOf("Chevrolet")),
        Headquarter(name = "Centro"), // todas las marcas
    )

    private fun search(
        query: String = "",
        brands: Set<String> = emptySet(),
        all: List<Headquarter> = headquarters,
        loaded: Boolean = true
    ) = searchCatalogByBrand(all, loaded, query, brands, vehicles, { it.name.orEmpty() }, { it.vehiclePrefixes })

    private fun names(query: String = "", vararg brands: String) =
        search(query, brands.toSet()).items.map { it.name }

    // -------------------- Filtro por marcas --------------------

    @Test
    fun `sin marcas elegidas salen todas`() {
        assertEquals(headquarters, search().items)
    }

    @Test
    fun `con varias marcas basta tener una`() {
        assertEquals(listOf("Cali", "Novena", "Norte"), names("", "Chevrolet", "Ford"))
    }

    @Test
    fun `las que son para todas las marcas no salen al filtrar`() {
        assertEquals(listOf("Norte"), names("", "Chevrolet"))
    }

    @Test
    fun `una marca incluye a las que solo usan un modelo de ella, pero no al reves`() {
        assertEquals(listOf("Cali", "Novena"), names("", "Ford"))
        assertEquals(listOf("Novena"), names("", "Ford Fiesta"))
    }

    @Test
    fun `la marca se compara sin mayusculas ni tildes`() {
        assertEquals(listOf("Palmira", "Cali"), names("", "SUZÚKI"))
    }

    // -------------------- Buscador --------------------

    @Test
    fun `busca por cualquier parte del nombre`() {
        assertEquals(listOf("Palmira"), names("mira"))
        assertEquals(listOf("Centro"), names("centro"))
    }

    @Test
    fun `busca por marca aunque no haya vehiculos de ella en el catalogo`() {
        assertEquals(listOf("Palmira", "Cali"), names("suzuki"))
        assertEquals(listOf("Norte"), names("chevro"))
    }

    @Test
    fun `busca por modelo segun el catalogo de vehiculos`() {
        assertEquals(listOf("Palmira", "Cali"), names("swift"))
        assertEquals(listOf("Palmira", "Cali"), names("vitara"))
        assertEquals(listOf("Palmira", "Cali"), names("Suzuki - Sw"))
        assertEquals(listOf("Cali", "Novena"), names("fiesta"))
    }

    @Test
    fun `un modelo cuya marca no usa ninguna no encuentra nada, ni las de todas las marcas`() {
        assertEquals(emptyList<String>(), names("CX-30"))
    }

    @Test
    fun `marca y modelo se buscan desde el inicio de una palabra`() {
        // "ord" está dentro de "Ford", pero nadie busca así y traería resultados que confunden
        assertEquals(emptyList<String>(), names("ord"))
    }

    @Test
    fun `el buscador y el filtro se aplican juntos`() {
        assertEquals(listOf("Cali"), names("swift", "Ford"))
    }

    // -------------------- Mensaje de lista vacía --------------------

    @Test
    fun `filtrar sin coincidencias avisa que no hay resultados, no que no hay datos`() {
        assertEquals(EmptyReason.NO_RESULTS, search(brands = setOf("Kia")).empty)
        assertEquals(EmptyReason.NO_RESULTS, search(query = "bogota").empty)
    }

    @Test
    fun `sin datos avisa que no hay datos aunque haya filtro`() {
        assertEquals(EmptyReason.NO_DATA, search(brands = setOf("Ford"), all = emptyList()).empty)
    }

    @Test
    fun `mientras carga no muestra ningun mensaje`() {
        assertNull(search(brands = setOf("Ford"), all = emptyList(), loaded = false).empty)
    }
}
