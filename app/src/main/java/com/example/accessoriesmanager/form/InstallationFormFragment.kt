package com.example.accessoriesmanager.form

import android.app.DatePickerDialog
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentFormBaseBinding
import com.example.accessoriesmanager.adapter.InstalledAccessoryAdapter
import com.example.accessoriesmanager.model.Headquarter
import com.example.accessoriesmanager.model.InstalledAccessory
import com.example.accessoriesmanager.model.Vehicle
import com.example.accessoriesmanager.model.headquarterLabelFromAny
import com.example.accessoriesmanager.model.vehicleLabelFromAny
import com.example.accessoriesmanager.ui.FormUiState
import com.example.accessoriesmanager.ui.ThousandsSeparatorTextWatcher
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.viewmodel.AccessoryViewModel
import com.example.accessoriesmanager.viewmodel.HeadquarterViewModel
import com.example.accessoriesmanager.viewmodel.InstallationFormViewModel
import com.example.accessoriesmanager.viewmodel.VehicleViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.Timestamp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.example.accessoriesmanager.model.filterByPrefixes
import com.example.accessoriesmanager.model.forVehicle
import com.example.accessoriesmanager.model.matchesVehiclePrefixes
import com.example.accessoriesmanager.model.namesIn
import java.util.Calendar
import com.example.accessoriesmanager.ui.OnboardingPrefs
import com.example.accessoriesmanager.ui.TourStep
import com.example.accessoriesmanager.ui.enclosing
import com.example.accessoriesmanager.ui.showTourOnce
import com.google.android.material.card.MaterialCardView

@AndroidEntryPoint
class InstallationFormFragment : Fragment(R.layout.fragment_form_base) {

    private var _binding: FragmentFormBaseBinding? = null
    private val binding get() = _binding!!

    private val viewModel: InstallationFormViewModel by viewModels()
    private val accessoryViewModel: AccessoryViewModel by viewModels()
    private val headquarterViewModel: HeadquarterViewModel by viewModels()
    private val vehicleViewModel: VehicleViewModel by viewModels()

    private var editId: String? = null
    private lateinit var accessoriesAdapter: InstalledAccessoryAdapter

    // Como flujo, para revisar los ya agregados cuando cambian ellos o el vehículo
    private val currentAccessoriesFlow = MutableStateFlow<List<InstalledAccessory>>(emptyList())
    private var currentAccessories: List<InstalledAccessory>
        get() = currentAccessoriesFlow.value
        set(value) { currentAccessoriesFlow.value = value }

    // ✅ ids opcionales (solo si selecciona del catálogo)
    // Como flujo, para que la lista de vehículos se vuelva a filtrar al cambiar de sede
    private val selectedHqIdFlow = MutableStateFlow<String?>(null)
    private var selectedHqId: String?
        get() = selectedHqIdFlow.value
        set(value) { selectedHqIdFlow.value = value }

    /** Última sede elegida o cargada: volver a elegir la misma no debe quitar el vehículo. */
    private var lastHqId: String? = null

    // Como flujos, para que los accesorios se vuelvan a filtrar al cambiar de vehículo
    private val selectedVehicleIdFlow = MutableStateFlow<String?>(null)
    private var selectedVehicleId: String?
        get() = selectedVehicleIdFlow.value
        set(value) { selectedVehicleIdFlow.value = value }
    private val vehicleLabelFlow = MutableStateFlow("")

    private lateinit var etIncrement: TextInputEditText
    private lateinit var etTotalWorked: TextInputEditText
    private lateinit var etPaid: TextInputEditText
    private lateinit var etUnpaid: TextInputEditText
    private lateinit var etComment: TextInputEditText

    private lateinit var tgPayment: MaterialButtonToggleGroup
    private lateinit var btnPaid: MaterialButton
    private lateinit var btnNotPaid: MaterialButton
    private lateinit var btnPartiallyPaid: MaterialButton

    //fotos
    private val photoController = PhotoUploadController(this)

