package com.example.accessoriesmanager.view.fragment

import com.example.accessoriesmanager.utils.formatMoney
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentInstallationsBinding
import com.example.accessoriesmanager.adapter.InstallationAdapter
import com.example.accessoriesmanager.report.ExportResult
import com.example.accessoriesmanager.report.ReportFilter
import com.example.accessoriesmanager.ui.DateFilterPicker
import com.example.accessoriesmanager.ui.selectedValue
import com.example.accessoriesmanager.ui.setSingleChoice
import com.example.accessoriesmanager.ui.showPhotoViewer
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import com.example.accessoriesmanager.ui.showCutoffRangeDialog
import com.example.accessoriesmanager.ui.tintedIcon
import com.google.android.material.chip.ChipGroup
import com.example.accessoriesmanager.model.EmptyReason
import com.example.accessoriesmanager.viewmodel.CutoffUi
import com.example.accessoriesmanager.viewmodel.DateFilterUi
import com.example.accessoriesmanager.viewmodel.InstallationViewModel
import com.example.accessoriesmanager.viewmodel.MainUiViewModel
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@AndroidEntryPoint
class InstallationsFragment : Fragment() {

    private var _binding: FragmentInstallationsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: InstallationViewModel by viewModels()
    private val mainUi: MainUiViewModel by activityViewModels()
    private lateinit var adapter: InstallationAdapter

    private val statusOptions = listOf("Todos", "Pagado", "No Pagado", "Parcial")

    /** Lo que se ve en los botones de estado → el valor que entiende el ViewModel. */
    private fun statusChoices() = listOf(
        getString(R.string.todos) to "Todos",
        getString(R.string.pagadas_2) to "Pagado",
        getString(R.string.incompletas_2) to "Parcial",
        getString(R.string.no_pagadas_2) to "No Pagado"
    )

