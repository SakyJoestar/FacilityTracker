package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.Accessory
import com.example.accessoriesmanager.model.BrandFilterState
import com.example.accessoriesmanager.model.CatalogList
import com.example.accessoriesmanager.model.Vehicle
import com.example.accessoriesmanager.model.distinctPrefixes
import com.example.accessoriesmanager.model.searchCatalogByBrand
import com.example.accessoriesmanager.repository.AccessoryRepository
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
class AccessoryViewModel @Inject constructor(
    private val repository: AccessoryRepository,
    private val vehicleRepository: VehicleRepository
) : ViewModel() {

    // ---------- LISTA ----------
    private val _items = MutableStateFlow<List<Accessory>>(emptyList())
    val items: StateFlow<List<Accessory>> = _items

    // ---------- LISTA QUE SE VE (con el buscador y el filtro aplicados) ----------
    private val _loaded = MutableStateFlow(false)
    private val _query = MutableStateFlow("")
    private val _brands = MutableStateFlow<Set<String>>(emptySet())
    private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
    val visible: StateFlow<CatalogList<Accessory>> =
        combine(_items, _loaded, _query, _brands, _vehicles) { all, loaded, query, brands, vehicles ->
            searchCatalogByBrand(all, loaded, query, brands, vehicles, { it.name }, { it.vehiclePrefixes })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogList(emptyList(), empty = null))

    /** Solo se ofrecen las marcas que usa algún accesorio: elegir otra no mostraría nada. */
    val brandFilter: StateFlow<BrandFilterState> =
        combine(_items, _brands) { all, brands ->
            BrandFilterState(all.flatMap { it.vehiclePrefixes }.distinctPrefixes(), brands)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, BrandFilterState())

    fun onQueryChanged(query: String) {
        _query.value = query
    }

    /** Vacío = sin filtro. */
    fun setBrandFilter(brands: Set<String>) {
        _brands.value = brands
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
    private var vehiclesListener: ListenerRegistration? = null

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

    /**
     * Carga los vehículos para poder buscar accesorios por modelo. Va aparte de [startListening] porque
     * el formulario de instalación también usa este ViewModel, pero no este buscador.
     */
    fun startListeningVehicles() {
        if (vehiclesListener != null) return

        vehiclesListener = vehicleRepository.listenVehicles(
            onChange = { _vehicles.value = it },
            // Sin aviso en pantalla: la lista de accesorios sí cargó y se puede buscar por nombre y por marca
            onError = { android.util.Log.e("ACCESSORIES_VM", "Error cargando los vehículos del buscador", it) }
        )
    }

    fun stopListening() {
        listener?.remove()
        listener = null
        vehiclesListener?.remove()
        vehiclesListener = null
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
