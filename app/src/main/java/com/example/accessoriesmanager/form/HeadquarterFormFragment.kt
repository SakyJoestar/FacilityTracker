package com.example.accessoriesmanager.form

import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.LinearLayout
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
import com.example.accessoriesmanager.viewmodel.HeadquarterFormViewModel
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class HeadquarterFormFragment : Fragment(R.layout.fragment_form_base) {

    private var _binding: FragmentFormBaseBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HeadquarterFormViewModel by viewModels()

    private var editId: String? = null

    companion object {
        private const val ARG_ID = "hqId"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentFormBaseBinding.bind(view)
        // Segundo getString(R.string.guardar), en la barra superior, por si el teclado tapa el de abajo
        addToolbarSaveAction(binding.btnSave)

        // Inflar campos específicos
        layoutInflater.inflate(
            R.layout.form_headquarter_fields,
            binding.formFieldsContainer,
            true
        )

        val etName =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etName)
        val etIncrement =
            binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etIncrement)

        // ✅ Formatear incremento con puntos de miles mientras escribe (igual que precio)
        etIncrement.addTextChangedListener(ThousandsSeparatorTextWatcher(etIncrement))

        // ---------- Filtro de vehículos ----------
        val filterRows = binding.formFieldsContainer.findViewById<LinearLayout>(R.id.layoutVehicleFilters)
        val etVehicleFilter = binding.formFieldsContainer.findViewById<TextInputEditText>(R.id.etVehicleFilter)

        fun addTypedFilter() {
            viewModel.addVehiclePrefix(etVehicleFilter.text?.toString().orEmpty())
            etVehicleFilter.setText("")
        }
        binding.formFieldsContainer.findViewById<View>(R.id.btnAddVehicleFilter).setOnClickListener { addTypedFilter() }
        etVehicleFilter.setOnEditorActionListener { _, _, _ -> addTypedFilter(); true }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.vehicleFilter.collect { renderVehicleFilter(filterRows, it) }
            }
        }

        // Defaults
        etIncrement.setText("0")

        // El error va en el contenedor: ahí se ve el texto debajo del campo, no solo un ícono
        val tilName = etName.enclosing<TextInputLayout>()
        val tilIncrement = etIncrement.enclosing<TextInputLayout>()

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
            OnboardingPrefs.HEADQUARTER_FORM,
            listOf(
                TourStep(R.string.tour_form_sede_nombre_titulo, R.string.tour_form_sede_nombre_texto) { tilName },
                TourStep(R.string.tour_form_sede_incremento_titulo, R.string.tour_form_sede_incremento_texto) { tilIncrement },
                TourStep(R.string.tour_form_sede_vehiculos_titulo, R.string.tour_form_sede_vehiculos_texto) { filterRows },
                TourStep(R.string.tour_form_guardar_titulo, R.string.tour_form_guardar_texto) { _binding?.btnSave }
            )
        )

        val normalText = binding.btnSave.text

        // Guardar / Actualizar (mismo flujo)
        binding.btnSave.setOnClickListener {
            tilName?.error = null
            tilIncrement?.error = null
            // Si escribió una marca y no tocó +, se agrega igual en vez de perderla
            addTypedFilter()

            val name = etName.text?.toString().orEmpty()

            // ✅ quitar puntos para mandar el número limpio al VM
            val incRaw = etIncrement.text
                ?.toString()
                ?.replace(".", "")

            viewModel.save(
                id = editId,
                nameRaw = name,
                incrementRaw = incRaw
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
                            binding.btnSave.text = if (isEditMode) getString(R.string.actualizando) else getString(R.string.guardando)
                        }

                        is FormUiState.FieldError -> {
                            when (state.field) {
                                "name" -> tilName?.error = state.msg
                                "increment" -> tilIncrement?.error = state.msg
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
                                etIncrement.setText("0")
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
                viewModel.form.collect { hq ->
                    hq?.let {
                        etName.setText(it.name)
                        // ✅ setea el incremento y el watcher lo formatea solo
                        etIncrement.setText(it.increment.toString())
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

    /**
     * Una fila por opción, con "Todos los vehículos" de primera. "Todos" está marcado justo cuando
     * no hay ninguna marca elegida; al tocarlo se quitan las demás.
     */
    private fun renderVehicleFilter(rows: LinearLayout, state: HeadquarterFormViewModel.VehicleFilterState) {
        rows.removeAllViews()

        fun addRow(text: String, checked: Boolean, onClick: (CheckBox) -> Unit) {
            val row = layoutInflater.inflate(R.layout.item_vehicle_filter_check, rows, false) as CheckBox
            // Sin guardar su estado: las filas se crean de nuevo desde el ViewModel
            row.isSaveEnabled = false
            row.text = text
            row.isChecked = checked
            row.setOnClickListener { onClick(row) }
            rows.addView(row)
        }

        addRow(getString(R.string.todos_los_vehiculos), state.selected.isEmpty()) {
            // Tocarlo estando marcado no cambia el estado (no se redibuja): se deja marcado aquí
            it.isChecked = true
            viewModel.clearVehiclePrefixes()
        }
        state.options.forEach { prefix ->
            addRow(prefix, prefix in state.selected) { viewModel.setVehiclePrefixSelected(prefix, it.isChecked) }
        }
    }

    private fun setTitles(isEdit: Boolean) {
        binding.tvFormTitle.text = if (isEdit) getString(R.string.editar_sede) else getString(R.string.nueva_sede)
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.title =
            if (isEdit) getString(R.string.editar_sede) else getString(R.string.nueva_sede)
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
