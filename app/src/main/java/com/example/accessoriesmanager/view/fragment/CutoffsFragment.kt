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
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import com.example.accessoriesmanager.databinding.FragmentCutoffsBinding
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.CutoffStatus
import com.example.accessoriesmanager.ui.showCutoffRangeDialog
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
                showCutoffRangeDialog("Editar corte", row.cutoff.from to row.cutoff.to) { from, to ->
                    viewModel.update(row.cutoff, from, to)
                }
            },
            onDelete = ::confirmDelete
        )
        binding.rvCutoffs.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCutoffs.adapter = adapter

        binding.btnNewCutoff.setOnClickListener {
            showCutoffRangeDialog("Nuevo corte", prefill = null) { from, to -> viewModel.create(from, to) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.rows.collect { rows ->
                    adapter.submitList(rows)
                    binding.tvCutoffCount.text = when (rows.size) {
                        1 -> "1 corte"
                        else -> "${rows.size} cortes"
                    }
                    binding.tvEmptyCutoffs.isVisible = rows.isEmpty()
                }
            }
        }
    }

    private fun confirmDelete(row: CutoffsViewModel.Row) {
        val range = row.cutoff.label()
        val message = buildString {
            append("Se eliminará el corte $range. Las instalaciones no se borran.")
            if (row.status == CutoffStatus.CURRENT) {
                val next = viewModel.currentAfterDeleting(row.cutoff)
                append("\n\n")
                append(
                    if (next != null) "Es el corte vigente: pasará a ser vigente ${next.label()}."
                    else "Es el corte vigente: Instalaciones quedará sin corte hasta que crees otro."
                )
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar corte")
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(message)
            .setPositiveButton("Eliminar") { _, _ -> viewModel.delete(row.cutoff) }
            .setNegativeButton("Cancelar", null)
            .show()
            .markDestructive()
    }

    private fun Cutoff.label() = "${from.format(fmt)} - ${to.format(fmt)}"

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
