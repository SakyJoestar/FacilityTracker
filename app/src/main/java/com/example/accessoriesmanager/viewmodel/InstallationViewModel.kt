package com.example.accessoriesmanager.viewmodel

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessoriesmanager.connectivity.ConnectivityObserver
import com.example.accessoriesmanager.model.Installation
import com.example.accessoriesmanager.model.isPaidState
import com.example.accessoriesmanager.model.isPartialState
import com.example.accessoriesmanager.model.isUnpaidState
import com.example.accessoriesmanager.model.matchesDates
import com.example.accessoriesmanager.model.matchesQuery
import com.example.accessoriesmanager.model.matchesStatus
import com.example.accessoriesmanager.report.ExcelReportGenerator
import com.example.accessoriesmanager.report.ExportResult
import com.example.accessoriesmanager.report.ReportFilter
import com.example.accessoriesmanager.report.ReportRange
import com.example.accessoriesmanager.repository.InstallationRepository
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class InstallationViewModel @Inject constructor(
    private val repo: InstallationRepository,
    private val excelReportGenerator: ExcelReportGenerator,
    private val connectivityObserver: ConnectivityObserver,
    @ApplicationContext context: Context
) : ViewModel() {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val fmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    // ----- Fuente raw desde Firestore -----
    private val _all = MutableStateFlow<List<Installation>>(emptyList())

    // ----- Error -----
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // ----- Exportar Excel -----
    private val _exportResult = MutableSharedFlow<ExportResult>(extraBufferCapacity = 1)
    val exportResult: SharedFlow<ExportResult> = _exportResult.asSharedFlow()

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
    private val _cutoff = MutableStateFlow(loadCutoff())
    val cutoff: StateFlow<CutoffUi> = _cutoff.asStateFlow()

    private val _dateFilter = MutableStateFlow<DateFilterUi>(DateFilterUi.UseCutoff)
    val dateFilter: StateFlow<DateFilterUi> = _dateFilter.asStateFlow()

    private data class Filters(
        val query: String,
        val status: String,
        val cutoff: CutoffUi,
        val dateFilter: DateFilterUi
    )

    private val filters: Flow<Filters> = combine(
        _query, _statusFilter, _cutoff, _dateFilter
    ) { query, status, cutoff, dateFilter -> Filters(query, status, cutoff, dateFilter) }

    // ----- Expand / Collapse -----
    private val _expandedIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedIds: StateFlow<Set<String>> = _expandedIds.asStateFlow()

    // ----- Items filtrados para la lista -----
    private val _items = MutableStateFlow<List<Installation>>(emptyList())
    val items: StateFlow<List<Installation>> = _items.asStateFlow()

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
            title = filterTitle(_cutoff.value, _dateFilter.value),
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
                combine(_all, filters) { all, f -> all to f }.collect { (all, f) ->
                    val effective = effectiveDateFilter(f.cutoff, f.dateFilter)
                    _items.value = when (effective) {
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
        _error.value = null
        reg?.remove()

        reg = repo.listenAll(
            onChange = { list ->
                android.util.Log.d("INSTALLATIONS_VM", "Firestore trajo ${list.size} instalaciones")
                _all.value = list
            },
            onError = { e ->
                android.util.Log.e("INSTALLATIONS_VM", "Error Firestore", e)
                _error.value = e.message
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
                .onFailure { _error.value = it.message ?: "No se pudo eliminar" }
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
    fun allCutoffRanges(): List<Pair<LocalDate, LocalDate>> {
        val history = loadHistory()
        val current = (_cutoff.value as? CutoffUi.Active)?.let { it.from to it.to }
        val all = if (current != null) history + current else history
        return all.distinct().sortedByDescending { it.second }
    }

    // ------------- Rango de corte -------------

    /**
     * Ajusta el corte vigente (ej. mover el "hasta" un día). Tampoco puede solaparse con los cortes
     * del historial: así ninguna instalación queda en dos cortes.
     *
     * @return `null` si se guardó, o un mensaje de error si el rango se solapa con uno ya usado.
     */
    fun editCutoff(from: LocalDate, to: LocalDate): String? {
        val (start, end) = normalizeRange(from, to)
        val conflict = findCutoffConflict(loadHistory(), currentCutoffRange(), start, end, editingCurrent = true)
        if (conflict != null) return overlapMessage(conflict)

        saveCurrent(start, end)
        _cutoff.value = CutoffUi.Active(start, end)
        warnIfFilteringBeyondCache()
        return null
    }

    /**
     * Archiva el corte vigente (si lo hay) y abre uno nuevo, validando que no se solape con
     * ningún corte usado antes (ni el que se acaba de archivar).
     *
     * @return `null` si se guardó, o un mensaje de error si el rango se solapa con uno ya usado.
     */
    fun startNewCutoff(from: LocalDate, to: LocalDate): String? {
        val (start, end) = normalizeRange(from, to)
        val history = loadHistory()
        val current = (_cutoff.value as? CutoffUi.Active)?.let { it.from to it.to }
        val conflict = findCutoffConflict(history, current, start, end, editingCurrent = false)
        if (conflict != null) return overlapMessage(conflict)

        if (current != null) saveHistory(history + current)
        saveCurrent(start, end)
        _cutoff.value = CutoffUi.Active(start, end)
        warnIfFilteringBeyondCache()
        return null
    }

    private fun overlapMessage(conflict: Pair<LocalDate, LocalDate>): String =
        "Ese rango se solapa con un corte ya usado (${conflict.first.format(fmt)} - ${conflict.second.format(fmt)})"

    /** Rango vigente — para precargar el modal de edición. */
    fun currentCutoffRange(): Pair<LocalDate, LocalDate>? =
        (_cutoff.value as? CutoffUi.Active)?.let { it.from to it.to }

    private fun saveCurrent(from: LocalDate, to: LocalDate) {
        prefs.edit {
            putLong(KEY_FROM, from.toEpochDay())
            putLong(KEY_TO, to.toEpochDay())
        }
    }

    private fun loadCutoff(): CutoffUi {
        val from = prefs.getLong(KEY_FROM, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
        val to = prefs.getLong(KEY_TO, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
        return if (from != null && to != null) CutoffUi.Active(from, to) else CutoffUi.NoCutoff
    }

    private fun loadHistory(): List<Pair<LocalDate, LocalDate>> =
        prefs.getStringSet(KEY_HISTORY, emptySet()).orEmpty().mapNotNull { entry ->
            val parts = entry.split("_")
            val f = parts.getOrNull(0)?.toLongOrNull()?.let(LocalDate::ofEpochDay)
            val t = parts.getOrNull(1)?.toLongOrNull()?.let(LocalDate::ofEpochDay)
            if (f != null && t != null) f to t else null
        }

    private fun saveHistory(ranges: List<Pair<LocalDate, LocalDate>>) {
        val encoded = ranges.map { "${it.first.toEpochDay()}_${it.second.toEpochDay()}" }.toSet()
        prefs.edit { putStringSet(KEY_HISTORY, encoded) }
    }

    private fun cutoffTitle(cutoff: CutoffUi): String = when (cutoff) {
        is CutoffUi.Active -> "Corte: ${cutoff.from.format(fmt)} - ${cutoff.to.format(fmt)}"
        CutoffUi.NoCutoff -> "Selecciona un rango de corte"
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
    fun reportRange(selection: DateFilterUi): ReportRange? = reportRangeFor(_cutoff.value, selection)

    fun exportReport(filter: ReportFilter) {
        viewModelScope.launch {
            if (!connectivityObserver.isOnline.value) {
                _error.emit("No se puede exportar sin conexión: el reporte podría estar incompleto")
                return@launch
            }
            try {
                val result = excelReportGenerator.generate(allInstallations(), filter)
                _exportResult.emit(result)
            } catch (e: Exception) {
                android.util.Log.e("INSTALLATIONS_VM", "Error generando reporte", e)
                _error.emit("No se pudo generar el reporte: ${e.message}")
            }
        }
    }

    // ------------- Mark paid/unpaid -------------

    fun markAllAccessoriesPaid(installationId: String, paid: Boolean) {
        viewModelScope.launch {
            try {
                repo.markAllAccessoriesPaidAndUpdateInstallation(installationId, paid)
                _error.emit(
                    if (paid) "Accesorios marcados como pagados ✅"
                    else "Accesorios marcados como NO pagados ✅"
                )
            } catch (e: Exception) {
                android.util.Log.e("INSTALL_MARK", "Error marcando", e)
                _error.emit("Error: ${e.message}")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
        filterJob?.cancel()
    }

    companion object {
        private const val PREFS_NAME = "installations_cutoff"
        private const val KEY_FROM = "cutoff_from"
        private const val KEY_TO = "cutoff_to"
        private const val KEY_HISTORY = "cutoff_history"
    }
}
