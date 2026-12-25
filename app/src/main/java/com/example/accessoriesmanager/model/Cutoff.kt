package com.example.accessoriesmanager.model

import java.time.LocalDate

// Lógica pura (sin Android) de los cortes, para poder probarla con tests unitarios.

/**
 * Un corte: rango de fechas, con ambos días incluidos, que agrupa instalaciones para cobrarlas.
 * Los cortes no pueden solaparse, para que ninguna instalación quede en dos cortes.
 *
 * @property id documento de Firestore; no cambia aunque se editen las fechas.
 */
data class Cutoff(val from: LocalDate, val to: LocalDate, val id: String = "")

enum class CutoffStatus { CURRENT, UPCOMING, PAST }

/** Crea un corte ordenando el rango si "desde" quedó después de "hasta". */
fun cutoffOf(from: LocalDate, to: LocalDate): Cutoff =
    if (from.isAfter(to)) Cutoff(to, from) else Cutoff(from, to)

/**
 * Corte vigente: el último que ya empezó (su "desde" es hoy o antes).
 *
 * Como los cortes no se solapan, si alguno contiene a [today] es justamente ese. Si hoy cae en un
 * hueco entre cortes, sigue vigente el anterior hasta que empiece el siguiente (regla acordada con
 * el usuario). Un corte futuro no es vigente hasta su fecha de inicio.
 */
fun currentCutoff(cutoffs: List<Cutoff>, today: LocalDate): Cutoff? =
    cutoffs.filter { !it.from.isAfter(today) }.maxByOrNull { it.from }

fun cutoffStatus(cutoff: Cutoff, cutoffs: List<Cutoff>, today: LocalDate): CutoffStatus = when {
    cutoff == currentCutoff(cutoffs, today) -> CutoffStatus.CURRENT
    cutoff.from.isAfter(today) -> CutoffStatus.UPCOMING
    else -> CutoffStatus.PAST
}

/**
 * Primer corte de [cutoffs] que comparte al menos un día con [candidate], o `null` si no hay solape.
 *
 * @param replacing el corte que se está editando: no se compara consigo mismo.
 */
fun findCutoffConflict(cutoffs: List<Cutoff>, candidate: Cutoff, replacing: Cutoff? = null): Cutoff? =
    cutoffs
        .filter { it != replacing }
        .firstOrNull { !candidate.from.isAfter(it.to) && !it.from.isAfter(candidate.to) }

/**
 * Cortes que comparten algún día con otro de la misma lista. En un teléfono no pasa, porque se valida
 * al guardar; sí puede pasar si dos teléfonos de la misma cuenta los crean sin conexión.
 */
fun overlappingCutoffs(cutoffs: List<Cutoff>): Set<Cutoff> =
    cutoffs.filter { findCutoffConflict(cutoffs, it, replacing = it) != null }.toSet()

/**
 * Une lo que llega de Firestore con lo guardado en el teléfono. Manda Firestore, salvo en los cortes
 * con cambios sin enviar ([pendingIds]): ahí vale lo local, también si lo local es que se eliminó.
 */
fun mergeRemoteCutoffs(remote: List<Cutoff>, local: List<Cutoff>, pendingIds: Set<String>): List<Cutoff> =
    sortedNewestFirst(remote.filter { it.id !in pendingIds } + local.filter { it.id in pendingIds })

/**
 * Lista de cortes y si ya se puede confiar en ella. Mientras no esté [loaded], una lista vacía no
 * significa "no hay cortes": en un teléfono nuevo todavía pueden estar llegando.
 */
data class CutoffsState(
    val cutoffs: List<Cutoff> = emptyList(),
    val localReady: Boolean = false,
    val remoteReady: Boolean = false,
    val online: Boolean = true
) {
    val loaded: Boolean get() = localReady && (cutoffs.isNotEmpty() || remoteReady || !online)
}

/** Más recientes primero: así se muestran en la lista y en el filtro. */
fun sortedNewestFirst(cutoffs: Collection<Cutoff>): List<Cutoff> =
    cutoffs.distinct().sortedByDescending { it.from }

/** Une el formato anterior (un corte vigente guardado aparte + historial) en una sola lista. */
fun mergeLegacyCutoffs(current: Cutoff?, history: List<Cutoff>): List<Cutoff> =
    sortedNewestFirst(history + listOfNotNull(current))

/**
 * Formato en que se guardaban antes en SharedPreferences: "díaEpochDesde_díaEpochHasta". También es
 * el id de los cortes que se suben desde ahí: si dos teléfonos tenían el mismo, queda uno solo.
 */
fun encodeCutoff(cutoff: Cutoff): String = "${cutoff.from.toEpochDay()}_${cutoff.to.toEpochDay()}"

fun decodeCutoff(value: String): Cutoff? {
    val parts = value.split("_")
    val from = parts.getOrNull(0)?.toLongOrNull()?.let(LocalDate::ofEpochDay)
    val to = parts.getOrNull(1)?.toLongOrNull()?.let(LocalDate::ofEpochDay)
    return if (from != null && to != null) cutoffOf(from, to) else null
}