    private val dateFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())

    private fun LocalDate.formatUi(): String = this.format(dateFormatter)

    // Scroll al volver del form
    private var pendingScrollToTop = false

    // Corte: solo se abre solo la primera vez que no hay ninguno elegido
    private var cutoffAutoShown = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInstallationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // -------------------- Adapter --------------------
        adapter = InstallationAdapter(
            onToggleExpand = { id -> viewModel.toggleExpanded(id) },
            onEdit = { installation ->
                val bundle = Bundle().apply {
                    putString("installationId", installation.id)
                }
                findNavController().navigate(
                    R.id.action_installationsFragment_to_installationFormFragment,
                    bundle
                )
            },
            onDelete = { installation ->
                val id = installation.id.orEmpty()
                if (id.isNotBlank()) showDeleteDialog(id)
            },
            onMark = { installation ->
                showMarkAllDialog(installation)
            },
            onPhotoClick = { installation, position ->
                showPhotoViewer(
                    photos = installation.photos.orEmpty().map(Uri::parse),
                    startPosition = position,
                    onDownload = { current -> viewModel.downloadPhoto(installation, current) }
                )
            }
        )

        binding.rvInstallations.layoutManager =
            androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        binding.rvInstallations.adapter = adapter
        binding.rvInstallations.setHasFixedSize(false)

        setupFiltersUi()

        binding.btnCutoffAction.setOnClickListener {
            showCutoffDialog(CutoffDialogMode.NEW, prefill = null)
        }
        binding.btnCutoffEdit.setOnClickListener {
            showCutoffDialog(CutoffDialogMode.EDIT, viewModel.currentCutoffRange())
        }
        binding.btnOpenFilter.setOnClickListener { showFilterDialog() }
        binding.btnClearFilter.setOnClickListener { viewModel.clearDateFilter() }

        // -------------------- Exportar pedido desde el botón de herramientas --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                mainUi.exportRequested.collect { requested ->
                    if (requested) {
                        mainUi.onExportHandled()
                        showExportDialog()
                    }
                }
            }
        }

        // -------------------- Rango de corte (barra Editar/Nuevo corte) --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.cutoff.collect { state -> renderCutoffBar(state) }
            }
        }

        // -------------------- Filtro visual + estado vacío --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    viewModel.cutoff, viewModel.dateFilter, viewModel.statusFilter
                ) { cutoff, date, status -> Triple(cutoff, date, status) }
                    .collect { (cutoff, date, status) -> renderFilterState(cutoff, date, status) }
            }
        }

        // -------------------- Resumen (bloque superior, siempre visible) --------------------
        val summary = binding

        // -------------------- Listener realtime --------------------
        viewModel.startListening()

        // Flag scroll al crear
        val navController = findNavController()
        navController.currentBackStackEntry
            ?.savedStateHandle
            ?.getLiveData<Boolean>("scrollToTop")
            ?.observe(viewLifecycleOwner) { shouldScroll ->
                if (shouldScroll == true) {
                    pendingScrollToTop = true
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<Boolean>("scrollToTop")
                }
            }

        // -------------------- Lista + expand + scroll --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.items, viewModel.expandedIds) { list, expanded ->
                    list to expanded
                }.collect { (list, expanded) ->
                    adapter.submitWithExpanded(list, expanded) {
                        if (pendingScrollToTop) {
                            pendingScrollToTop = false
                            binding.rvInstallations.scrollToPosition(0)
                        }
                    }
                }
            }
        }

        // -------------------- Lista vacía --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.emptyReason.collect { reason ->
                    binding.tvEmptyList.isVisible = reason != null
                    when (reason) {
                        EmptyReason.NO_DATA -> binding.tvEmptyList.setText(R.string.vacio_instalaciones)
                        EmptyReason.NO_RESULTS -> binding.tvEmptyList.setText(R.string.sin_resultados_instalaciones)
                        null -> Unit
                    }
                }
            }
        }

        // -------------------- Mensajes --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.messages.collect { showSnack(it) }
            }
        }

        // -------------------- Filtro bloqueado offline --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.offlineFilterBlocked.collect {
                    androidx.appcompat.app.AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.sin_conexion))
                        .setMessage(getString(R.string.offline_filtro_bloqueado))
                        .setPositiveButton(getString(R.string.entendido), null)
                        .show()
                }
            }
        }

        // -------------------- Reporte exportado --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.exportResult.collect { result ->
                    Snackbar.make(
                        binding.root,
                        getString(R.string.guardado_en, result.folder, result.fileName),
                        Snackbar.LENGTH_LONG
                    ).setAction(getString(R.string.compartir)) {
                        shareExcelFile(result.uri, result.mimeType)
                    }.show()
                }
            }
        }

        // -------------------- Foto descargada --------------------
        // Toast y no Snackbar: el visor es un diálogo a pantalla completa y taparía el Snackbar
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.photoDownloads.collect { result ->
                    val message = result.fold(
                        onSuccess = { folder -> getString(R.string.foto_guardada_en, folder) },
                        onFailure = { getString(R.string.foto_no_descargada) }
                    )
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                }
            }
        }

        // -------------------- Summary data --------------------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.summary.collect { s ->
                    // El corte ya se ve arriba; solo se aclara cuando el filtro muestra otra cosa
                    summary.tvSummaryTitle.text =
                        if (viewModel.dateFilter.value is DateFilterUi.UseCutoff) getString(R.string.total_trabajado)
                        else getString(R.string.total_trabajado_de, s.title)
                    summary.tvTotalTrabajadoValue.text = formatMoney(s.totalWorked)
                    summary.tvPagadoValue.text = formatMoney(s.totalPaid)
                    summary.tvNoPagadoValue.text = formatMoney(s.totalUnpaid)

                    summary.tvPagadasCount.text = resources.getQuantityString(R.plurals.pagadas_count, s.paidCount, s.paidCount)
                    summary.tvIncompletasCount.text = resources.getQuantityString(R.plurals.incompletas_count, s.partialCount, s.partialCount)
                    summary.tvNoPagadasCount.text = resources.getQuantityString(R.plurals.no_pagadas_count, s.unpaidCount, s.unpaidCount)
                }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.stopListening()
        _binding = null
        super.onDestroyView()
    }

    // -------------------- UI Filtros --------------------

    private fun setupFiltersUi() {
        binding.etSearch.doAfterTextChanged {
            viewModel.onQueryChanged(it?.toString().orEmpty())
        }
    }

    // -------------------- Rango de corte --------------------

    private enum class CutoffDialogMode { EDIT, NEW }

    private fun renderCutoffBar(state: CutoffUi) {
        when (state) {
            is CutoffUi.Active -> {
                binding.tvCutoffStatus.text =
                    getString(R.string.corte_rango, state.from.formatUi(), state.to.formatUi())
                binding.btnCutoffAction.text = getString(R.string.nuevo_corte)
                binding.btnCutoffEdit.isVisible = true
            }

            CutoffUi.NoCutoff -> {
                binding.tvCutoffStatus.text = getString(R.string.sin_corte_vigente)
                binding.btnCutoffAction.text = getString(R.string.nuevo_corte)
                binding.btnCutoffEdit.isVisible = false
            }

            CutoffUi.Loading -> {
                binding.tvCutoffStatus.text = getString(R.string.cargando_cortes)
                binding.btnCutoffEdit.isVisible = false
            }
        }
    }

    /**
     * El filtro visual (modal) es independiente del corte: solo cambia qué se ve en la lista.
     * Solo se fuerza a elegir un corte (auto-abriendo el modal) cuando el filtro sigue en su
     * modo por defecto (seguir al corte) Y no hay ningún corte vigente todavía.
     */
    private fun renderFilterState(cutoff: CutoffUi, filter: DateFilterUi, status: String) {
        val needsCutoff = filter is DateFilterUi.UseCutoff && cutoff is CutoffUi.NoCutoff
        binding.tvEmptyCutoff.isVisible = needsCutoff
        binding.rvInstallations.isVisible = !needsCutoff

        // Cualquier filtro distinto al de por defecto (fecha o estado) tiene que quedar a la vista
        val activeFilters = listOfNotNull(
            filterLabel(filter).takeIf { filter !is DateFilterUi.UseCutoff },
            // El nombre que se ve en los botones de estado, no el valor interno
            statusChoices().firstOrNull { it.second == status && status != statusOptions.first() }?.first
        )
        binding.rowActiveFilter.isVisible = activeFilters.isNotEmpty()
        binding.tvActiveFilter.text = getString(R.string.viendo_filtros, activeFilters.joinToString(" · "))

        if (needsCutoff && !cutoffAutoShown) {
            cutoffAutoShown = true
            showCutoffDialog(CutoffDialogMode.NEW, prefill = null)
        }
    }

    private fun filterLabel(filter: DateFilterUi): String = when (filter) {
        DateFilterUi.UseCutoff -> getString(R.string.corte_vigente)
        is DateFilterUi.SpecificCutoff -> getString(R.string.corte_rango_corto, filter.from.formatUi(), filter.to.formatUi())
        is DateFilterUi.Custom -> "${filter.from.formatUi()} - ${filter.to.formatUi()}"
        is DateFilterUi.Month -> "%02d/%04d".format(filter.month, filter.year)
        DateFilterUi.Last7Days -> getString(R.string.ultimos_7_dias)
        DateFilterUi.Last30Days -> getString(R.string.ultimos_30_dias)
        DateFilterUi.Today -> getString(R.string.hoy)
        DateFilterUi.AllTime -> getString(R.string.todo_el_tiempo)
    }

    private fun newDateFilterPicker(view: View, showMonth: Boolean) = DateFilterPicker(
        root = view,
        cutoffRanges = viewModel.allCutoffRanges(),
        showMonth = showMonth,
        formatDate = { it.formatUi() },
        pickDate = ::showDatePicker
    )

    private fun showFilterDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_filter, null)
        val picker = newDateFilterPicker(view, showMonth = false)
        picker.select(viewModel.dateFilter.value)

        val statusGroup = view.findViewById<ChipGroup>(R.id.cgFilterStatus)
        statusGroup.setSingleChoice(statusChoices(), viewModel.statusFilter.value)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.filtrar_instalaciones))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_filter, R.color.primary))
            .setView(view)
            .setPositiveButton(getString(R.string.aplicar), null)
            .setNeutralButton(getString(R.string.limpiar_filtro)) { _, _ -> viewModel.clearDateFilter() }
            .setNegativeButton(getString(R.string.cancelar), null)
            .create()

        dialog.setOnPositiveClick {
            val selection = picker.selectionOrShowError() ?: return@setOnPositiveClick
            viewModel.setDateFilter(selection)
            viewModel.onStatusFilterChanged(statusGroup.selectedValue() ?: statusOptions.first())
            dialog.dismiss()
        }
        dialog.show()
    }

    /**
     * Reemplaza el click del botón positivo para que NO cierre el modal por su cuenta: así, si
     * falta algo, el error se ve adentro y no se pierde lo elegido. [onClick] decide cuándo cerrar.
     */
    private fun androidx.appcompat.app.AlertDialog.setOnPositiveClick(onClick: () -> Unit) {
        setOnShowListener {
            getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { onClick() }
        }
    }

    private fun showDatePicker(
        title: String,
        onSelected: (LocalDate) -> Unit
    ) {
        val today = LocalDate.now()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                onSelected(LocalDate.of(year, month + 1, day))
            },
            today.year,
            today.monthValue - 1,
            today.dayOfMonth
        ).apply { setTitle(title) }.show()
    }

    private fun showCutoffDialog(mode: CutoffDialogMode, prefill: Pair<LocalDate, LocalDate>?) {
        val title = if (mode == CutoffDialogMode.NEW) getString(R.string.nuevo_corte) else getString(R.string.editar_corte)
        showCutoffRangeDialog(title, prefill) { from, to ->
            val error = when (mode) {
                CutoffDialogMode.EDIT -> viewModel.editCutoff(from, to)
                CutoffDialogMode.NEW -> viewModel.createCutoff(from, to)
            }
            // Un corte futuro no reemplaza al vigente: se avisa para que no parezca que no pasó nada
            if (error == null && mode == CutoffDialogMode.NEW && minOf(from, to).isAfter(LocalDate.now())) {
                showSnack(getString(R.string.corte_futuro_guardado, minOf(from, to).formatUi()))
            }
            error
        }
    }

    // -------------------- Exportar Excel --------------------

    /** Tiene sus propios filtros: no lee ni modifica los que estén puestos en la pantalla. */
    private fun showExportDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_export_report, null)
        val picker = newDateFilterPicker(view, showMonth = true)

        val statusGroup = view.findViewById<ChipGroup>(R.id.cgExportStatus)
        statusGroup.setSingleChoice(statusChoices(), statusOptions.first())

        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.export_excel))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_excel, R.color.success))
            .setView(view)
            .setPositiveButton(getString(R.string.generar), null)
            .setNegativeButton(getString(R.string.cancelar), null)
            .create()

        dialog.setOnPositiveClick {
            val selection = picker.selectionOrShowError() ?: return@setOnPositiveClick
            val range = viewModel.reportRange(selection)
            if (range == null) {
                picker.showError(getString(R.string.no_hay_un_corte_vigente_elige))
                return@setOnPositiveClick
            }
            viewModel.exportReport(ReportFilter(range, statusGroup.selectedValue() ?: statusOptions.first()))
            showSnack(getString(R.string.generando_reporte))
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun shareExcelFile(uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.compartir_reporte)))
    }

    // -------------------- Dialogs --------------------

    private fun showDeleteDialog(id: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.eliminar_instalacion))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(getString(R.string.quieres_eliminar_la_instalacion))
            .setPositiveButton(getString(R.string.eliminar)) { _, _ ->
                viewModel.delete(id)
            }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }

    private fun showMarkAllDialog(installation: com.example.accessoriesmanager.model.Installation) {
        val id = installation.id.orEmpty()
        if (id.isBlank()) return

        val isPaid = (installation.totalUnpaid ?: 0L) == 0L
        val targetPaid = !isPaid

        val title = if (targetPaid) getString(R.string.marcar_como_pagados) else getString(R.string.marcar_como_no_pagados)
        val message = if (targetPaid) {
            getString(R.string.desea_marcar_como_pagados_todos_los)
        } else {
            getString(R.string.desea_marcar_como_no_pagados_todos)
        }

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(getString(R.string.si)) { _, _ ->
                viewModel.markAllAccessoriesPaid(id, targetPaid)
            }
            .setNegativeButton(getString(R.string.no), null)
            .show()
    }
}
