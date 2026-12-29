package com.example.accessoriesmanager.view.fragment

import com.example.accessoriesmanager.viewmodel.HeadquarterViewModel
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentHeadquartersBinding
import com.example.accessoriesmanager.adapter.HeadquarterAdapter
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.showBrandFilterDialog
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.showTourOnce
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HeadquartersFragment : Fragment() {

    private var _binding: FragmentHeadquartersBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HeadquarterViewModel by viewModels()
    private lateinit var adapter: HeadquarterAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHeadquartersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = HeadquarterAdapter(
            onView = { _ -> },
            onEdit = { hq ->
                val bundle = Bundle().apply {
                    putString("hqId", hq.id)
                }
                findNavController().navigate(R.id.action_headquartersFragment_to_headquarterFormFragment, bundle)
            },
            onDelete = { hq ->
                hq.id?.let { id ->
                    showDeleteDialog(id)
                }
            }
        )

        binding.recyclerHeadquarters.adapter = adapter
        binding.recyclerHeadquarters.setHasFixedSize(true)

        val header = CatalogHeader(
            binding.root,
            R.string.vacio_sedes,
            viewModel::onQueryChanged,
            noResultsText = R.string.sin_resultados_sedes
        )
        header.setUpBrandFilter(
            onOpen = { showBrandFilterDialog(viewModel.brandFilter.value, viewModel::setBrandFilter) },
            onClear = { viewModel.setBrandFilter(emptySet()) }
        )
        showTourOnce(OnboardingPrefs.HEADQUARTERS, tourSteps(header))

        viewModel.startListening()
        viewModel.startListeningVehicles()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.visible.collect { list ->
                        adapter.submitList(list.items)
                        header.render(list.empty)
                    }
                }
                launch { viewModel.brandFilter.collect(header::renderBrandFilter) }
                launch { viewModel.messages.collect { showSnack(it) } }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.stopListening()
        _binding = null
        super.onDestroyView()
    }

    private fun tourSteps(header: CatalogHeader): List<TourStep> = listOf(
        TourStep(R.string.tour_sedes_titulo, R.string.tour_sedes_texto),
        // Los tres siguientes, solo si ya hay algo en la lista (y el filtro, solo si hay marcas)
        TourStep(R.string.tour_catalogo_buscar_titulo, R.string.tour_catalogo_buscar_marca_texto) { header.searchField },
        TourStep(R.string.tour_catalogo_filtrar_titulo, R.string.tour_catalogo_filtrar_texto) { header.filterButton },
        TourStep(R.string.tour_catalogo_tarjeta_titulo, R.string.tour_sedes_tarjeta_texto) {
            _binding?.recyclerHeadquarters?.getChildAt(0)
        },
        TourStep(R.string.tour_sedes_crear_titulo, R.string.tour_catalogo_crear_texto) {
            activity?.findViewById(R.id.fab_add)
        }
    )

    private fun showDeleteDialog(id: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.eliminar_sede))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(getString(R.string.quieres_eliminar_la_sede))
            .setPositiveButton(getString(R.string.eliminar)) { _, _ ->
                viewModel.delete(id)
            }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }

}
