package com.example.accessoriesmanager.view

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.AppBarMainBinding
import com.example.accessoriesmanager.databinding.ActivityMainBinding
import com.example.accessoriesmanager.ui.QuickMenu
import com.example.accessoriesmanager.ui.ThemePreference
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourOverlay
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.showTooltip
import androidx.recyclerview.widget.RecyclerView
import com.example.accessoriesmanager.viewmodel.MainUiViewModel
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.accessoriesmanager.sync.SyncManager
import com.example.accessoriesmanager.sync.SyncStatus
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: AppBarMainBinding
    private lateinit var content: ActivityMainBinding
    private lateinit var navController: NavController
    private lateinit var auth: FirebaseAuth

    private var quickMenuDialog: AlertDialog? = null
    private var toolsMenuOpen = false
    private var tour: TourOverlay? = null

    private val mainUi: MainUiViewModel by viewModels()

    @Inject lateinit var syncManager: SyncManager

    private val rootDestinations = setOf(
        R.id.installationsFragment,
        R.id.accessoriesFragment,
        R.id.headquartersFragment,
        R.id.vehiclesFragment
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        binding = AppBarMainBinding.inflate(layoutInflater)

        ThemePreference.apply(ThemePreference.isDark(this))

        setContentView(binding.root)

        content = binding.contentMain
        auth = FirebaseAuth.getInstance()

        setSupportActionBar(binding.toolbar)

        // ---------- NAV CONTROLLER ----------
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController

        if (savedInstanceState == null) {
            val navGraph = navController.navInflater.inflate(R.navigation.nav_graph)
            navGraph.setStartDestination(
                if (auth.currentUser != null)
                    R.id.installationsFragment
                else
                    R.id.loginFragment
            )
            navController.graph = navGraph
        }

        setupActionBarWithNavController(navController)
        content.bottomNav.setupWithNavController(navController)

        // ---------- SINCRONIZACIÓN (ícono de la barra) ----------
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(syncManager.status, syncManager.pendingCount) { status, pending -> status to pending }
                    .collect { (status, pending) -> renderSyncIcon(status, pending) }
            }
        }
        binding.btnSync.setOnClickListener { showSyncMessage() }

        // ---------- HERRAMIENTAS ----------
        content.fabTools.setOnClickListener { setToolsMenuOpen(!toolsMenuOpen) }
        content.fabExport.setOnClickListener {
            setToolsMenuOpen(false)
            // El modal vive en Instalaciones (ahí se cargan los datos): se pide y se va para allá
            mainUi.requestExport()
            if (navController.currentDestination?.id != R.id.installationsFragment) {
                content.bottomNav.selectedItemId = R.id.installationsFragment
            }
        }
        content.fabSettings.setOnClickListener {
            setToolsMenuOpen(false)
            navController.navigate(R.id.settingsFragment)
        }
        content.fabCutoffs.setOnClickListener {
            setToolsMenuOpen(false)
            navController.navigate(R.id.cutoffsFragment)
        }

        // ---------- FAB ----------
        // Un clic: crea lo de la pantalla actual (pedido del cliente: crear rápido desde Instalaciones).
        // Mantener presionado: menú completo, para crear cualquier tipo desde cualquier pantalla.
        content.fabAdd.setOnClickListener {
            val form = createFormFor(navController.currentDestination?.id)
            if (form != null) navController.navigate(form) else showQuickMenu()
        }
        content.fabAdd.setOnLongClickListener {
            showQuickMenu()
            true
        }

        // ---------- DESTINATION CHANGES ----------
        navController.addOnDestinationChangedListener { _, destination, _ ->

            quickMenuDialog?.dismiss()
            setToolsMenuOpen(false)

            when (destination.id) {

                R.id.loginFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.GONE
                    supportActionBar?.setDisplayHomeAsUpEnabled(false)
                }

                R.id.headquarterFormFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.nueva_sede_2)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }

                R.id.vehicleFormFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.nuevo_vehiculo_2)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }

                R.id.accessoryFormFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.nuevo_accesorio_2)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }

                R.id.settingsFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.settings)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }

                R.id.cutoffsFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.manage_cutoffs)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }

                R.id.installationFormFragment -> {
                    hideMainUi()
                    binding.appBar.visibility = View.VISIBLE
                    supportActionBar?.title = getString(R.string.nueva_instalacion_2)
                    supportActionBar?.setDisplayHomeAsUpEnabled(true)
                }


                else -> {
                    binding.appBar.visibility = View.VISIBLE
                    content.bottomNav.visibility = View.VISIBLE
                    content.bottomAppBar.visibility = View.VISIBLE
                    content.fabAdd.visibility = View.VISIBLE
                    content.toolsMenu.visibility = View.VISIBLE

                    // La barra ya muestra el nombre de la app arriba; abajo va la sección.
                    supportActionBar?.title = when (destination.id) {
                        R.id.installationsFragment -> getString(R.string.instalaciones)
                        R.id.accessoriesFragment -> getString(R.string.accesorios)
                        R.id.vehiclesFragment -> getString(R.string.vehiculos)
                        R.id.headquartersFragment -> getString(R.string.sedes)
                        else -> destination.label
                    }
                    supportActionBar?.setDisplayHomeAsUpEnabled(
                        destination.id !in rootDestinations
                    )

                    if (destination.id == R.id.installationsFragment) startMainTourIfNeeded()
                }
            }
        }

        // ---------- BACK FÍSICO ----------
        onBackPressedDispatcher.addCallback(this) {
            when (navController.currentDestination?.id) {
                R.id.loginFragment -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
                in rootDestinations -> showExitDialog()
                else -> navController.navigateUp()
            }
        }
    }

    // ---------- FLECHA TOOLBAR ----------
    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                navController.navigateUp()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /**
     * Nube verde si no queda nada por subir; nube rota si hay cambios pendientes (naranja sin
     * internet, roja si fallaron al enviarse); nube con flecha mientras sincroniza.
     */
    private fun renderSyncIcon(status: SyncStatus, pending: Int) {
        val (icon, color) = when {
            status is SyncStatus.Syncing -> R.drawable.ic_cloud_upload to R.color.hero_text
            pending == 0 -> R.drawable.ic_cloud_done to R.color.hero_paid
            status is SyncStatus.Error -> R.drawable.ic_cloud_off to R.color.hero_unpaid
            else -> R.drawable.ic_cloud_off to R.color.hero_partial
        }
        binding.btnSync.setImageResource(icon)
        binding.btnSync.imageTintList = getColorStateList(color)
    }

    /**
     * El mensaje sale de los cambios que siguen en la cola, no del estado: sin internet el estado
     * es siempre "sin conexión", haya o no cambios pendientes.
     */
    private fun showSyncMessage() {
        lifecycleScope.launch {
            val pending = syncManager.unsyncedCount()
            val message = if (pending == 0) getString(R.string.sync_todo_sincronizado)
            else resources.getQuantityString(R.plurals.sync_faltan_cambios, pending, pending)
            // Cuadrito bajo el ícono que se va solo, para no interrumpir (pedido del usuario)
            binding.btnSync.showTooltip(
                message,
                icon = if (pending == 0) R.drawable.ic_cloud_done else R.drawable.ic_cloud_off,
                iconColor = if (pending == 0) R.color.success else R.color.primary
            )
        }
    }

    /** Formulario de creación que corresponde a cada pestaña principal. */
    private fun createFormFor(destinationId: Int?): Int? = when (destinationId) {
        R.id.installationsFragment -> R.id.installationFormFragment
        R.id.accessoriesFragment -> R.id.accessoryFormFragment
        R.id.vehiclesFragment -> R.id.vehicleFormFragment
        R.id.headquartersFragment -> R.id.headquarterFormFragment
        else -> null
    }

    private fun showQuickMenu() {
        if (quickMenuDialog?.isShowing == true) {
            quickMenuDialog?.dismiss()
            return
        }

        toggleFabToClose(true)

        quickMenuDialog = QuickMenu.showQuickMenu(
            activity = this,
            bottomBarHeightPx = content.bottomAppBar.height,
            onSedeClick = {
                navController.navigate(R.id.headquarterFormFragment)
            }, onVehicleClick = {
                navController.navigate(R.id.vehicleFormFragment)
            },
            onAccessoryClick = {
                navController.navigate(R.id.accessoryFormFragment)
            },
            onInstallationClick = {
                navController.navigate(R.id.installationFormFragment)
            }
        ).apply {
            setOnDismissListener {
                toggleFabToClose(false)
                quickMenuDialog = null
            }
        }
    }

    // ---------- TUTORIAL ----------
    /**
     * La primera vez que se llega a Instalaciones (o después de "Ver el tutorial de nuevo" en
     * Configuración) recorre la pantalla principal. Espera un momento para que la pantalla termine
     * de dibujarse; si en ese tiempo el usuario se fue a otra, no se muestra.
     */
    private fun startMainTourIfNeeded() {
        if (tour != null || OnboardingPrefs.isSeen(this, OnboardingPrefs.MAIN)) return
        binding.root.postDelayed({
            if (tour != null || isFinishing) return@postDelayed
            if (navController.currentDestination?.id != R.id.installationsFragment) return@postDelayed
            if (OnboardingPrefs.isSeen(this, OnboardingPrefs.MAIN)) return@postDelayed
            tour = TourOverlay.start(this, mainTourSteps()) {
                tour = null
                OnboardingPrefs.markSeen(this, OnboardingPrefs.MAIN)
            }
        }, TOUR_DELAY_MS)
    }

    private fun mainTourSteps(): List<TourStep> = listOf(
        TourStep(R.string.tour_bienvenida_titulo, R.string.tour_bienvenida_texto),
        TourStep(R.string.tour_secciones_titulo, R.string.tour_secciones_texto) { content.bottomNav },
        TourStep(R.string.tour_resumen_titulo, R.string.tour_resumen_texto) { findViewById(R.id.cardSummary) },
        TourStep(R.string.tour_corte_titulo, R.string.tour_corte_texto) { findViewById(R.id.rowCutoff) },
        TourStep(R.string.tour_buscar_titulo, R.string.tour_buscar_texto) { findViewById(R.id.rowSearchFilter) },
        // Solo si hay al menos una instalación en la lista
        TourStep(R.string.tour_tarjeta_titulo, R.string.tour_tarjeta_texto) {
            findViewById<RecyclerView>(R.id.rvInstallations)?.getChildAt(0)
        },
        TourStep(R.string.tour_nube_titulo, R.string.tour_nube_texto) { binding.btnSync },
        TourStep(R.string.tour_herramientas_titulo, R.string.tour_herramientas_texto) { content.fabTools },
        TourStep(R.string.tour_crear_titulo, R.string.tour_crear_texto) { content.fabAdd }
    )

    // ---------- UI HELPERS ----------
    private fun toggleFabToClose(isOpen: Boolean) {
        content.fabAdd.setImageResource(
            if (isOpen) R.drawable.ic_close else R.drawable.ic_add_24
        )
    }

    private fun hideMainUi() {
        content.bottomNav.visibility = View.GONE
        content.bottomAppBar.visibility = View.GONE
        content.fabAdd.visibility = View.GONE
        content.toolsMenu.visibility = View.GONE
    }

    private fun setToolsMenuOpen(open: Boolean) {
        toolsMenuOpen = open
        content.fabExport.visibility = if (open) View.VISIBLE else View.GONE
        content.fabSettings.visibility = if (open) View.VISIBLE else View.GONE
        content.fabCutoffs.visibility = if (open) View.VISIBLE else View.GONE
        content.fabTools.setImageResource(if (open) R.drawable.ic_close else R.drawable.ic_tools)
        content.fabTools.contentDescription = getString(if (open) R.string.close else R.string.tools)
    }

    private companion object {
        const val TOUR_DELAY_MS = 900L
    }

    private fun showExitDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.salir_de_la_aplicacion))
            .setMessage(getString(R.string.deseas_cerrar_la_app))
            .setPositiveButton(getString(R.string.si_2)) { _, _ -> finish() }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
    }

}
