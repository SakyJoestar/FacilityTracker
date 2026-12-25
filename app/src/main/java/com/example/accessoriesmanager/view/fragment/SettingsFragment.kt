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
import com.example.accessoriesmanager.local.entity.PendingEntityType
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.example.accessoriesmanager.local.entity.PendingOperationType
import com.example.accessoriesmanager.sync.SyncManager
import com.example.accessoriesmanager.sync.SyncStatus
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.ThemePreference
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.enclosing
import com.example.accessoriesmanager.ui.showTourOnce
import com.google.android.material.card.MaterialCardView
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
            ?.let { getString(R.string.sesion_iniciada_como, it) } ?: getString(R.string.sesion_iniciada)
        binding.btnLogout.setOnClickListener { showLogoutDialog() }

        // Borra las marcas de "ya visto" y vuelve a Instalaciones, donde arranca el recorrido.
        // Los demás salen la próxima vez que se abra cada pantalla.
        binding.rowTutorial.setOnClickListener {
            OnboardingPrefs.reset(requireContext())
            val nav = findNavController()
            if (!nav.popBackStack(R.id.installationsFragment, false)) nav.navigate(R.id.installationsFragment)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncManager.status.collect { renderSync(it) }
            }
        }

        showTourOnce(OnboardingPrefs.SETTINGS, tourSteps())
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    /** Cada opción está dentro de una tarjeta sin id: se resalta la tarjeta que la contiene. */
    private fun tourSteps(): List<TourStep> {
        fun cardOf(view: View?): View? = view?.enclosing<MaterialCardView>()
        return listOf(
            TourStep(R.string.tour_config_tema_titulo, R.string.tour_config_tema_texto) { cardOf(_binding?.switchDarkMode) },
            TourStep(R.string.tour_config_sync_titulo, R.string.tour_config_sync_texto) { cardOf(_binding?.tvSyncStatus) },
            TourStep(R.string.tour_config_ayuda_titulo, R.string.tour_config_ayuda_texto) { cardOf(_binding?.rowTutorial) },
            TourStep(R.string.tour_config_cuenta_titulo, R.string.tour_config_cuenta_texto) { cardOf(_binding?.btnLogout) }
        )
    }

    // -------------------- Sincronización --------------------

    private fun renderSync(status: SyncStatus) {
        val (icon, text) = when (status) {
            SyncStatus.Synced -> R.drawable.ic_cloud_done to getString(R.string.todo_esta_sincronizado)
            SyncStatus.Syncing -> R.drawable.ic_cloud_upload to getString(R.string.sincronizando)
            SyncStatus.Offline -> R.drawable.ic_cloud_off to
                getString(R.string.sin_conexion_los_cambios_se_guardan)
            is SyncStatus.Error -> R.drawable.ic_cloud_off to
                resources.getQuantityString(R.plurals.cambios_sin_sincronizar, status.failedCount, status.failedCount)
        }
        binding.ivSyncStatus.setImageResource(icon)
        binding.tvSyncStatus.text = text

        // Mismo comportamiento que tenía el icono de la barra: con errores muestra el detalle
        binding.btnSyncAction.isVisible = status is SyncStatus.Error
        binding.btnSyncAction.text = getString(R.string.ver_detalles)
        binding.btnSyncAction.setOnClickListener { showSyncErrorsDialog() }
    }

    private fun showSyncErrorsDialog() {
        viewLifecycleOwner.lifecycleScope.launch {
            val lines = syncManager.failedOperations().map { it.toDisplayLine() }.toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.cambios_pendientes_por_sincronizar))
                .setItems(lines) { _, _ -> }
                .setPositiveButton(getString(R.string.reintentar)) { _, _ -> syncManager.syncNow() }
                .setNegativeButton(getString(R.string.close), null)
                .show()
        }
    }

    /** En la base se guardan nombres internos ("INSTALLATION", "UPDATE"): aquí se muestran en español. */
    private fun PendingOperationEntity.toDisplayLine(): String {
        val item = when (entityType) {
            PendingEntityType.ACCESSORY.name -> getString(R.string.accesorio)
            PendingEntityType.VEHICLE.name -> getString(R.string.vehiculo)
            PendingEntityType.HEADQUARTER.name -> getString(R.string.sede)
            PendingEntityType.INSTALLATION.name -> getString(R.string.instalacion)
            PendingEntityType.CUTOFF.name -> getString(R.string.corte)
            else -> entityType
        }
        val action = when (operationType) {
            PendingOperationType.CREATE.name -> getString(R.string.operacion_crear)
            PendingOperationType.UPDATE.name -> getString(R.string.editar)
            PendingOperationType.DELETE.name -> getString(R.string.eliminar)
            PendingOperationType.MARK_PAID.name -> getString(R.string.operacion_marcar_pago)
            else -> operationType
        }
        return getString(R.string.cambio_pendiente, item, action, lastError ?: getString(R.string.sin_detalles))
    }

    // -------------------- Cerrar sesión --------------------

    private fun showLogoutDialog() {
        viewLifecycleOwner.lifecycleScope.launch {
            val unsynced = syncManager.unsyncedCount()
            val builder = AlertDialog.Builder(requireContext())
            if (unsynced > 0) {
                builder
                    .setTitle(getString(R.string.hay_cambios_sin_sincronizar))
                    .setMessage(getString(R.string.logout_cambios_perdidos, unsynced))
                    .setPositiveButton(getString(R.string.cerrar_sesion)) { _, _ -> logout() }
                    .setNegativeButton(getString(R.string.cancelar), null)
            } else {
                builder
                    .setTitle(getString(R.string.cerrar_sesion))
                    .setMessage(getString(R.string.quieres_cerrar_sesion))
                    .setPositiveButton(getString(R.string.si)) { _, _ -> logout() }
                    .setNegativeButton(getString(R.string.no), null)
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
