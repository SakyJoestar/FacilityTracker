package com.example.accessoriesmanager.view.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.adapter.CutoffAdapter
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import com.example.accessoriesmanager.databinding.FragmentCutoffsBinding
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.CutoffStatus
import com.example.accessoriesmanager.ui.showCutoffRangeDialog
import com.example.accessoriesmanager.ui.showTourOnce
import com.example.accessoriesmanager.viewmodel.CutoffsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/** "Gestionar cortes": se abre desde el botón de herramientas. Crear, editar y eliminar cortes. */
@AndroidEntryPoint
class CutoffsFragment : Fragment() {

    private var _binding: FragmentCutoffsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CutoffsViewModel by viewModels()
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCutoffsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val adapter = CutoffAdapter(
            onEdit = { row ->
                showCutoffRangeDialog(getString(R.string.editar_corte), row.cutoff.from to row.cutoff.to) { from, to ->
                    viewModel.update(row.cutoff, from, to)
                }
            },
            onDelete = ::confirmDelete
        )
        binding.rvCutoffs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCutoffs.adapter = adapter

        binding.btnNewCutoff.setOnClickListener {
            showCutoffRangeDialog(getString(R.string.nuevo_corte), prefill = null) { from, to -> viewModel.create(from, to) }
        }

        showTourOnce(
            OnboardingPrefs.CUTOFFS,
            listOf(
                TourStep(R.string.tour_cortes_titulo, R.string.tour_cortes_texto),
                TourStep(R.string.tour_cortes_nuevo_titulo, R.string.tour_cortes_nuevo_texto) { _binding?.btnNewCutoff },
                // Solo si ya hay algún corte
                TourStep(R.string.tour_cortes_fila_titulo, R.string.tour_cortes_fila_texto) {
                    _binding?.rvCutoffs?.getChildAt(0)
                }
            )
        )

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.list.collect { (rows, loaded) ->
                    adapter.submitList(rows)
                    binding.tvCutoffCount.text =
                        resources.getQuantityString(R.plurals.cortes_count, rows.size, rows.size)
                    binding.tvEmptyCutoffs.isVisible = loaded && rows.isEmpty()
                }
            }
        }
    }

    private fun confirmDelete(row: CutoffsViewModel.Row) {
        val range = row.cutoff.label()
        val message = buildString {
            append(getString(R.string.eliminar_corte_mensaje, range))
            if (row.status == CutoffStatus.CURRENT) {
                val next = viewModel.currentAfterDeleting(row.cutoff)
                append("\n\n")
                append(
                    if (next != null) getString(R.string.eliminar_corte_siguiente, next.label())
                    else getString(R.string.eliminar_corte_sin_siguiente)
                )
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.eliminar_corte))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(message)
            .setPositiveButton(getString(R.string.eliminar)) { _, _ -> viewModel.delete(row.cutoff) }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }

    private fun Cutoff.label() = "${from.format(fmt)} - ${to.format(fmt)}"

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
