package com.example.accessoriesmanager.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import com.example.accessoriesmanager.connectivity.ConnectivityObserver
import com.example.accessoriesmanager.connectivity.listenWhileOnline
import com.example.accessoriesmanager.di.ApplicationScope
import com.example.accessoriesmanager.local.AppDatabase
import com.example.accessoriesmanager.local.entity.PendingEntityType
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.example.accessoriesmanager.local.entity.PendingOperationType
import com.example.accessoriesmanager.local.entity.toEntity
import com.example.accessoriesmanager.local.entity.toModel
import com.example.accessoriesmanager.model.Cutoff
import com.example.accessoriesmanager.model.CutoffsState
import com.example.accessoriesmanager.model.cutoffOf
import com.example.accessoriesmanager.model.decodeCutoff
import com.example.accessoriesmanager.model.encodeCutoff
import com.example.accessoriesmanager.model.findCutoffConflict
import com.example.accessoriesmanager.model.mergeLegacyCutoffs
import com.example.accessoriesmanager.model.mergeRemoteCutoffs
import com.example.accessoriesmanager.model.sortedNewestFirst
import com.example.accessoriesmanager.sync.SyncManager
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cortes de la cuenta con sesión abierta: se guardan primero en Room y se envían a Firestore por la
 * misma cola que los demás datos ([SyncManager]).
 *
 * Es @Singleton para que la pantalla de Instalaciones y la de Gestionar cortes vean la misma lista:
 * lo que se cambia en una se refleja en la otra sin recargar.
 */
