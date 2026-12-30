package com.example.accessoriesmanager.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class VehicleFilterEditorTest {

    private val editor = VehicleFilterEditor()
    private val options get() = editor.state.value.options
    private val selected get() = editor.state.value.selected

    @Test
    fun `ofrece las marcas ya usadas, ordenadas y sin repetir, sin elegir ninguna`() {
        editor.offer(listOf("Suzuki", "Ford", "FORD"))
        assertEquals(listOf("Ford", "Suzuki"), options)
        assertEquals(emptyList<String>(), selected)
    }

    @Test
    fun `agregar una marca nueva la deja elegida`() {
        editor.add("  Kia ")
        assertEquals(listOf("Kia"), options)
        assertEquals(listOf("Kia"), selected)
    }

    @Test
    fun `agregar una que ya esta en la lista la elige sin duplicarla`() {
        editor.offer(listOf("Ford"))
        editor.add("ford")
        assertEquals(listOf("Ford"), options)
        assertEquals(listOf("Ford"), selected)
    }

    @Test
    fun `agregar vacio no cambia nada`() {
        editor.add("   ")
        assertEquals(VehicleFilterState(), editor.state.value)
    }

    @Test
    fun `al editar se eligen las guardadas, llegue antes o despues la lista de marcas`() {
        editor.offer(listOf("Ford", "Suzuki"))
        editor.load(listOf("ford", "Kia"))
        assertEquals(listOf("Ford", "Suzuki", "Kia"), options)
        assertEquals(listOf("Ford", "Kia"), selected)

        val other = VehicleFilterEditor()
        other.load(listOf("Kia"))
        other.offer(listOf("Ford", "Suzuki"))
        assertEquals(listOf("Ford", "Suzuki", "Kia"), other.state.value.options)
        assertEquals(listOf("Kia"), other.state.value.selected)
    }

    @Test
    fun `si la lista de marcas llega despues y la escribe distinto, sigue elegida`() {
        editor.load(listOf("ford"))
        editor.offer(listOf("Ford"))
        assertEquals(listOf("Ford"), options)
        assertEquals(listOf("Ford"), selected)
    }

    @Test
    fun `elegir todas quita las elegidas pero las deja en la lista`() {
        editor.add("Ford")
        editor.add("Kia")
        editor.setSelected("Ford", false)
        assertEquals(listOf("Kia"), selected)

        editor.clear()
        assertEquals(listOf("Ford", "Kia"), options)
        assertEquals(emptyList<String>(), selected)
    }
}
