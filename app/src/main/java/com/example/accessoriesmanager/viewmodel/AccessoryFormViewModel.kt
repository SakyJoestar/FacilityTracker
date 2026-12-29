package com.example.accessoriesmanager.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.Accessory
import com.example.accessoriesmanager.repository.AccessoryRepository
import com.example.accessoriesmanager.repository.HeadquarterRepository
import com.example.accessoriesmanager.ui.FormUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccessoryFormViewModel @Inject constructor(
    private val repository: AccessoryRepository,
    private val headquarterRepository: HeadquarterRepository
) : ViewModel() {

    // Para rellenar el form en modo edición
    private val _form = MutableStateFlow<Accessory?>(null)
    val form: StateFlow<Accessory?> = _form

    private val _state = MutableStateFlow<FormUiState>(FormUiState.Idle)
    val state: StateFlow<FormUiState> = _state

    // ✅ Evento para cerrar pantalla (one-shot)
    private val _closeScreen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val closeScreen: SharedFlow<Unit> = _closeScreen.asSharedFlow()

    /** Las marcas para las que sirve este accesorio (sin marcas = todas). */
    val vehicleFilter = VehicleFilterEditor()

    init {
        // Se ofrecen las marcas que ya usa cualquier sede o accesorio, para no volver a escribirlas
        viewModelScope.launch {
            val fromHeadquarters = runCatching { headquarterRepository.getAll().flatMap { it.vehiclePrefixes } }
            val fromAccessories = runCatching { repository.getAll().flatMap { it.vehiclePrefixes } }
            vehicleFilter.offer(fromHeadquarters.getOrDefault(emptyList()) + fromAccessories.getOrDefault(emptyList()))
        }
    }

    fun loadById(id: String) {
        viewModelScope.launch {
            runCatching { repository.getById(id) }
                .onSuccess {
                    vehicleFilter.load(it?.vehiclePrefixes.orEmpty())
                    _form.value = it
                }
                .onFailure {
                    Log.e(TAG, "Error cargando accesorio", it)
                    _state.value = FormUiState.Error("No se pudo cargar el accesorio")
                }
        }
    }

    fun save(
        id: String?,
        nameRaw: String,
        priceRaw: String?
    ) {
        viewModelScope.launch {
            val name = nameRaw.trim()
            val priceText = priceRaw?.trim().orEmpty()

            // ✅ Validaciones básicas
            if (name.isBlank()) {
                _state.value = FormUiState.FieldError("name", "El nombre es obligatorio")
                return@launch
            }

            val price = priceText.toLongOrNull()
            if (price == null) {
                _state.value = FormUiState.FieldError("price", "Escribe un precio válido")
                return@launch
            }
            if (price <= 0L) {
                _state.value = FormUiState.FieldError("price", "El precio debe ser mayor a 0")
                return@launch
            }

            _state.value = FormUiState.Checking

            // ✅ Validar duplicados por nombre
            val exists = runCatching {
                if (id.isNullOrBlank()) {
                    repository.existsByName(name)
                } else {
                    repository.existsByNameExcludingId(name, id)
                }
            }.getOrElse {
                Log.e(TAG, "Error verificando duplicados", it)
                _state.value = FormUiState.Error("No se pudo guardar el accesorio")
                return@launch
            }

            if (exists) {
                _state.value = FormUiState.FieldError("name", "Ya existe un accesorio con ese nombre")
                return@launch
            }

            _state.value = FormUiState.Saving

            // ✅ Guardar o actualizar
            val accessory = Accessory(
                id = id ?: "",
                name = name,
                price = price,
                vehiclePrefixes = vehicleFilter.state.value.selected
            )

            val result = runCatching {
                if (id.isNullOrBlank()) {
                    repository.add(accessory)
                } else {
                    repository.update(id, accessory)
                }
            }

            if (result.isSuccess) {
                _state.value = FormUiState.Success(
                    if (id.isNullOrBlank()) "Accesorio guardado" else "Accesorio actualizado"
                )

                delay(300) // 👈 demora suave para que se vea el mensaje
                _closeScreen.tryEmit(Unit)

            } else {
                Log.e(TAG, "Error guardando accesorio", result.exceptionOrNull())
                _state.value = FormUiState.Error("No se pudo guardar el accesorio")
            }
        }
    }

    fun resetState() {
        _state.value = FormUiState.Idle
    }

    private companion object {
        const val TAG = "ACCESSORY_FORM"
    }
}
