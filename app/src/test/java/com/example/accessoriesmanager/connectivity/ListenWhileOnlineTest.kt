package com.example.accessoriesmanager.connectivity

import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class ListenWhileOnlineTest {

    private var registered = 0
    private var removed = 0
    private val errors = mutableListOf<Exception>()

    // Unconfined ejecuta cada cambio de inmediato, sin esperas en el test
    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

    private fun listen(isOnline: MutableStateFlow<Boolean>) =
        scope.listenWhileOnline(isOnline, { errors += it }) {
            registered++
            ListenerRegistration { removed++ }
        }

    @Test
    fun `abrir sin conexion registra el listener cuando vuelve la red`() {
        val online = MutableStateFlow(false)
        listen(online)
        assertEquals(0, registered)

        online.value = true
        assertEquals(1, registered)
        assertEquals(0, removed)
    }

    @Test
    fun `perder y recuperar la red reemplaza el listener sin duplicarlo`() {
        val online = MutableStateFlow(true)
        listen(online)

        online.value = false
        assertEquals(1, removed)

        online.value = true
        assertEquals(2, registered)
        assertEquals(1, removed)
    }

    @Test
    fun `cancelar quita el listener y ya no reacciona a la red`() {
        val online = MutableStateFlow(true)
        listen(online).cancel()
        assertEquals(1, removed)

        online.value = false
        online.value = true
        assertEquals(1, registered)
    }

    @Test
    fun `un error al registrar se informa y se reintenta al volver la red`() {
        val online = MutableStateFlow(true)
        var fail = true
        scope.listenWhileOnline(online, { errors += it }) {
            if (fail) throw IllegalStateException("sin sesión")
            registered++
            ListenerRegistration { removed++ }
        }
        assertEquals("sin sesión", errors.single().message)

        fail = false
        online.value = false
        online.value = true
        assertEquals(1, registered)
    }
}
