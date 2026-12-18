package com.example.accessoriesmanager.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TourNavigatorTest {

    @Test
    fun `recorre todos los pasos en orden y termina`() {
        val nav = TourNavigator(3) { true }
        assertEquals(0, nav.start())
        assertTrue(nav.isFirst)
        assertEquals(1, nav.next())
        assertEquals(2, nav.next())
        assertTrue(nav.isLast)
        assertNull(nav.next())
    }

    @Test
    fun `salta los pasos que no estan en pantalla, hacia adelante y hacia atras`() {
        val available = setOf(0, 2, 4)
        val nav = TourNavigator(5) { it in available }
        nav.start()
        assertEquals(2, nav.next())
        assertEquals(4, nav.next())
        assertTrue(nav.isLast)
        assertEquals(2, nav.back())
        assertEquals(0, nav.back())
    }

    @Test
    fun `atras en el primer paso devuelve null y no se mueve`() {
        val nav = TourNavigator(3) { true }
        nav.start()
        assertNull(nav.back())
        assertEquals(0, nav.current)
    }

    @Test
    fun `sin pasos disponibles no arranca`() {
        assertNull(TourNavigator(3) { false }.start())
        assertNull(TourNavigator(0) { true }.start())
    }

    @Test
    fun `el progreso cuenta solo los pasos disponibles`() {
        val nav = TourNavigator(5) { it != 1 }
        nav.start()
        assertEquals(1 to 4, nav.progress())
        nav.next()
        assertEquals(2 to 4, nav.progress())
    }

    @Test
    fun `la disponibilidad se consulta en el momento`() {
        // La lista termina de cargar mientras se leen los primeros pasos
        var listLoaded = false
        val nav = TourNavigator(3) { it != 1 || listLoaded }
        nav.start()
        assertFalse(nav.isLast)
        listLoaded = true
        assertEquals(1, nav.next())
    }
}

class PlaceTourCardTest {

    private val screen = 2000
    private val gap = 40
    private val card = 400

    @Test
    fun `sin elemento va centrado`() {
        assertEquals(800, placeTourCard(null, null, card, screen, gap))
    }

    @Test
    fun `debajo del elemento si cabe`() {
        assertEquals(340, placeTourCard(100, 300, card, screen, gap))
    }

    @Test
    fun `encima si abajo no cabe`() {
        // Barra de abajo: 1800..2000
        assertEquals(1800 - gap - card, placeTourCard(1800, 2000, card, screen, gap))
    }

    @Test
    fun `elemento muy alto - nunca se sale de la pantalla`() {
        val top = placeTourCard(100, 1900, card, screen, gap)
        assertTrue(top >= gap)
        assertTrue(top + card <= screen - gap)
    }
}
