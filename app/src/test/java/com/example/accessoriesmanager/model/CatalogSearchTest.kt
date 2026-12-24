package com.example.accessoriesmanager.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogSearchTest {

    private val names = listOf("Alarma", "Cámara de reversa", "Radio con pantalla")

    private fun search(query: String, all: List<String> = names, loaded: Boolean = true) =
        searchCatalog(all, loaded, query) { it }

    @Test
    fun `sin busqueda muestra todo`() {
        assertEquals(names, search("  ").items)
        assertNull(search("").empty)
    }

    @Test
    fun `busca en cualquier parte sin contar mayusculas ni tildes`() {
        assertEquals(listOf("Cámara de reversa"), search("CAMARA").items)
        assertEquals(listOf("Radio con pantalla"), search("pant").items)
    }

    @Test
    fun `sin coincidencias avisa que no hay resultados`() {
        val result = search("polarizado")
        assertEquals(emptyList<String>(), result.items)
        assertEquals(EmptyReason.NO_RESULTS, result.empty)
    }

    @Test
    fun `catalogo vacio avisa que no hay datos aunque haya texto en el buscador`() {
        assertEquals(EmptyReason.NO_DATA, search("", all = emptyList()).empty)
        assertEquals(EmptyReason.NO_DATA, search("algo", all = emptyList()).empty)
    }

    @Test
    fun `mientras carga no muestra ningun mensaje`() {
        assertNull(search("", all = emptyList(), loaded = false).empty)
    }
}
