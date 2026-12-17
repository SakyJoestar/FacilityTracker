package com.example.accessoriesmanager.connectivity

import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Mantiene un listener de Firestore registrado solo mientras hay conexión: lo quita al perderla y
 * registra uno nuevo al recuperarla, lo que hace que Firestore vuelva a entregar la lista completa.
 *
 * @param register registra el listener; si lanza una excepción se informa por [onError].
 * @return el trabajo a cancelar para dejar de escuchar (también quita el listener activo).
 */
fun CoroutineScope.listenWhileOnline(
    isOnline: StateFlow<Boolean>,
    onError: (Exception) -> Unit,
    register: () -> ListenerRegistration
): Job = launch {
    // collectLatest cancela el bloque anterior en cada cambio de conexión, y eso ejecuta el finally.
    isOnline.collectLatest { online ->
        if (!online) return@collectLatest
        val registration = try {
            register()
        } catch (e: Exception) {
            onError(e)
            return@collectLatest
        }
        try {
            awaitCancellation()
        } finally {
            registration.remove()
        }
    }
}