    private lateinit var createController: InstallationCreateController
    private lateinit var headquarterDropdown: CatalogDropdownController<Headquarter>
    private lateinit var vehicleDropdown: CatalogDropdownController<Vehicle>
    private lateinit var totalsController: InstallationTotalsController

    companion object {
        private const val ARG_ID = "installationId"
        private const val TAG = "InstallationForm"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentFormBaseBinding.bind(view)
        // Segundo getString(R.string.guardar), en la barra superior, por si el teclado tapa el de abajo
        addToolbarSaveAction(binding.btnSave)

        layoutInflater.inflate(
            R.layout.form_installation_fields,
            binding.formFieldsContainer,
            true
        )

        val container = binding.formFieldsContainer
        // Bloque de arriba: muestra la instalación como se verá en la lista, mientras se llena
        bindInstallationPreview(container)

        val etOrder = container.findViewById<TextInputEditText>(R.id.etOrder)
        val etSerie = container.findViewById<TextInputEditText>(R.id.etSerie)
        val etPlate = container.findViewById<TextInputEditText>(R.id.etPlate)
        val etWarehouse = container.findViewById<TextInputEditText>(R.id.etWarehouse)

        val actCondition = container.findViewById<AutoCompleteTextView>(R.id.actCondition)
        val etDate = container.findViewById<TextInputEditText>(R.id.etDate)

        val actHeadquarter = container.findViewById<AutoCompleteTextView>(R.id.actHeadquarter)
        etIncrement = container.findViewById(R.id.etIncrement)

        val actVehicle = container.findViewById<AutoCompleteTextView>(R.id.actVehicle)

        val rvAccessories = container.findViewById<RecyclerView>(R.id.rvAccessories)
        val btnAddAccessory = container.findViewById<MaterialButton>(R.id.btnAddAccessory)
        val tvAccessoriesFilter = container.findViewById<TextView>(R.id.tvAccessoriesFilter)
        val tvAccessoriesWarning = container.findViewById<TextView>(R.id.tvAccessoriesWarning)

        // fotos
        photoController.bindViews(
            cardAddPhoto = container.findViewById(R.id.cardAddPhoto),
            tvPhotosCounter = container.findViewById(R.id.tvPhotosCounter),
            layoutPhotosCarousel = container.findViewById(R.id.layoutPhotosCarousel),
            vpPhotos = container.findViewById(R.id.vpPhotos),
            tabPhotosIndicator = container.findViewById(R.id.tabPhotosIndicator),
            fabAddMorePhotos = container.findViewById(R.id.fabAddMorePhotos),
        )

        tgPayment = container.findViewById(R.id.tgPaymentStatus)
        btnPaid = container.findViewById(R.id.btnPaid)
        btnNotPaid = container.findViewById(R.id.btnNotPaid)
        btnPartiallyPaid = container.findViewById(R.id.btnPartiallyPaid)

        val tilOrder = container.findViewById<TextInputLayout>(R.id.tilOrder)
        val tilSerie = container.findViewById<TextInputLayout>(R.id.tilSerie)
        val tilPlate = container.findViewById<TextInputLayout>(R.id.tilPlate)

        val tilDate = container.findViewById<TextInputLayout>(R.id.tilDate)
        val tilHeadquarter = container.findViewById<TextInputLayout>(R.id.tilHeadquarter)
        val tilVehicle = container.findViewById<TextInputLayout>(R.id.tilVehicle)

        etTotalWorked = container.findViewById(R.id.etTotalWorked)
        etPaid = container.findViewById(R.id.etPaid)
        etUnpaid = container.findViewById(R.id.etUnpaid)
        etComment = container.findViewById(R.id.etComment)

        totalsController = InstallationTotalsController(
            viewModel = viewModel,
            etIncrement = etIncrement,
            etTotalWorked = etTotalWorked,
            etPaid = etPaid,
            etUnpaid = etUnpaid,
            tgPayment = tgPayment,
            btnPaid = btnPaid,
            btnNotPaid = btnNotPaid,
            btnPartiallyPaid = btnPartiallyPaid,
        )

        val btnAddHeadquarter = container.findViewById<MaterialButton>(R.id.btnAddHeadquarter)
        val btnAddVehicle = container.findViewById<MaterialButton>(R.id.btnAddVehicle)
        val btnAddAccessoryInline = container.findViewById<MaterialButton>(R.id.btnAddAccessoryInline)

        createController = InstallationCreateController(
            fragment = this,
            accessoryViewModel = accessoryViewModel,
            headquarterViewModel = headquarterViewModel,
            vehicleViewModel = vehicleViewModel,
            // Primero el texto y después el id: al cambiar el texto, el campo borra el id (lo toma
            // como escrito a mano) y la instalación quedaría sin enlace al catálogo.
            onHeadquarterCreated = { hq ->
                actHeadquarter.setText(hq.name.orEmpty(), false)
                selectedHqId = hq.id
                viewModel.setHeadquarterSelection(hq.id, hq.name.orEmpty())

                val inc = (hq.increment ?: 0).toLong()
                setTextSafely(etIncrement, InstallationTotalsCalculator.formatMoneyDots(inc))

                totalsController.update(currentAccessories)
            },
            onVehicleCreated = { v ->
                val label = "${v.make} - ${v.model}"
                actVehicle.setText(label, false)
                selectedVehicleId = v.id
                viewModel.setVehicleSelection(v.id, label)
            }
        )

        headquarterDropdown = CatalogDropdownController(
            fragment = this,
            dropdown = actHeadquarter,
            labelOf = { it.name.orEmpty() },
            onSelected = { hq ->
                selectedHqId = hq.id
                viewModel.setHeadquarterSelection(hq.id, hq.name.orEmpty())

                val inc = hq.increment.toLong()
                setTextSafely(etIncrement, InstallationTotalsCalculator.formatMoneyDots(inc))

                totalsController.update(currentAccessories)

                // El vehículo ya elegido no es de los que usa la sede nueva: se quita
                val vehicle = actVehicle.text?.toString().orEmpty()
                if (hq.id != lastHqId && vehicle.isNotBlank() && !matchesVehiclePrefixes(vehicle, hq.vehiclePrefixes)) {
                    actVehicle.setText("", false)
                    showSnack(getString(R.string.vehiculo_quitado))
                }
                lastHqId = hq.id
            }
        )

        vehicleDropdown = CatalogDropdownController(
            fragment = this,
            dropdown = actVehicle,
            labelOf = { "${it.make} - ${it.model}" },
            onSelected = { v ->
                selectedVehicleId = v.id
                viewModel.setVehicleSelection(v.id, "${v.make} - ${v.model}")
            }
        )

        btnAddHeadquarter.setOnClickListener{
            createController.showCreateDialog(InstallationCreateController.CreateType.HEADQUARTER, actHeadquarter)
        }

        btnAddVehicle.setOnClickListener {
            createController.showCreateDialog(InstallationCreateController.CreateType.VEHICLE, actVehicle)
        }

        btnAddAccessoryInline.setOnClickListener{
            createController.showCreateDialog(InstallationCreateController.CreateType.ACCESSORY, null)
        }

        // ✅ Solo lectura
        makeReadOnly(etTotalWorked)
        makeReadOnly(etPaid)
        makeReadOnly(etUnpaid)

        // ✅ Toggle se maneja automático
        btnPaid.isClickable = false
        btnNotPaid.isClickable = false
        btnPartiallyPaid.isClickable = false

        // ---------- Limpiar errores ----------
        fun clearGroupErrors() {
            clearError(tilOrder); clearError(tilSerie); clearError(tilPlate)
        }
        etOrder.doAfterTextChanged { clearGroupErrors() }
        etSerie.doAfterTextChanged { clearGroupErrors() }
        etPlate.doAfterTextChanged { clearGroupErrors() }

        // ---------- Defaults ----------
        etIncrement.setText("0")
        etIncrement.addTextChangedListener(ThousandsSeparatorTextWatcher(etIncrement))

        etIncrement.doAfterTextChanged {
            totalsController.update(currentAccessories)
        }

        // ---------- Edit mode ----------
        editId = arguments?.getString(ARG_ID)
        val isEditMode = !editId.isNullOrBlank()

        setTitles(isEditMode)
        binding.btnSave.text = if (isEditMode) getString(R.string.actualizar) else getString(R.string.guardar)

        if (isEditMode) {
            viewModel.loadById(editId!!)
        } else {
            val cal = Calendar.getInstance()
            setDateText(etDate, cal)
            viewModel.setDate(fromCalendarToTimestamp(cal))
            showTourOnce(OnboardingPrefs.INSTALLATION_FORM, formTourSteps(container))
        }

        val normalText = binding.btnSave.text

        // Uppercase
        etSerie.doAfterTextChanged {
            val text = it?.toString() ?: return@doAfterTextChanged
            val upper = text.uppercase()
            if (text != upper) {
                etSerie.setText(upper)
                etSerie.setSelection(upper.length)
            }
        }

        etPlate.doAfterTextChanged {
            val text = it?.toString() ?: return@doAfterTextChanged
            val upper = text.uppercase()
            if (text != upper) {
                etPlate.setText(upper)
                etPlate.setSelection(upper.length)
            }
        }

        etComment.doAfterTextChanged { viewModel.setComment(it?.toString()) }

        // ---------- Condición ----------
        val conditions = listOf("Nuevo", "Usado", "Taller")
        actCondition.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, conditions)
        )
        actCondition.setOnItemClickListener { _, _, _, _ ->
            hideKeyboardFrom(actCondition)
            actCondition.clearFocus()
        }

        // ---------- Date picker ----------
        etDate.setOnClickListener {
            showDatePicker { cal ->
                setDateText(etDate, cal)
                viewModel.setDate(fromCalendarToTimestamp(cal))
            }
        }

        // ---------- Sede / Vehículo texto libre ----------
        // Si escribe, lo tratamos como libre => id null
        actHeadquarter.doAfterTextChanged {
            val label = it?.toString()?.trim()
            selectedHqId = null
            viewModel.setHeadquarterLabel(label)
        }

        actVehicle.doAfterTextChanged {
            val label = it?.toString()?.trim()
            selectedVehicleId = null
            vehicleLabelFlow.value = label.orEmpty()
            viewModel.setVehicleLabel(label)
        }

        // ---------- Accessories Recycler ----------
        accessoriesAdapter = InstalledAccessoryAdapter(
            options = emptyList(),
            onChanged = { list ->
                currentAccessories = list
                viewModel.setAccessories(list)

                totalsController.update(list)
            }
        )

        rvAccessories.layoutManager = LinearLayoutManager(requireContext())
        rvAccessories.adapter = accessoriesAdapter

        if (!isEditMode) ensureAtLeastOneAccessoryRow()
        btnAddAccessory.setOnClickListener { accessoriesAdapter.addEmpty() }

        // ---------- Toggle: solo para guardar state ----------
        tgPayment.addOnButtonCheckedListener { _, _, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            if (totalsController.isAutoToggling) return@addOnButtonCheckedListener

            val state = when (tgPayment.checkedButtonId) {
                btnPaid.id -> "PAGADO"
                btnNotPaid.id -> "NO_PAGADO"
                btnPartiallyPaid.id -> "PARCIAL"
                else -> null
            }
            viewModel.setPaymentState(state)
        }

        // ---------- Save ----------
        binding.btnSave.setOnClickListener {
            tilOrder.error = null; tilSerie.error = null; tilPlate.error = null

            viewModel.setComment(etComment.text?.toString())

            val hqLabel = actHeadquarter.text?.toString()?.trim()
            val vLabel = actVehicle.text?.toString()?.trim()

            // ✅ si hay id => selection; si no => label libre
            if (!selectedHqId.isNullOrBlank()) {
                viewModel.setHeadquarterSelection(selectedHqId, hqLabel)
            } else {
                viewModel.setHeadquarterLabel(hqLabel)
            }

            if (!selectedVehicleId.isNullOrBlank()) {
                viewModel.setVehicleSelection(selectedVehicleId, vLabel)
            } else {
                viewModel.setVehicleLabel(vLabel)
            }

            val order = etOrder.text?.toString()?.toIntOrNull()
            val serie = etSerie.text?.toString().orEmpty()
            val plate = etPlate.text?.toString().orEmpty()
            val warehouse = etWarehouse.text?.toString().orEmpty()

            val increment = etIncrement.text?.toString().orEmpty()
                .filter { it.isDigit() }
                .toIntOrNull() ?: 0

            viewModel.save(
                id = editId,
                order = order,
                serie = serie,
                plate = plate,
                warehouse = warehouse,
                condition = actCondition.text?.toString(),
                increment = increment,
                photoUris = photoController.pendingLocalUris(),
                existingPhotoUrls = photoController.keptExistingPhotoUrls()
            )
        }

        // ---------- VM state ----------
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

                        is FormUiState.Success -> {
                            showSnack(state.msg)
                            hideKeyboard()

                            if (!isEditMode) {
                                etOrder.setText("")
                                etSerie.setText("")
                                etPlate.setText("")
                                etWarehouse.setText("")
                                actCondition.setText("", false)
                                actHeadquarter.setText("", false)
                                actVehicle.setText("", false)
                                etIncrement.setText("0")
                                etComment.setText("")

                                selectedHqId = null
                                selectedVehicleId = null
                                viewModel.setHeadquarterLabel(null)
                                viewModel.setVehicleLabel(null)

                                accessoriesAdapter.submitList(listOf(InstalledAccessory()))
                                currentAccessories = accessoriesAdapter.getCurrent()

                                photoController.clear()

                                totalsController.updateTotalsUI(currentAccessories)

                                setDateText(etDate, Calendar.getInstance())
                                viewModel.setDate(fromCalendarToTimestamp(Calendar.getInstance()))
                                etOrder.requestFocus()
                            }

                            if (editId.isNullOrBlank()) {
                                findNavController().previousBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                            }
                            findNavController().popBackStack()

                            return@collect
                        }

                        is FormUiState.Error -> {
                            Log.e("INSTALL_SAVE", "Error: ${state.msg}")
                            showSnack(state.msg)
                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }

                        is FormUiState.FieldError -> {
                            Log.e("INSTALL_SAVE", "FieldError field=${state.field} msg=${state.msg}")
                            clearError(tilOrder); clearError(tilSerie); clearError(tilPlate)
                            clearError(tilDate); clearError(tilHeadquarter); clearError(tilVehicle)

                            when (state.field) {
                                "order_serie_plate" ->
                                    setGroupErrorNoText(state.msg, tilOrder, tilSerie, tilPlate)

                                "order" -> markError(tilOrder, state.msg)
                                "serie" -> markError(tilSerie, state.msg)
                                "plate" -> markError(tilPlate, state.msg)
                                "date" -> markError(tilDate, state.msg)
                                "headquarter" -> markError(tilHeadquarter, state.msg)
                                "vehicle" -> markError(tilVehicle, state.msg)

                                "accessories" -> {
                                    showSnack(state.msg)
                                    accessoriesAdapter.showAccessoryRequiredErrorOnFirstRow()
                                    rvAccessories.scrollToPosition(0)
                                }
                            }

                            binding.btnSave.isEnabled = true
                            binding.btnSave.text = normalText
                        }
                    }
                }
            }
        }

        // ---------- VM form: rellenar si edición ----------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.form.collect { installation ->
                    installation ?: return@collect

                    photoController.seedExistingPhotos(installation.photos.orEmpty())

                    etOrder.setText(installation.order?.toString().orEmpty())
                    etSerie.setText(installation.serie.orEmpty())
                    etPlate.setText(installation.plate.orEmpty())
                    etWarehouse.setText(installation.warehouse.orEmpty())
                    actCondition.setText(installation.condition.orEmpty(), false)
                    etComment.setText(installation.comment.orEmpty())
                    viewModel.setComment(installation.comment.orEmpty())

                    installation.date?.let { ts ->
                        val cal = Calendar.getInstance().apply { time = ts.toDate() }
                        setDateText(etDate, cal)
                        viewModel.setDate(ts)
                    }

                    // ✅ sede / vehículo retrocompatibles (String o Map)
                    val hqLabel = headquarterLabelFromAny(installation.headquarter)
                    actHeadquarter.setText(hqLabel, false)

                    selectedHqId = installation.headquarterId
                    lastHqId = installation.headquarterId
                    viewModel.setHeadquarterId(selectedHqId)
                    viewModel.setHeadquarterLabel(hqLabel.ifBlank { null })

                    val vehicleLabel = vehicleLabelFromAny(installation.vehicle)
                    actVehicle.setText(vehicleLabel, false)

                    selectedVehicleId = installation.vehicleId
                    viewModel.setVehicleId(selectedVehicleId)
                    viewModel.setVehicleLabel(vehicleLabel.ifBlank { null })
                    val inc = (installation.increment ?: 0L)
                    setTextSafely(etIncrement, InstallationTotalsCalculator.formatMoneyDots(inc))

                    val list = installation.accessories.orEmpty()
                    val safeList = list.ifEmpty { listOf(InstalledAccessory()) }
                    accessoriesAdapter.submitList(safeList)
                    currentAccessories = accessoriesAdapter.getCurrent()

                    totalsController.update(currentAccessories)
                }
            }
        }

        // ---------- Options + create events ----------
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {

                createController.observeCreateEvents(this)
                headquarterDropdown.observe(this, headquarterViewModel.items)

                // Solo los vehículos que usa la sede elegida; sin sede o sin filtro, todos
                val vehiclePrefixes = combine(headquarterViewModel.items, selectedHqIdFlow) { hqs, hqId ->
                    hqs.firstOrNull { hqId != null && it.id == hqId }?.vehiclePrefixes.orEmpty()
                }.distinctUntilChanged()
                vehicleDropdown.observe(
                    this,
                    combine(vehicleViewModel.items, vehiclePrefixes) { all, prefixes -> all.filterByPrefixes(prefixes) }
                )
                launch {
                    vehiclePrefixes.collect { prefixes ->
                        tilVehicle.helperText =
                            if (prefixes.isEmpty()) null
                            else getString(R.string.mostrando_solo, prefixes.joinToString(", "))
                    }
                }

                // Solo los accesorios que sirven para el vehículo; sin vehículo, todos
                val accessories = combine(
                    accessoryViewModel.items, selectedVehicleIdFlow, vehicleLabelFlow
                ) { all, vehicleId, vehicle ->
                    all.forVehicle(vehicle, fromCatalog = !vehicleId.isNullOrBlank())
                }.distinctUntilChanged()
                launch {
                    accessories.collect { accessoriesAdapter.updateOptions(it.offered, it.hidden) }
                }
                launch {
                    combine(accessories, vehicleLabelFlow, currentAccessoriesFlow, ::Triple)
                        .collect { (byVehicle, vehicle, installed) ->
                            tvAccessoriesFilter.isVisible = byVehicle.hidden.isNotEmpty()
                            tvAccessoriesFilter.text = getString(R.string.accesorios_solo_para, vehicle)

                            // Los ya agregados no se quitan, porque se perderían su precio y su pago: se avisa
                            val names = installed.namesIn(byVehicle.hidden)
                            tvAccessoriesWarning.isVisible = names.isNotEmpty()
                            tvAccessoriesWarning.text = resources.getQuantityString(
                                R.plurals.accesorios_no_son_para, names.size, vehicle, names.joinToString(", ")
                            )
                        }
                }

                launch {
                    viewModel.suggestedIncrement.collect { inc ->
                        inc ?: return@collect
                        if (inc <= 0) return@collect

                        setTextSafely(etIncrement, InstallationTotalsCalculator.formatMoneyDots(inc.toLong()))
                        totalsController.update(currentAccessories)
                    }
                }

            }
        }
    }

    // -------------------- UI helpers --------------------

    private fun makeReadOnly(et: TextInputEditText) {
        et.isFocusable = false
        et.isFocusableInTouchMode = false
        et.isClickable = false
        et.isCursorVisible = false
    }

    private fun ensureAtLeastOneAccessoryRow() {
        val current = accessoriesAdapter.getCurrent()
        if (current.isEmpty()) {
            accessoriesAdapter.submitList(listOf(InstalledAccessory()))
            currentAccessories = accessoriesAdapter.getCurrent()
        }
    }

    private fun setTitles(isEdit: Boolean) {
        binding.tvFormTitle.text = if (isEdit) getString(R.string.editar_instalacion) else getString(R.string.nueva_instalacion)
        (requireActivity() as? AppCompatActivity)?.supportActionBar?.title =
            if (isEdit) getString(R.string.editar_instalacion) else getString(R.string.nueva_instalacion)
    }

    private fun showDatePicker(onPicked: (Calendar) -> Unit) {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                }
                onPicked(picked)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun setDateText(et: TextInputEditText, cal: Calendar) {
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val m = cal.get(Calendar.MONTH) + 1
        val y = cal.get(Calendar.YEAR)
        et.setText(String.format("%02d/%02d/%04d", d, m, y))
    }

    private fun fromCalendarToTimestamp(cal: Calendar): Timestamp = Timestamp(cal.time)

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(requireView().windowToken, 0)
    }

    override fun onDestroyView() {
        photoController.unbindViews()
        super.onDestroyView()
        _binding = null
    }

    // ---------- Tutorial (solo al crear, la primera vez) ----------
    /** Cada sección del formulario es una tarjeta sin id: se resalta la tarjeta que contiene el campo. */
    private fun formTourSteps(container: View): List<TourStep> {
        fun sectionOf(fieldId: Int): View? =
            container.findViewById<View>(fieldId)?.enclosing<MaterialCardView>()
        return listOf(
            TourStep(R.string.tour_form_vista_titulo, R.string.tour_form_vista_texto) { container.findViewById(R.id.cardPreview) },
            TourStep(R.string.tour_form_identificacion_titulo, R.string.tour_form_identificacion_texto) { sectionOf(R.id.etOrder) },
            TourStep(R.string.tour_form_datos_titulo, R.string.tour_form_datos_texto) { sectionOf(R.id.etDate) },
            TourStep(R.string.tour_form_sede_titulo, R.string.tour_form_sede_texto) { sectionOf(R.id.actHeadquarter) },
            TourStep(R.string.tour_form_accesorios_titulo, R.string.tour_form_accesorios_texto) { sectionOf(R.id.rvAccessories) },
            TourStep(R.string.tour_form_fotos_titulo, R.string.tour_form_fotos_texto) { sectionOf(R.id.cardAddPhoto) },
            TourStep(R.string.tour_form_guardar_titulo, R.string.tour_form_guardar_texto) { _binding?.btnSave }
        )
    }

    private fun setTextSafely(et: TextInputEditText, value: String) {
        val current = et.text?.toString().orEmpty()
        if (current == value) return
        et.setText(value)
        et.setSelection(et.text?.length ?: 0)
    }

    private fun hideKeyboardFrom(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun setGroupErrorNoText(msg: String, vararg tils: TextInputLayout) {
        tils.forEach { it.isErrorEnabled = true; it.error = msg }
        showSnack(msg)
    }

    private fun markError(til: TextInputLayout, msg: String) {
        til.isErrorEnabled = true
        til.error = msg
        showSnack(msg)
    }

    private fun clearError(til: TextInputLayout) {
        til.error = null
        til.isErrorEnabled = false
    }

    override fun onStart() {
        super.onStart()
        accessoryViewModel.startListening()
        headquarterViewModel.startListening()
        vehicleViewModel.startListening()
    }

    override fun onStop() {
        super.onStop()
        accessoryViewModel.stopListening()
        headquarterViewModel.stopListening()
        vehicleViewModel.stopListening()
    }

}
