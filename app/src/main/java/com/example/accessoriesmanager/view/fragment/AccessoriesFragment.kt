package com.example.accessoriesmanager.view.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentAccessoriesBinding
import com.example.accessoriesmanager.adapter.AccessoryAdapter
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import com.example.accessoriesmanager.viewmodel.AccessoryViewModel
import dagger.hilt.android.AndroidEntryPoint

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
        binding.header.tvHeaderTitle.text = getString(R.string.accesorios)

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

        viewModel.startListening()

        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            viewModel.items.collect { list ->
                adapter.submitList(list)
                binding.header.tvCount.text = list.size.toString()
                binding.header.tvCountLabel.text = resources.getQuantityString(R.plurals.accesorios_en_total, list.size)
            }
        }

        // (Opcional pero recomendado) mostrar errores
        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            viewModel.error.collect { msg ->
                msg?.let { showSnack(it) }
            }
        }
    }

    override fun onDestroyView() {
        viewModel.stopListening()
        _binding = null
        super.onDestroyView()
    }

    private fun showDeleteDialog(id: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.eliminar_accesorio))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(getString(R.string.quieres_eliminar_el_accesorio))
            .setPositiveButton(getString(R.string.eliminar)) { _, _ ->
                viewModel.delete(id)
                showDeletedMessage()
            }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }

    private fun showDeletedMessage() {
        showSnack(getString(R.string.accesorio_eliminado))
    }
}
