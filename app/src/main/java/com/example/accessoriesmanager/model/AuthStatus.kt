package com.example.accessoriesmanager.model

sealed class AuthStatus {
    data object Idle : AuthStatus()
    data object Loading : AuthStatus()
    data class Success(val message: String) : AuthStatus()
    data class Error(val message: String) : AuthStatus()

    /** Algo salió bien pero no inicia sesión (ej. se envió el enlace de recuperación). */
    data class Info(val message: String) : AuthStatus()
}
