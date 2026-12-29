package com.example.accessoriesmanager.model

import java.text.Normalizer

/**
 * Filtro de vehículos de una sede o de un accesorio: "solo los que empiezan por Ford". Sin prefijos
 * valen todos los vehículos; con varios, los que cumplan cualquiera de ellos.
 */
fun matchesVehiclePrefixes(vehicleLabel: String, prefixes: List<String>): Boolean {
    val wanted = prefixes.map(::normalizeForPrefix).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return true
    val label = normalizeForPrefix(vehicleLabel)
    return wanted.any { label.startsWith(it) }
}

fun List<Vehicle>.filterByPrefixes(prefixes: List<String>): List<Vehicle> =
    filter { matchesVehiclePrefixes(it.displayName, prefixes) }

/** Agrega [raw] al final, limpio. Si está vacío o ya existe (sin contar mayúsculas ni tildes), no cambia nada. */
fun List<String>.plusPrefix(raw: String): List<String> {
    val clean = raw.trim().replace(SPACES, " ")
    val key = normalizeForPrefix(clean)
    return if (key.isEmpty() || any { normalizeForPrefix(it) == key }) this else this + clean
}

/** Todos los prefijos que ya usa alguna sede, sin repetir y en orden alfabético, para reutilizarlos. */
fun List<Headquarter>.usedVehiclePrefixes(): List<String> = flatMap { it.vehiclePrefixes }.distinctPrefixes()

/** Prefijos sin repetir (sin contar mayúsculas ni tildes) y en orden alfabético. */
fun List<String>.distinctPrefixes(): List<String> =
    fold(emptyList<String>()) { acc, prefix -> acc.plusPrefix(prefix) }
        .sortedBy(::normalizeForPrefix)

/** Para comparar: sin mayúsculas ni tildes, y "Ford - Fiesta" igual que "Ford Fiesta". */
internal fun normalizeForPrefix(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .lowercase()
        .replace(" - ", " ")
        .replace(SPACES, " ")
        .trim()

private val ACCENTS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")
