package com.example.accessoriesmanager.view.fragment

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
import com.example.accessoriesmanager.databinding.FragmentAccessoriesBinding
import com.example.accessoriesmanager.adapter.AccessoryAdapter
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.showBrandFilterDialog
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.showTourOnce
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import com.example.accessoriesmanager.viewmodel.AccessoryViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AccessoriesFragment : Fragment() {

    private var _binding: FragmentAccessoriesBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AccessoryViewModel by viewModels()
    private lateinit var adapter: AccessoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAccessoriesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = AccessoryAdapter(
            onView = { _ -> },
            onEdit = { accessory ->
                val bundle = Bundle().apply {
                    putString("accessoryId", accessory.id)
                }
                findNavController().navigate(
                    R.id.action_accessoriesFragment_to_accessoryFormFragment,
                    bundle
                )
            },
            onDelete = { accessory ->
                accessory.id.let { id ->
                    if (id.isNotBlank()) showDeleteDialog(id)
                }
            }
        )

        binding.recyclerAccessories.adapter = adapter
        binding.recyclerAccessories.setHasFixedSize(true)

        val header = CatalogHeader(
            binding.root,
            R.string.vacio_accesorios,
            viewModel::onQueryChanged,
            noResultsText = R.string.sin_resultados_accesorios
        )
        header.setUpBrandFilter(
            onOpen = { showBrandFilterDialog(viewModel.brandFilter.value, viewModel::setBrandFilter) },
            onClear = { viewModel.setBrandFilter(emptySet()) }
        )
        showTourOnce(OnboardingPrefs.ACCESSORIES, tourSteps(header))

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
        TourStep(R.string.tour_accesorios_titulo, R.string.tour_accesorios_texto),
        // Los tres siguientes, solo si ya hay algo en la lista (y el filtro, solo si hay marcas)
        TourStep(R.string.tour_catalogo_buscar_titulo, R.string.tour_catalogo_buscar_marca_texto) { header.searchField },
        TourStep(R.string.tour_catalogo_filtrar_titulo, R.string.tour_catalogo_filtrar_texto) { header.filterButton },
        TourStep(R.string.tour_catalogo_tarjeta_titulo, R.string.tour_accesorios_tarjeta_texto) {
            _binding?.recyclerAccessories?.getChildAt(0)
        },
        TourStep(R.string.tour_accesorios_crear_titulo, R.string.tour_catalogo_crear_texto) {
            activity?.findViewById(R.id.fab_add)
        }
    )

    private fun showDeleteDialog(id: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.eliminar_accesorio))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(getString(R.string.quieres_eliminar_el_accesorio))
            .setPositiveButton(getString(R.string.eliminar)) { _, _ ->
                viewModel.delete(id)
            }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }
}
