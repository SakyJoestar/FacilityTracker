package com.example.accessoriesmanager.form

import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentFormBaseBinding
import com.example.accessoriesmanager.ui.FormUiState
import com.example.accessoriesmanager.ui.ThousandsSeparatorTextWatcher
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.enclosing
import com.example.accessoriesmanager.ui.showTourOnce
import com.example.accessoriesmanager.viewmodel.AccessoryFormViewModel
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AccessoryFormFragment : Fragment(R.layout.fragment_form_base) {

    private var _binding: FragmentFormBaseBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AccessoryFormViewModel by viewModels()

    private var editId: String? = null

    companion object {
        private const val ARG_ID = "accessoryId"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentFormBaseBinding.bind(view)
        // Segundo getString(R.string.guardar), en la barra superior, por si el teclado tapa el de abajo
        addToolbarSaveAction(binding.btnSave)

        // Inflar campos específicos
        layoutInflater.inflate(
            R.layout.form_accessory_fields,
            binding.formFieldsContainer,
            true
        )

        val etName =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etName)
        val etPrice =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etPrice)

        // ✅ Formatear precio con puntos de miles mientras escribe
        etPrice.addTextChangedListener(ThousandsSeparatorTextWatcher(etPrice))

        // ---------- Marcas ----------
        val vehicleFilter = VehicleFilterController(
            this, binding.formFieldsContainer, viewModel.vehicleFilter, allLabel = R.string.todas_las_marcas
        )

        // Defaults
        etPrice.setText("0")

        // El error va en el contenedor: ahí se ve el texto debajo del campo, no solo un ícono
        val tilName = etName.enclosing<TextInputLayout>()
        val tilPrice = etPrice.enclosing<TextInputLayout>()

        // ¿Edición?
        editId = arguments?.getString(ARG_ID)
        val isEditMode = !editId.isNullOrBlank()

        setTitles(isEditMode)
        binding.btnSave.text = if (isEditMode) getString(R.string.actualizar) else getString(R.string.guardar)

        // Cargar si es edición (desde VM)
        if (isEditMode) {
            viewModel.loadById(editId!!)
        }

        showTourOnce(
            OnboardingPrefs.ACCESSORY_FORM,
            listOf(
                TourStep(R.string.tour_form_accesorio_nombre_titulo, R.string.tour_form_accesorio_nombre_texto) { tilName },
                TourStep(R.string.tour_form_accesorio_precio_titulo, R.string.tour_form_accesorio_precio_texto) { tilPrice },
                TourStep(R.string.tour_form_accesorio_marcas_titulo, R.string.tour_form_accesorio_marcas_texto) { vehicleFilter.rows },
                TourStep(R.string.tour_form_guardar_titulo, R.string.tour_form_guardar_texto) { _binding?.btnSave }
            )
        )

        val normalText = binding.btnSave.text

        // Guardar / Actualizar
        binding.btnSave.setOnClickListener {
            tilName?.error = null
            tilPrice?.error = null
            vehicleFilter.addTyped()

            val name = etName.text?.toString().orEmpty()

            // ✅ quitar puntos para mandar el número limpio al VM
            val priceRaw = etPrice.text
                ?.toString()
                ?.replace(".", "")

            viewModel.save(
                id = editId,
                nameRaw = name,
                priceRaw = priceRaw
            )
        }

        // Estado VM (crear + editar)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    when (state) {
                        is FormUiState.Idle -> {
                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }

                        is FormUiState.Checking -> {
                            binding.btnSave.isEnabled = false
                            binding.btnSave.text = getString(R.string.verificando)
                        }

                        is FormUiState.Saving -> {
                            binding.btnSave.isEnabled = false
                            binding.btnSave.text =
                                if (isEditMode) getString(R.string.actualizando) else getString(R.string.guardando)
                        }

                        is FormUiState.FieldError -> {
                            when (state.field) {
                                "name" -> tilName?.error = state.msg
                                "price" -> tilPrice?.error = state.msg
                            }
                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }

                        is FormUiState.Success -> {
                            showSnack(state.msg)
                            hideKeyboard()

                            // Solo limpiar si era creación
                            if (!isEditMode) {
                                etName.setText("")
                                etPrice.setText("0")
                                etName.requestFocus()
                            }

                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }

                        is FormUiState.Error -> {
                            showSnack(state.msg)
                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }
                    }
                }
            }
        }

        // Cuando cargue el form (modo edición), rellena inputs
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.form.collect { accessory ->
                    accessory?.let {
                        etName.setText(it.name)
                        // ✅ setea el precio y el watcher lo formatea solo
                        etPrice.setText(it.price.toString())
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.closeScreen.collect {
                    findNavController().popBackStack()
                }
            }
        }
    }

    private fun setTitles(isEdit: Boolean) {
        binding.tvFormTitle.text = if (isEdit) getString(R.string.editar_accesorio) else getString(R.string.nuevo_accesorio)
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.title =
            if (isEdit) getString(R.string.editar_accesorio) else getString(R.string.nuevo_accesorio)
    }

    private fun hideKeyboard() {
        val imm =
            requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(requireView().windowToken, 0)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
