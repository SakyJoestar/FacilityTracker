package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.model.Headquarter
import com.example.accessoriesmanager.model.usedVehiclePrefixes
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
class HeadquarterFormViewModel @Inject constructor(
    private val repo: HeadquarterRepository
) : ViewModel() {

    private val _form = MutableStateFlow<Headquarter?>(null)
    val form: StateFlow<Headquarter?> = _form

    private val _state = MutableStateFlow<FormUiState>(FormUiState.Idle)
    val state: StateFlow<FormUiState> = _state

    // ✅ Evento para cerrar pantalla
    private val _closeScreen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val closeScreen: SharedFlow<Unit> = _closeScreen.asSharedFlow()

    /** Los vehículos de esta sede (sin marcas = todos). */
    val vehicleFilter = VehicleFilterEditor()

    init {
        // Se ofrecen los prefijos que ya usa cualquier sede, para no volver a escribirlos
        viewModelScope.launch {
            vehicleFilter.offer(runCatching { repo.getAll().usedVehiclePrefixes() }.getOrDefault(emptyList()))
        }
    }

    fun save(id: String?, nameRaw: String, incrementRaw: String?) {
        val name = nameRaw.trim()

        val increment = incrementRaw?.trim()?.toIntOrNull()
        if (increment == null) {
            _state.value = FormUiState.FieldError("increment", "Escribe un incremento válido")
            return
        }
        if (increment < 0) {
            _state.value = FormUiState.FieldError("increment", "El incremento no puede ser negativo")
            return
        }

        if (name.isBlank()) {
            _state.value = FormUiState.FieldError("name", "El nombre es obligatorio")
            return
        }

        viewModelScope.launch {
            try {
                _state.value = FormUiState.Checking

                val conflict = if (id.isNullOrBlank()) {
                    repo.existsByName(name)
                } else {
                    repo.existsByNameExcludingId(name, id)
                }

                if (conflict) {
                    _state.value = FormUiState.FieldError("name", "Ya existe una sede con ese nombre")
                    return@launch
                }

                _state.value = FormUiState.Saving

                val hq = Headquarter(
                    name = name,
                    increment = increment,
                    vehiclePrefixes = vehicleFilter.state.value.selected
                )

                if (id.isNullOrBlank()) {
                    repo.add(hq)
                } else {
                    repo.update(id, hq)
                }

                _state.value = FormUiState.Success(
                    if (id.isNullOrBlank())
                        "Sede guardada"
                    else
                        "Sede actualizada"
                )

                delay(300) // 👈 demora suave
                _closeScreen.tryEmit(Unit)

            } catch (e: Exception) {
                android.util.Log.e("HEADQUARTER_FORM", "Error guardando sede", e)
                _state.value = FormUiState.Error("No se pudo guardar la sede")
            }
        }
    }

    fun loadById(id: String) = viewModelScope.launch {
        try {
            _state.value = FormUiState.Checking
            val hq = repo.getById(id)
            if (hq != null) {
                _form.value = hq
                vehicleFilter.load(hq.vehiclePrefixes)
                _state.value = FormUiState.Idle
            } else {
                _state.value = FormUiState.Error("No se encontró la sede")
            }
        } catch (e: Exception) {
            android.util.Log.e("HEADQUARTER_FORM", "Error cargando sede", e)
            _state.value = FormUiState.Error("No se pudo cargar la sede")
        }
    }

    fun resetState() {
        _state.value = FormUiState.Idle
    }
}