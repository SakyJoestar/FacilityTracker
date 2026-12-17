package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado compartido entre MainActivity y sus fragments (con alcance de Activity).
 * Lo usa el botón de herramientas para pedirle a Instalaciones que abra el modal de exportar.
 */
class MainUiViewModel : ViewModel() {

    // Es un StateFlow (y no un evento suelto) para que el pedido no se pierda si Instalaciones
    // todavía no está en pantalla cuando se toca el botón: lo atiende apenas empieza a escuchar.
    private val _exportRequested = MutableStateFlow(false)
    val exportRequested: StateFlow<Boolean> = _exportRequested.asStateFlow()

    fun requestExport() {
        _exportRequested.value = true
    }

    fun onExportHandled() {
        _exportRequested.value = false
    }
}
