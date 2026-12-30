package com.example.accessoriesmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.connectivity.ConnectivityObserver
import com.example.accessoriesmanager.model.EmptyReason
import com.example.accessoriesmanager.model.Installation
import com.example.accessoriesmanager.model.CutoffsState
import com.example.accessoriesmanager.model.currentCutoff
import com.example.accessoriesmanager.model.emptyReason
import com.example.accessoriesmanager.model.installationPhotoName
import com.example.accessoriesmanager.model.installationTitle
import com.example.accessoriesmanager.model.isPaidState
import com.example.accessoriesmanager.model.isPartialState
import com.example.accessoriesmanager.model.isUnpaidState
import com.example.accessoriesmanager.model.matchesDates
import com.example.accessoriesmanager.model.matchesQuery
import com.example.accessoriesmanager.model.matchesStatus
import com.example.accessoriesmanager.photo.PhotoGallerySaver
import com.example.accessoriesmanager.report.ExcelReportGenerator
import com.example.accessoriesmanager.report.ExportResult
import com.example.accessoriesmanager.report.ReportFilter
import com.example.accessoriesmanager.report.ReportRange
import com.example.accessoriesmanager.repository.CutoffRepository
import com.example.accessoriesmanager.repository.InstallationRepository
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Cuánto se ignora otro toque en "Descargar" sobre una foto recién guardada. */
private const val REPEAT_DOWNLOAD_DELAY_MS = 2_000L