@Singleton
class CutoffRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val firebase: FirebaseCutoffRepository,
    private val database: AppDatabase,
    private val auth: FirebaseAuth,
    private val connectivityObserver: ConnectivityObserver,
    private val syncManager: SyncManager,
    @ApplicationScope private val appScope: CoroutineScope,
    private val gson: Gson
) {

    private val cutoffDao = database.cutoffDao()
    private val pendingOperationDao = database.pendingOperationDao()
    private val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** Todo lo que lee y escribe la lista pasa por aquí, uno a la vez: así nada pisa un cambio a medias. */
    private val mutex = Mutex()

    private val _state = MutableStateFlow(CutoffsState(online = connectivityObserver.isOnline.value))

    /** Todos los cortes, más recientes primero, y si la lista ya terminó de cargar. */
    val state: StateFlow<CutoffsState> = _state.asStateFlow()

    init {
        appScope.launch {
            connectivityObserver.isOnline.collect { online -> _state.update { it.copy(online = online) } }
        }
        appScope.launch {
            signedInUser().collectLatest { uid -> if (uid == null) forget() else follow() }
        }
    }

    /** @return `null` si se guardó, o el mensaje de error si se solapa con otro corte. */
    suspend fun create(from: LocalDate, to: LocalDate): String? = mutex.withLock {
        val candidate = cutoffOf(from, to)
        findCutoffConflict(_state.value.cutoffs, candidate)?.let { return@withLock overlapMessage(it) }
        saveAndEnqueue(PendingOperationType.CREATE, candidate.copy(id = firebase.newId()))
        null
    }

    /** @return `null` si se guardó, o el mensaje de error si se solapa con otro corte. */
    suspend fun update(original: Cutoff, from: LocalDate, to: LocalDate): String? = mutex.withLock {
        val candidate = cutoffOf(from, to)
        val others = _state.value.cutoffs.filter { it.id != original.id }
        findCutoffConflict(others, candidate)?.let { return@withLock overlapMessage(it) }
        saveAndEnqueue(PendingOperationType.UPDATE, candidate.copy(id = original.id))
        null
    }

    /** Borra solo el rango de fechas: las instalaciones no se tocan. */
    suspend fun delete(cutoff: Cutoff) = mutex.withLock {
        saveAndEnqueue(PendingOperationType.DELETE, cutoff)
    }

    private fun overlapMessage(conflict: Cutoff): String =
        "Ese rango se cruza con otro corte (${conflict.from.format(fmt)} - ${conflict.to.format(fmt)})"

    // -------------------- Guardar y encolar --------------------

    /** NonCancellable: girar el teléfono justo al guardar no debe dejar la lista distinta de lo guardado. */
    private suspend fun saveAndEnqueue(operation: PendingOperationType, cutoff: Cutoff) = withContext(NonCancellable) {
        // En una sola transacción: el corte nunca queda guardado sin su envío pendiente, ni al revés
        database.withTransaction {
            if (operation == PendingOperationType.DELETE) cutoffDao.delete(cutoff.id)
            else cutoffDao.upsert(cutoff.toEntity())
            enqueue(operation, cutoff)
        }
        showSaved()
        syncManager.syncNow()
    }

    private suspend fun enqueue(operation: PendingOperationType, cutoff: Cutoff) {
        pendingOperationDao.insert(
            PendingOperationEntity(
                entityType = PendingEntityType.CUTOFF.name,
                operationType = operation.name,
                targetId = cutoff.id,
                payloadJson = if (operation == PendingOperationType.DELETE) "" else gson.toJson(cutoff.toEntity()),
                createdAt = System.currentTimeMillis(),
                status = "PENDING",
                lastError = null
            )
        )
    }

    private suspend fun savedCutoffs(): List<Cutoff> = cutoffDao.getAll().map { it.toModel() }

    private suspend fun showSaved() {
        val saved = sortedNewestFirst(savedCutoffs())
        _state.update { it.copy(cutoffs = saved, localReady = true) }
    }

    // -------------------- Cuenta --------------------

    private fun signedInUser(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    /** Sin sesión no queda ningún corte en el teléfono: la siguiente cuenta no debe verlos. */
    private suspend fun forget() = mutex.withLock {
        cutoffDao.clear()
        _state.update { CutoffsState(online = it.online) }
    }

    /** Muestra lo guardado y sigue los cambios de Firestore hasta que se cierre la sesión. */
    private suspend fun follow() = coroutineScope {
        mutex.withLock {
            importLegacy()
            showSaved()
        }
        val latest = MutableStateFlow<Snapshot?>(null)
        listenWhileOnline(connectivityObserver.isOnline, onError = ::onListenError) {
            latest.value = null // la lista de antes de perder la conexión ya puede estar vieja
            firebase.listen({ cutoffs, fromCache -> latest.value = Snapshot(cutoffs, fromCache) }, ::onListenError)
        }
        // También se vuelve a aplicar al vaciarse la cola: si lo pendiente no cambió nada en Firestore
        // (el corte ya existía), no llega otro aviso y se quedaría en pantalla la versión local.
        combine(latest, pendingCutoffIds()) { snapshot, _ -> snapshot }
            .collect { snapshot -> if (snapshot != null) applyRemote(snapshot) }
    }

    private fun pendingCutoffIds(): Flow<Set<String>> =
        pendingOperationDao.observeAll().map { it.cutoffIds() }.distinctUntilChanged()

    private fun List<PendingOperationEntity>.cutoffIds(): Set<String> =
        filter { it.entityType == PendingEntityType.CUTOFF.name }.mapNotNull { it.targetId }.toSet()

    private class Snapshot(val cutoffs: List<Cutoff>, val fromCache: Boolean)

    private suspend fun applyRemote(snapshot: Snapshot) = mutex.withLock {
        // La caché de Firestore puede estar vacía o atrasada: solo sirve si aquí no hay nada guardado
        if (snapshot.fromCache && _state.value.cutoffs.isNotEmpty()) return@withLock
        val merged = database.withTransaction {
            // Se leen aquí dentro, y no del flujo, para que correspondan a lo guardado en este momento
            val pendingIds = pendingOperationDao.getAllPending().cutoffIds()
            mergeRemoteCutoffs(snapshot.cutoffs, savedCutoffs(), pendingIds)
                .also { cutoffDao.replaceAll(it.map(Cutoff::toEntity)) }
        }
        _state.update { it.copy(cutoffs = merged, remoteReady = true) }
    }

    private fun onListenError(e: Exception) {
        Log.e("CutoffRepository", "No se pudieron leer los cortes de Firestore", e)
        // Se sigue con lo guardado en el teléfono en vez de dejar la pantalla cargando
        _state.update { it.copy(remoteReady = true) }
    }

    // -------------------- Cortes guardados por versiones anteriores --------------------

    /**
     * Antes los cortes vivían solo en SharedPreferences. La primera vez con sesión abierta pasan a la
     * base local y a la cola, y se borran de ahí para no subirlos otra vez.
     */
    private suspend fun importLegacy() {
        if (legacyPrefs.all.isEmpty()) return
        val legacy = readLegacy().map { it.copy(id = encodeCutoff(it)) }
        database.withTransaction {
            cutoffDao.upsertAll(legacy.map(Cutoff::toEntity))
            legacy.forEach { enqueue(PendingOperationType.CREATE, it) }
        }
        legacyPrefs.edit { clear() }
        if (legacy.isNotEmpty()) syncManager.syncNow()
    }

    /** El formato más viejo tenía el corte vigente aparte (cutoff_from / cutoff_to) y un historial. */
    private fun readLegacy(): List<Cutoff> {
        legacyPrefs.getStringSet(LEGACY_KEY_CUTOFFS, null)?.let { stored ->
            return sortedNewestFirst(stored.mapNotNull(::decodeCutoff))
        }
        val from = legacyPrefs.getLong(LEGACY_KEY_FROM, -1L)
        val to = legacyPrefs.getLong(LEGACY_KEY_TO, -1L)
        val current = if (from >= 0 && to >= 0) cutoffOf(LocalDate.ofEpochDay(from), LocalDate.ofEpochDay(to)) else null
        val history = legacyPrefs.getStringSet(LEGACY_KEY_HISTORY, emptySet()).orEmpty().mapNotNull(::decodeCutoff)
        return mergeLegacyCutoffs(current, history)
    }

    private companion object {
        const val LEGACY_PREFS_NAME = "installations_cutoff"
        const val LEGACY_KEY_CUTOFFS = "cutoffs"
        const val LEGACY_KEY_FROM = "cutoff_from"
        const val LEGACY_KEY_TO = "cutoff_to"
        const val LEGACY_KEY_HISTORY = "cutoff_history"
    }
}
