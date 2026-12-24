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
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.ui.enclosing
import com.example.accessoriesmanager.ui.showTourOnce
import com.example.accessoriesmanager.viewmodel.VehicleFormViewModel
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class VehicleFormFragment : Fragment(R.layout.fragment_form_base) {

    private var _binding: FragmentFormBaseBinding? = null
    private val binding get() = _binding!!

    private val viewModel: VehicleFormViewModel by viewModels()

    private var editId: String? = null

    companion object {
        private const val ARG_ID = "vehicleId"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentFormBaseBinding.bind(view)
        // Segundo getString(R.string.guardar), en la barra superior, por si el teclado tapa el de abajo
        addToolbarSaveAction(binding.btnSave)

        // Inflar campos específicos
        layoutInflater.inflate(
            R.layout.form_vehicle_fields,
            binding.formFieldsContainer,
            true
        )

        val etMake =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etMake)
        val etModel =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etModel)

        // El error va en el contenedor: ahí se ve el texto debajo del campo, no solo un ícono
        val tilMake = etMake.enclosing<TextInputLayout>()
        val tilModel = etModel.enclosing<TextInputLayout>()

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
            OnboardingPrefs.VEHICLE_FORM,
            listOf(
                TourStep(R.string.tour_form_vehiculo_marca_titulo, R.string.tour_form_vehiculo_marca_texto) { tilMake },
                TourStep(R.string.tour_form_vehiculo_modelo_titulo, R.string.tour_form_vehiculo_modelo_texto) { tilModel },
                TourStep(R.string.tour_form_guardar_titulo, R.string.tour_form_guardar_texto) { _binding?.btnSave }
            )
        )

        val normalText = binding.btnSave.text

        // Guardar / Actualizar
        binding.btnSave.setOnClickListener {
            tilMake?.error = null
            tilModel?.error = null

            val make = etMake.text?.toString().orEmpty()
            val model = etModel.text?.toString().orEmpty()

            viewModel.save(
                id = editId,
                makeRaw = make,
                modelRaw = model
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
                                "make" -> tilMake?.error = state.msg
                                "model" -> tilModel?.error = state.msg
                            }
                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }

                        is FormUiState.Success -> {
                            showSnack(state.msg)
                            hideKeyboard()

                            // Solo limpiar si era creación
                            if (!isEditMode) {
                                etMake.setText("")
                                etModel.setText("")
                                etMake.requestFocus()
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
                viewModel.form.collect { vehicle ->
                    vehicle?.let {
                        etMake.setText(it.make)
                        etModel.setText(it.model)
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.closeScreen.collect {
                    hideKeyboard()
                    findNavController().popBackStack()
                }
            }
        }
    }

    private fun setTitles(isEdit: Boolean) {
        binding.tvFormTitle.text = if (isEdit) getString(R.string.editar_vehiculo) else getString(R.string.nuevo_vehiculo)
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.title =
            if (isEdit) getString(R.string.editar_vehiculo) else getString(R.string.nuevo_vehiculo)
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
