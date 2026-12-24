package com.example.accessoriesmanager.ui

/** Shared save/load state for the Accessory, Headquarter, Vehicle and Installation forms. */
sealed class FormUiState {
    data object Idle : FormUiState()
    data object Checking : FormUiState()
    data object Saving : FormUiState()

    // Clases normales y no `data class`: StateFlow no reemite un valor igual al anterior, así que
    // guardar dos veces con el mismo error no mostraría nada la segunda vez.

    /** [field] identifies which input the error belongs to (e.g. "name", "price"). */
    class FieldError(val field: String, val msg: String) : FormUiState()

    class Error(val msg: String) : FormUiState()

    data class Success(val msg: String) : FormUiState()
}
