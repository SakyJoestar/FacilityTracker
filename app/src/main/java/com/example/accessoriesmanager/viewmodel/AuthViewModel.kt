package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.connectivity.ConnectivityObserver
import com.example.accessoriesmanager.model.AuthStatus
import com.example.accessoriesmanager.repository.AuthRepository
import com.google.firebase.FirebaseNetworkException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repo: AuthRepository,
    private val connectivityObserver: ConnectivityObserver
) : ViewModel() {

    private val _status = MutableStateFlow<AuthStatus>(AuthStatus.Idle)
    val status: StateFlow<AuthStatus> = _status.asStateFlow()

    fun login(email: String, password: String) =
        authenticate("Inicio de sesión exitoso", "Error al iniciar sesión") {
            repo.login(email, password)
        }

    fun register(name: String, email: String, password: String) =
        authenticate("Registro exitoso", "Error al registrarse") {
            repo.register(name, email, password)
        }

    fun loginWithGoogleToken(idToken: String) =
        authenticate("Inicio con Google exitoso", "Error al iniciar con Google") {
            repo.loginWithGoogle(idToken)
        }

    /** `true` si hay internet; si no, publica el error para que la pantalla lo muestre. */
    fun checkConnection(): Boolean {
        if (connectivityObserver.isOnline.value) return true
        _status.value = AuthStatus.Error(NO_CONNECTION_MESSAGE)
        return false
    }

    /** Google falló antes de entregar el token: informa la causa real. */
    fun onGoogleSignInFailed(isNetworkError: Boolean) {
        if (isNetworkError) _status.value = AuthStatus.Error(NO_CONNECTION_MESSAGE)
        else if (checkConnection()) _status.value = AuthStatus.Error("Error al iniciar con Google")
    }

    private fun authenticate(
        successMessage: String,
        fallbackError: String,
        action: suspend () -> Unit
    ) {
        if (!checkConnection()) return
        viewModelScope.launch {
            _status.value = AuthStatus.Loading
            _status.value = try {
                action()
                AuthStatus.Success(successMessage)
            } catch (e: FirebaseNetworkException) {
                // La red se cayó a mitad del intento
                AuthStatus.Error(NO_CONNECTION_MESSAGE)
            } catch (e: Exception) {
                AuthStatus.Error(e.localizedMessage ?: fallbackError)
            }
        }
    }

    fun resetStatus() {
        _status.value = AuthStatus.Idle
    }

    private companion object {
        const val NO_CONNECTION_MESSAGE = "Sin conexión a internet. Revisa tu red e inténtalo de nuevo."
    }
}
