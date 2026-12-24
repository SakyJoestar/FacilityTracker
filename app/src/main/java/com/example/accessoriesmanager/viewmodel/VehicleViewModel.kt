package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.CatalogList
import com.example.accessoriesmanager.model.Vehicle
import com.example.accessoriesmanager.model.searchCatalog
import com.example.accessoriesmanager.repository.VehicleRepository
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VehicleViewModel @Inject constructor(
    private val repository: VehicleRepository
) : ViewModel() {

    // ---------- LISTA ----------
    private val _items = MutableStateFlow<List<Vehicle>>(emptyList())
    val items: StateFlow<List<Vehicle>> = _items

    // ---------- LISTA QUE SE VE (con el buscador aplicado) ----------
    private val _loaded = MutableStateFlow(false)
    private val _query = MutableStateFlow("")
    val visible: StateFlow<CatalogList<Vehicle>> =
        combine(_items, _loaded, _query) { all, loaded, query ->
            searchCatalog(all, loaded, query) { it.displayName }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogList(emptyList(), empty = null))

    fun onQueryChanged(query: String) {
        _query.value = query
    }

    // ---------- MENSAJES (cada uno se muestra una sola vez) ----------
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    // ---------- EVENTOS DE CREACIÓN ----------
    sealed class CreateEvent {
        data class Success(val vehicle: Vehicle) : CreateEvent()
        data class Error(val msg: String) : CreateEvent()
    }

    private val _createEvents = MutableSharedFlow<CreateEvent>(extraBufferCapacity = 1)
    val createEvents: SharedFlow<CreateEvent> = _createEvents.asSharedFlow()

    private var listener: ListenerRegistration? = null

    // ---------- LISTENER ----------
    fun startListening() {
        if (listener != null) return

        listener = repository.listenVehicles(
            onChange = {
                _items.value = it
                _loaded.value = true
            },
            onError = {
                android.util.Log.e("VEHICLES_VM", "Error cargando la lista", it)
                _messages.trySend("No se pudo cargar la lista")
            }
        )
    }

    fun stopListening() {
        listener?.remove()
        listener = null
    }

    // ---------- CREATE ----------
    fun createVehicle(make: String, model: String) {
        viewModelScope.launch {
            val mk = make.trim()
            val md = model.trim()

            if (mk.isBlank()) {
                _createEvents.tryEmit(CreateEvent.Error("La marca es obligatoria"))
                return@launch
            }
            if (md.isBlank()) {
                _createEvents.tryEmit(CreateEvent.Error("El modelo es obligatorio"))
                return@launch
            }

            try {
                if (repository.existsByMakeAndModel(mk, md)) {
                    _createEvents.emit(CreateEvent.Error("Ya existe un vehículo con esa marca y ese modelo"))
                    return@launch
                }

                val createdId = repository.add(
                    Vehicle(
                        id = "",
                        make = mk,
                        model = md
                    )
                )

                _createEvents.emit(
                    CreateEvent.Success(
                        Vehicle(
                            id = createdId,
                            make = mk,
                            model = md
                        )
                    )
                )
            } catch (e: Exception) {
                android.util.Log.e("VEHICLES_VM", "Error creando vehículo", e)
                _createEvents.emit(CreateEvent.Error("No se pudo guardar el vehículo"))
            }
        }
    }

    // ---------- DELETE (optimista) ----------
    fun delete(id: String) {
        viewModelScope.launch {
            val previous = _items.value

            // ✅ 1) Quita de la lista ya (UI se actualiza sin recargar)
            _items.value = previous.filterNot { it.id == id }

            // ✅ 2) Borra en Firestore
            runCatching { repository.deleteVehicle(id) }
                .onSuccess { _messages.send("Vehículo eliminado") }
                .onFailure {
                    // Si falló, restauras la lista y muestras error
                    android.util.Log.e("VEHICLES_VM", "Error eliminando", it)
                    _items.value = previous
                    _messages.send("No se pudo eliminar el vehículo")
                }
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
