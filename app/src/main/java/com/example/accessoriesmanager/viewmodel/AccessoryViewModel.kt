package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.CatalogList
import com.example.accessoriesmanager.model.Accessory
import com.example.accessoriesmanager.model.searchCatalog
import com.example.accessoriesmanager.repository.AccessoryRepository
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
class AccessoryViewModel @Inject constructor(
    private val repository: AccessoryRepository
) : ViewModel() {

    // ---------- LISTA ----------
    private val _items = MutableStateFlow<List<Accessory>>(emptyList())
    val items: StateFlow<List<Accessory>> = _items

    // ---------- LISTA QUE SE VE (con el buscador aplicado) ----------
    private val _loaded = MutableStateFlow(false)
    private val _query = MutableStateFlow("")
    val visible: StateFlow<CatalogList<Accessory>> =
        combine(_items, _loaded, _query) { all, loaded, query ->
            searchCatalog(all, loaded, query) { it.name }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogList(emptyList(), empty = null))

    fun onQueryChanged(query: String) {
        _query.value = query
    }

    // ---------- MENSAJES (cada uno se muestra una sola vez) ----------
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    // ---------- EVENTOS DE CREACIÓN ----------
    sealed class CreateEvent {
        data class Success(val accessory: Accessory) : CreateEvent()
        data class Error(val msg: String) : CreateEvent()
    }

    private val _createEvents = MutableSharedFlow<CreateEvent>(extraBufferCapacity = 1)
    val createEvents: SharedFlow<CreateEvent> = _createEvents.asSharedFlow()

    private var listener: ListenerRegistration? = null

    // ---------- LISTENER ----------
    fun startListening() {
        if (listener != null) return

        listener = repository.listenAccessories(
            onChange = {
                _items.value = it
                _loaded.value = true
            },
            onError = {
                android.util.Log.e("ACCESSORIES_VM", "Error cargando la lista", it)
                _messages.trySend("No se pudo cargar la lista")
            }
        )
    }

    fun stopListening() {
        listener?.remove()
        listener = null
    }

    // ---------- DELETE ----------
    fun delete(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAccessory(id)
                _messages.send("Accesorio eliminado")
            } catch (e: Exception) {
                android.util.Log.e("ACCESSORIES_VM", "Error eliminando", e)
                _messages.send("No se pudo eliminar el accesorio")
            }
        }
    }

    // ---------- CREATE ----------
    fun createAccessory(name: String, price: Long) {
        viewModelScope.launch {
            val cleanName = name.trim()

            // Validaciones
            if (cleanName.isBlank()) {
                _createEvents.tryEmit(CreateEvent.Error("El nombre es obligatorio"))
                return@launch
            }
            if (price <= 0) {
                _createEvents.tryEmit(CreateEvent.Error("El precio debe ser mayor a 0"))
                return@launch
            }

            try {
                // Duplicado
                if (repository.existsByName(cleanName)) {
                    _createEvents.emit(
                        CreateEvent.Error("Ya existe un accesorio con ese nombre")
                    )
                    return@launch
                }

                // Crear en Firestore
                val createdId = repository.add(
                    Accessory(
                        id = "",
                        name = cleanName,
                        price = price
                    )
                )

                // Emitir éxito con objeto real
                _createEvents.emit(
                    CreateEvent.Success(
                        Accessory(
                            id = createdId,
                            name = cleanName,
                            price = price
                        )
                    )
                )

            } catch (e: Exception) {
                android.util.Log.e("ACCESSORIES_VM", "Error creando accesorio", e)
                _createEvents.emit(CreateEvent.Error("No se pudo guardar el accesorio"))
            }
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
