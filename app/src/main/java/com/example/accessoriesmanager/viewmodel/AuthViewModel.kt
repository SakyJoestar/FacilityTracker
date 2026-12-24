package com.example.accessoriesmanager.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.connectivity.ConnectivityObserver
import com.example.accessoriesmanager.model.AuthStatus
import com.example.accessoriesmanager.repository.AuthRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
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
        authenticate("Inicio de sesión exitoso", "No se pudo iniciar sesión. Inténtalo de nuevo.") {
            repo.login(email, password)
        }

    fun register(name: String, email: String, password: String) =
        authenticate("Registro exitoso", "No se pudo crear la cuenta. Inténtalo de nuevo.") {
            repo.register(name, email, password)
        }

    fun loginWithGoogleToken(idToken: String) =
        authenticate("Inicio con Google exitoso", GOOGLE_ERROR_MESSAGE) {
            repo.loginWithGoogle(idToken)
        }

    /**
     * El mensaje es el mismo exista o no la cuenta, para no revelar qué correos están registrados.
     * No pasa por `Loading` porque ese estado cambia los botones a "Iniciando sesión…".
     */
    fun sendPasswordReset(email: String) {
        if (!checkConnection()) return
        viewModelScope.launch {
            _status.value = try {
                repo.sendPasswordReset(email)
                AuthStatus.Info(PASSWORD_RESET_MESSAGE)
            } catch (e: FirebaseNetworkException) {
                AuthStatus.Error(NO_CONNECTION_MESSAGE)
            } catch (e: FirebaseTooManyRequestsException) {
                AuthStatus.Error(TOO_MANY_REQUESTS_MESSAGE)
            } catch (e: FirebaseAuthInvalidUserException) {
                AuthStatus.Info(PASSWORD_RESET_MESSAGE)
            } catch (e: Exception) {
                Log.w(TAG, "Falló el envío del enlace de recuperación", e)
                AuthStatus.Error(
                    authErrorMessage((e as? FirebaseAuthException)?.errorCode)
                        ?: "No se pudo enviar el enlace. Inténtalo de nuevo."
                )
            }
        }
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
        else if (checkConnection()) _status.value = AuthStatus.Error(GOOGLE_ERROR_MESSAGE)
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
            } catch (e: FirebaseTooManyRequestsException) {
                AuthStatus.Error(TOO_MANY_REQUESTS_MESSAGE)
            } catch (e: Exception) {
                Log.w(TAG, "Falló la autenticación", e)
                AuthStatus.Error(authErrorMessage((e as? FirebaseAuthException)?.errorCode) ?: fallbackError)
            }
        }
    }

    fun resetStatus() {
        _status.value = AuthStatus.Idle
    }

    private companion object {
        const val TAG = "AuthViewModel"
        const val TOO_MANY_REQUESTS_MESSAGE = "Demasiados intentos. Espera unos minutos e inténtalo de nuevo."
        const val PASSWORD_RESET_MESSAGE =
            "Si ese correo tiene una cuenta, te enviamos un enlace. Revisa también el correo no deseado."
        const val GOOGLE_ERROR_MESSAGE = "No se pudo iniciar con Google. Inténtalo de nuevo."
        const val NO_CONNECTION_MESSAGE = "Sin conexión a internet. Revisa tu red e inténtalo de nuevo."
    }
}