@HiltViewModel
class InstallationViewModel @Inject constructor(
    private val repo: InstallationRepository,
    private val excelReportGenerator: ExcelReportGenerator,
    private val photoGallerySaver: PhotoGallerySaver,
    private val connectivityObserver: ConnectivityObserver,
    private val cutoffRepository: CutoffRepository
) : ViewModel() {

    private val fmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    // ----- Fuente raw desde Firestore -----
    private val _all = MutableStateFlow<List<Installation>>(emptyList())

    /** `false` hasta que llega la primera lista: antes de eso, vacía no significa "no hay". */
    private val _loaded = MutableStateFlow(false)

    // ----- Mensajes (errores y confirmaciones; cada uno se muestra una sola vez) -----
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    // ----- Exportar Excel -----
    private val _exportResult = MutableSharedFlow<ExportResult>(extraBufferCapacity = 1)
    val exportResult: SharedFlow<ExportResult> = _exportResult.asSharedFlow()

    // ----- Descargar fotos -----
    /** Carpeta donde quedó cada foto descargada, o el error. */
    private val _photoDownloads = Channel<Result<String>>(Channel.BUFFERED)
    val photoDownloads: Flow<Result<String>> = _photoDownloads.receiveAsFlow()

    /** Fotos en curso o recién guardadas: un doble toque no debe guardar la foto dos veces. */
    private val downloadingPhotos = mutableSetOf<String>()

    // ----- Offline: filtro puede no alcanzar más allá de lo cacheado -----
    private val _offlineFilterBlocked = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val offlineFilterBlocked: SharedFlow<Unit> = _offlineFilterBlocked.asSharedFlow()

    /** Sin conexión, el caché local solo tiene como máximo las últimas 10 instalaciones. */
    private fun warnIfFilteringBeyondCache() {
        if (!connectivityObserver.isOnline.value && _all.value.size >= 10) {
            _offlineFilterBlocked.tryEmit(Unit)
        }
    }

    // ----- Filtros -----
    private val _query = MutableStateFlow("")
    private val _statusFilter = MutableStateFlow("Todos") // Todos / Pagado / No Pagado / Parcial
    val statusFilter: StateFlow<String> = _statusFilter.asStateFlow()
    /** Corte vigente, calculado por fecha desde la lista de cortes (regla b, ver [currentCutoff]). */
    val cutoff: StateFlow<CutoffUi> = cutoffRepository.state
        .map(::toCutoffUi)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toCutoffUi(cutoffRepository.state.value))

    private val _dateFilter = MutableStateFlow<DateFilterUi>(DateFilterUi.UseCutoff)
    val dateFilter: StateFlow<DateFilterUi> = _dateFilter.asStateFlow()

    private data class Filters(
        val query: String,
        val status: String,
        val cutoff: CutoffUi,
        val dateFilter: DateFilterUi
    )

    private val filters: Flow<Filters> = combine(
        _query, _statusFilter, cutoff, _dateFilter
    ) { query, status, cutoff, dateFilter -> Filters(query, status, cutoff, dateFilter) }

    // ----- Expand / Collapse -----
    private val _expandedIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedIds: StateFlow<Set<String>> = _expandedIds.asStateFlow()

    // ----- Items filtrados para la lista -----
    private val _items = MutableStateFlow<List<Installation>>(emptyList())
    val items: StateFlow<List<Installation>> = _items.asStateFlow()

    /** Por qué la lista está vacía, o null si no hay que decir nada (ej. falta elegir un corte). */
    private val _emptyReason = MutableStateFlow<EmptyReason?>(null)
    val emptyReason: StateFlow<EmptyReason?> = _emptyReason.asStateFlow()

    // ----- Summary -----
    data class SummaryUi(
        val title: String,
        val totalWorked: Long,
        val totalPaid: Long,
        val totalUnpaid: Long,
        val paidCount: Int,
        val partialCount: Int,
        val unpaidCount: Int
    )

    private val _summary = MutableStateFlow(
        SummaryUi(
            title = filterTitle(cutoff.value, _dateFilter.value),
            totalWorked = 0L,
            totalPaid = 0L,
            totalUnpaid = 0L,
            paidCount = 0,
            partialCount = 0,
            unpaidCount = 0
        )
    )
    val summary: StateFlow<SummaryUi> = _summary.asStateFlow()

    private var reg: ListenerRegistration? = null
    private var filterJob: Job? = null

    init {
        filterJob = viewModelScope.launch {
            // ---- LISTA: aplica query + status + filtro de fecha ----
            launch {
                combine(_all, _loaded, filters) { all, loaded, f -> Triple(all, loaded, f) }.collect { (all, loaded, f) ->
                    val effective = effectiveDateFilter(f.cutoff, f.dateFilter)
                    val shown = when (effective) {
                        EffectiveDateFilter.ShowNone -> emptyList()
                        EffectiveDateFilter.ShowAll -> all.asSequence()
                            .filter { it.matchesQuery(f.query) }
                            .filter { it.matchesStatus(f.status) }
                            .toList()
                        is EffectiveDateFilter.Range -> all.asSequence()
                            .filter { it.matchesQuery(f.query) }
                            .filter { it.matchesStatus(f.status) }
                            .filter { it.matchesDates(null, effective.from, effective.to) }
                            .toList()
                    }
                    _items.value = shown
                    _emptyReason.value =
                        if (effective == EffectiveDateFilter.ShowNone) null
                        else emptyReason(
                            loaded = loaded,
                            isEmpty = shown.isEmpty(),
                            isFiltered = f.query.isNotBlank() || f.status != "Todos" || f.dateFilter !is DateFilterUi.UseCutoff
                        )
                }
            }

            // ---- SUMMARY: solo depende de _all + filtro de fecha ----
            launch {
                combine(_all, filters) { all, f -> all to f }.collect { (all, f) ->
                    val effective = effectiveDateFilter(f.cutoff, f.dateFilter)
                    val inDate = when (effective) {
                        EffectiveDateFilter.ShowNone -> emptyList()
                        EffectiveDateFilter.ShowAll -> all
                        is EffectiveDateFilter.Range -> all.asSequence()
                            .filter { it.matchesDates(null, effective.from, effective.to) }
                            .toList()
                    }

                    _summary.value = SummaryUi(
                        title = filterTitle(f.cutoff, f.dateFilter),
                        totalWorked = inDate.sumOf { it.totalWorked ?: 0L },
                        totalPaid = inDate.sumOf { it.totalPaid ?: 0L },
                        totalUnpaid = inDate.sumOf { it.totalUnpaid ?: 0L },
                        paidCount = inDate.count { it.isPaidState() },
                        partialCount = inDate.count { it.isPartialState() },
                        unpaidCount = inDate.count { it.isUnpaidState() }
                    )
                }
            }
        }
    }

    // ------------- Listening -------------

    fun startListening() {
        reg?.remove()

        reg = repo.listenAll(
            onChange = { list ->
                android.util.Log.d("INSTALLATIONS_VM", "Firestore trajo ${list.size} instalaciones")
                _all.value = list
                _loaded.value = true
            },
            onError = { e ->
                android.util.Log.e("INSTALLATIONS_VM", "Error Firestore", e)
                _messages.trySend("No se pudieron cargar las instalaciones")
            }
        )
    }

    fun stopListening() {
        reg?.remove()
        reg = null
    }

    // ------------- CRUD -------------

    fun delete(id: String) {
        viewModelScope.launch {
            runCatching { repo.delete(id) }
                .onSuccess { _messages.send("Instalación eliminada") }
                .onFailure {
                    android.util.Log.e("INSTALLATIONS_VM", "Error eliminando", it)
                    _messages.send("No se pudo eliminar la instalación")
                }
        }
    }

    // ------------- Expand -------------

    fun toggleExpanded(id: String) {
        _expandedIds.update { set ->
            val m = set.toMutableSet()
            if (!m.add(id)) m.remove(id)
            m
        }
    }

    // ------------- Filtros desde UI -------------

    fun onQueryChanged(q: String) {
        _query.value = q
        if (q.isNotBlank()) warnIfFilteringBeyondCache()
    }

    fun onStatusFilterChanged(value: String) {
        _statusFilter.value = value
        if (value != "Todos") warnIfFilteringBeyondCache()
    }

    // ------------- Filtro visual de fecha (no toca el corte ni su historial) -------------

    fun setDateFilter(filter: DateFilterUi) {
        // Se guarda ya ordenado para que el texto "Viendo: ..." muestre el mismo rango que se aplica
        _dateFilter.value = if (filter is DateFilterUi.Custom) {
            val (from, to) = normalizeRange(filter.from, filter.to)
            DateFilterUi.Custom(from, to)
        } else filter
        warnIfFilteringBeyondCache()
    }

    /** Vuelve a mostrar el corte vigente (o "sin corte" si no hay ninguno) y limpia el estado. */
    fun clearDateFilter() {
        _dateFilter.value = DateFilterUi.UseCutoff
        _statusFilter.value = "Todos"
    }

    /** Todos los rangos usados alguna vez (archivados + el vigente), más recientes primero. */
    fun allCutoffRanges(): List<Pair<LocalDate, LocalDate>> =
        cutoffRepository.state.value.cutoffs.map { it.from to it.to }

    // ------------- Rango de corte -------------

    /**
     * Ajusta el corte vigente (ej. mover el "hasta" un día). Si no hay vigente, crea uno.
     *
     * @return `null` si se guardó, o un mensaje de error si el rango se solapa con otro corte.
     */
    suspend fun editCutoff(from: LocalDate, to: LocalDate): String? {
        val current = currentCutoff(cutoffRepository.state.value.cutoffs, LocalDate.now())
        val error = if (current != null) {
            cutoffRepository.update(current, from, to)
        } else {
            cutoffRepository.create(from, to)
        }
        if (error == null) warnIfFilteringBeyondCache()
        return error
    }

    /**
     * Agrega un corte. No reemplaza al vigente: el vigente se decide por fecha, así que un corte
     * futuro queda como "próximo" hasta que empiece.
     *
     * @return `null` si se guardó, o un mensaje de error si el rango se solapa con otro corte.
     */
    suspend fun createCutoff(from: LocalDate, to: LocalDate): String? {
        val error = cutoffRepository.create(from, to)
        if (error == null) warnIfFilteringBeyondCache()
        return error
    }

    /** Rango vigente — para precargar el modal de edición. */
    fun currentCutoffRange(): Pair<LocalDate, LocalDate>? =
        (cutoff.value as? CutoffUi.Active)?.let { it.from to it.to }

    private fun toCutoffUi(state: CutoffsState): CutoffUi =
        currentCutoff(state.cutoffs, LocalDate.now())
            ?.let { CutoffUi.Active(it.from, it.to) }
            ?: if (state.loaded) CutoffUi.NoCutoff else CutoffUi.Loading

    private fun cutoffTitle(cutoff: CutoffUi): String = when (cutoff) {
        is CutoffUi.Active -> "Corte: ${cutoff.from.format(fmt)} - ${cutoff.to.format(fmt)}"
        CutoffUi.NoCutoff -> "Selecciona un rango de corte"
        CutoffUi.Loading -> ""
    }

    private fun filterTitle(cutoff: CutoffUi, dateFilter: DateFilterUi): String = when (dateFilter) {
        DateFilterUi.UseCutoff -> cutoffTitle(cutoff)
        is DateFilterUi.SpecificCutoff -> "Corte: ${dateFilter.from.format(fmt)} - ${dateFilter.to.format(fmt)}"
        is DateFilterUi.Custom -> "Rango: ${dateFilter.from.format(fmt)} - ${dateFilter.to.format(fmt)}"
        is DateFilterUi.Month -> "Mes: %02d/%04d".format(dateFilter.month, dateFilter.year)
        DateFilterUi.Last7Days -> "Últimos 7 días"
        DateFilterUi.Last30Days -> "Últimos 30 días"
        DateFilterUi.Today -> "Hoy"
        DateFilterUi.AllTime -> "Todo el tiempo"
    }

    // ------------- Exportar Excel -------------

    /** Snapshot crudo de Firestore, sin los filtros de la pantalla — usado para el reporte. */
    fun allInstallations(): List<Installation> = _all.value

    /** Rango del reporte para lo elegido en el modal de exportar; `null` si falta un corte vigente. */
    fun reportRange(selection: DateFilterUi): ReportRange? = reportRangeFor(cutoff.value, selection)

    fun exportReport(filter: ReportFilter) {
        viewModelScope.launch {
            if (!connectivityObserver.isOnline.value) {
                _messages.send("No se puede exportar sin conexión: el reporte podría estar incompleto")
                return@launch
            }
            try {
                val result = excelReportGenerator.generate(allInstallations(), filter)
                _exportResult.emit(result)
            } catch (e: Exception) {
                android.util.Log.e("INSTALLATIONS_VM", "Error generando reporte", e)
                _messages.send("No se pudo generar el reporte. Inténtalo de nuevo.")
            }
        }
    }

    // ------------- Descargar foto -------------

    fun downloadPhoto(installation: Installation, position: Int) {
        val url = installation.photos?.getOrNull(position) ?: return
        if (!downloadingPhotos.add(url)) return

        val title = installationTitle(installation.order, installation.serie, installation.plate)
        viewModelScope.launch {
            val result = runCatching { photoGallerySaver.save(url, installationPhotoName(title, position)) }
                .onFailure { android.util.Log.e("INSTALLATIONS_VM", "Error descargando foto", it) }
            _photoDownloads.send(result)
            // Desde la caché se guarda en milisegundos: sin esta espera, el segundo toque de un
            // doble toque llega con la foto ya guardada y crea una copia
            if (result.isSuccess) delay(REPEAT_DOWNLOAD_DELAY_MS)
            downloadingPhotos.remove(url)
        }
    }

    // ------------- Mark paid/unpaid -------------

    fun markAllAccessoriesPaid(installationId: String, paid: Boolean) {
        viewModelScope.launch {
            try {
                repo.markAllAccessoriesPaidAndUpdateInstallation(installationId, paid)
                _messages.send(
                    if (paid) "Accesorios marcados como pagados"
                    else "Accesorios marcados como no pagados"
                )
            } catch (e: Exception) {
                android.util.Log.e("INSTALL_MARK", "Error marcando", e)
                _messages.send("No se pudo cambiar el pago. Inténtalo de nuevo.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
        filterJob?.cancel()
    }
}
