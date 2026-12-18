package com.example.accessoriesmanager.view.fragment

import com.example.accessoriesmanager.viewmodel.HeadquarterViewModel
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentHeadquartersBinding
import com.example.accessoriesmanager.adapter.HeadquarterAdapter
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.markDestructive
import com.example.accessoriesmanager.ui.tintedIcon
import dagger.hilt.android.AndroidEntryPoint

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
        binding.header.tvHeaderTitle.text = getString(R.string.sedes)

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

        viewModel.startListening()

        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            viewModel.items.collect { list ->
                adapter.submitList(list)
                binding.header.tvCount.text = list.size.toString()
                binding.header.tvCountLabel.text = resources.getQuantityString(R.plurals.sedes_en_total, list.size)
            }
        }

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
            .setTitle(getString(R.string.eliminar_sede))
            .setIcon(requireContext().tintedIcon(R.drawable.ic_delete, R.color.error))
            .setMessage(getString(R.string.quieres_eliminar_la_sede))
            .setPositiveButton(getString(R.string.eliminar)) { _, _ ->
                viewModel.delete(id)
                showDeletedMessage()
            }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
            .markDestructive()
    }

    private fun showDeletedMessage() {
        showSnack(getString(R.string.sede_eliminada))
    }

}
