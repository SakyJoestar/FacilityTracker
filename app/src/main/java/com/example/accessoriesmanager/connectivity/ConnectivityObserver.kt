package com.example.accessoriesmanager.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Tracks whether the device currently has validated internet access. */
@Singleton
class ConnectivityObserver @Inject constructor(
    @ApplicationContext context: Context
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isOnline = MutableStateFlow(currentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        // Dentro de estos callbacks no se le pregunta al sistema por la red activa
        // (activeNetwork / getNetworkCapabilities): la respuesta puede venir desfasada y, al perder
        // la red, devolver la que se acaba de ir, dejando la app "en línea" sin internet.
        // Se usa solo lo que trae cada aviso.
        connectivityManager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            // onAvailable no cambia nada: Android manda enseguida onCapabilitiesChanged para esa
            // red, y ahí se sabe si ya tiene internet comprobado.

            override fun onLost(network: Network) {
                // Se fue la red por defecto. Si hay otra (ej. datos móviles), llegará su propio
                // onAvailable + onCapabilitiesChanged y volverá a quedar en línea.
                _isOnline.value = false
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                _isOnline.value = networkCapabilities.isUsable()
            }
        })
    }

    private fun currentlyOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.isUsable()
    }

    private fun NetworkCapabilities.isUsable(): Boolean =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
