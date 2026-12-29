package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.BrandFilterState
import com.example.accessoriesmanager.model.CatalogList
import com.example.accessoriesmanager.model.Headquarter
import com.example.accessoriesmanager.model.Vehicle
import com.example.accessoriesmanager.model.searchCatalogByBrand
import com.example.accessoriesmanager.model.usedVehiclePrefixes
import com.example.accessoriesmanager.repository.HeadquarterRepository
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
class HeadquarterViewModel @Inject constructor(
    private val repository: HeadquarterRepository,
    private val vehicleRepository: VehicleRepository
) : ViewModel() {

    // ---------- LISTA ----------
    private val _items = MutableStateFlow<List<Headquarter>>(emptyList())
    val items: StateFlow<List<Headquarter>> = _items

    // ---------- LISTA QUE SE VE (con el buscador y el filtro aplicados) ----------
    private val _loaded = MutableStateFlow(false)
    private val _query = MutableStateFlow("")
    private val _brands = MutableStateFlow<Set<String>>(emptySet())
    private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
    val visible: StateFlow<CatalogList<Headquarter>> =
        combine(_items, _loaded, _query, _brands, _vehicles) { all, loaded, query, brands, vehicles ->
            searchCatalogByBrand(all, loaded, query, brands, vehicles, { it.name.orEmpty() }, { it.vehiclePrefixes })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, CatalogList(emptyList(), empty = null))

    /** Solo se ofrecen las marcas que usa alguna sede: elegir otra no mostraría nada. */
    val brandFilter: StateFlow<BrandFilterState> =
        combine(_items, _brands) { all, brands -> BrandFilterState(all.usedVehiclePrefixes(), brands) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, BrandFilterState())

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
        data class Success(val headquarter: Headquarter) : CreateEvent()
        data class Error(val msg: String) : CreateEvent()
    }

    private val _createEvents = MutableSharedFlow<CreateEvent>(extraBufferCapacity = 1)
    val createEvents: SharedFlow<CreateEvent> = _createEvents.asSharedFlow()

    private var listener: ListenerRegistration? = null
    private var vehiclesListener: ListenerRegistration? = null

    // ---------- LISTENER ----------
    fun startListening() {
        if (listener != null) return

        listener = repository.listenHeadquarters(
            onChange = {
                _items.value = it
                _loaded.value = true
            },
            onError = {
                android.util.Log.e("HEADQUARTERS_VM", "Error cargando la lista", it)
                _messages.trySend("No se pudo cargar la lista")
            }
        )
    }

    /**
     * Carga los vehículos para poder buscar sedes por modelo. Va aparte de [startListening] porque el
     * formulario de instalación también usa este ViewModel, pero no este buscador.
     */
    fun startListeningVehicles() {
        if (vehiclesListener != null) return

        vehiclesListener = vehicleRepository.listenVehicles(
            onChange = { _vehicles.value = it },
            // Sin aviso en pantalla: la lista de sedes sí cargó y se puede buscar por nombre y por marca
            onError = { android.util.Log.e("HEADQUARTERS_VM", "Error cargando los vehículos del buscador", it) }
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
                repository.deleteHeadquarter(id)
                _messages.send("Sede eliminada")
            } catch (e: Exception) {
                android.util.Log.e("HEADQUARTERS_VM", "Error eliminando", e)
                _messages.send("No se pudo eliminar la sede")
            }
        }
    }

    // ---------- CREATE ----------
    fun createHeadquarter(name: String, increment: Long) {
        viewModelScope.launch {
            val cleanName = name.trim()

            if (cleanName.isBlank()) {
                _createEvents.tryEmit(CreateEvent.Error("El nombre es obligatorio"))
                return@launch
            }

            if (increment < 0) {
                _createEvents.tryEmit(CreateEvent.Error("El incremento no puede ser negativo"))
                return@launch
            }

            try {
                if (repository.existsByName(cleanName)) {
                    _createEvents.emit(CreateEvent.Error("Ya existe una sede con ese nombre"))
                    return@launch
                }

                val createdId = repository.add(
                    Headquarter(
                        id = "",
                        name = cleanName,
                        increment = increment.toInt()
                    )
                )

                _createEvents.emit(
                    CreateEvent.Success(
                        Headquarter(
                            id = createdId,
                            name = cleanName,
                            increment = increment.toInt()
                        )
                    )
                )

            } catch (e: Exception) {
                android.util.Log.e("HEADQUARTERS_VM", "Error creando sede", e)
                _createEvents.emit(CreateEvent.Error("No se pudo guardar la sede"))
            }
        }
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
