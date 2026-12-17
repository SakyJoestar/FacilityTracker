package com.example.accessoriesmanager.view.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentSettingsBinding
import com.example.accessoriesmanager.local.AppDatabase
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.example.accessoriesmanager.sync.SyncManager
import com.example.accessoriesmanager.sync.SyncStatus
import com.example.accessoriesmanager.ui.ThemePreference
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Configuración: tema, estado de sincronización y cerrar sesión (antes eran iconos de la barra superior). */
@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    @Inject lateinit var syncManager: SyncManager
    @Inject lateinit var appDatabase: AppDatabase
    @Inject lateinit var auth: FirebaseAuth

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // El valor se pone ANTES del listener: si no, al recrearse la pantalla por el cambio de
        // tema, el listener se dispararía solo.
        binding.switchDarkMode.isChecked = ThemePreference.isDark(requireContext())
        binding.switchDarkMode.setOnCheckedChangeListener { _, checked ->
            ThemePreference.set(requireContext(), checked)
        }

        binding.tvAccount.text = auth.currentUser?.email
            ?.let { "Sesión iniciada como $it" } ?: "Sesión iniciada"
        binding.btnLogout.setOnClickListener { showLogoutDialog() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncManager.status.collect { renderSync(it) }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    // -------------------- Sincronización --------------------

    private fun renderSync(status: SyncStatus) {
        val (icon, text) = when (status) {
            SyncStatus.Synced -> R.drawable.ic_sync_done to "Todo está sincronizado"
            SyncStatus.Syncing -> R.drawable.ic_sync_syncing to "Sincronizando…"
            SyncStatus.Offline -> R.drawable.ic_sync_offline to
                "Sin conexión. Los cambios se guardan en el teléfono y se enviarán al volver internet."
            is SyncStatus.Error -> R.drawable.ic_sync_error to
                "${status.failedCount} cambio(s) no se pudieron sincronizar"
        }
        binding.ivSyncStatus.setImageResource(icon)
        binding.tvSyncStatus.text = text

        // Mismo comportamiento que tenía el icono de la barra: con errores muestra el detalle
        binding.btnSyncAction.isVisible = status is SyncStatus.Error
        binding.btnSyncAction.text = "Ver detalles"
        binding.btnSyncAction.setOnClickListener { showSyncErrorsDialog() }
    }

    private fun showSyncErrorsDialog() {
        viewLifecycleOwner.lifecycleScope.launch {
            val lines = syncManager.failedOperations().map { it.toDisplayLine() }.toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle("Cambios pendientes por sincronizar")
                .setItems(lines) { _, _ -> }
                .setPositiveButton("Reintentar") { _, _ -> syncManager.syncNow() }
                .setNegativeButton("Cerrar", null)
                .show()
        }
    }

    private fun PendingOperationEntity.toDisplayLine(): String =
        "$entityType · $operationType\n${lastError ?: "Sin detalles"}"

    // -------------------- Cerrar sesión --------------------

    private fun showLogoutDialog() {
        viewLifecycleOwner.lifecycleScope.launch {
            val unsynced = syncManager.unsyncedCount()
            val builder = AlertDialog.Builder(requireContext())
            if (unsynced > 0) {
                builder
                    .setTitle("Hay cambios sin sincronizar")
                    .setMessage(
                        "Si cierras sesión, los cambios que no se han sincronizado se perderán " +
                            "($unsynced). ¿Quieres cerrar sesión de todas formas?"
                    )
                    .setPositiveButton("Cerrar sesión") { _, _ -> logout() }
                    .setNegativeButton("Cancelar", null)
            } else {
                builder
                    .setTitle("Cerrar sesión")
                    .setMessage("¿Quieres cerrar sesión?")
                    .setPositiveButton("Sí") { _, _ -> logout() }
                    .setNegativeButton("No", null)
            }
            builder.show()
        }
    }

    private fun logout() {
        // Scope de la Activity: el trabajo no se cancela aunque esta pantalla se cierre a mitad
        val activity = requireActivity()
        val navController = findNavController()
        activity.lifecycleScope.launch {
            // Room prohíbe clearAllTables() en el hilo principal (lanza IllegalStateException).
            withContext(Dispatchers.IO) { appDatabase.clearAllTables() }
            auth.signOut()
            // Se vacía la pila: "atrás" desde el login no debe volver a pantallas de la sesión cerrada
            navController.navigate(
                R.id.loginFragment,
                null,
                NavOptions.Builder().setPopUpTo(navController.graph.id, true).build()
            )
        }
    }
}
