package com.example.accessoriesmanager.model

/**
 * Retrocompatible: headquarter/vehicle solían guardarse como Map (objeto embebido) y ahora
 * se guardan como texto libre. Un mismo documento antiguo en Firestore puede traer cualquiera
 * de las dos formas, así que todo lo que muestra estas etiquetas pasa por aquí.
 */
@Suppress("UNCHECKED_CAST")
fun headquarterLabelFromAny(value: Any?): String {
    if (value == null) return ""
    return when (value) {
        is String -> value.trim()
        is Map<*, *> -> ((value["name"] as? String).orEmpty()).trim()
        else -> value.toString().trim()
    }
}

@Suppress("UNCHECKED_CAST")
fun vehicleLabelFromAny(value: Any?): String {
    if (value == null) return ""
    return when (value) {
        is String -> value.trim()
        is Map<*, *> -> {
            val make = (value["make"] as? String).orEmpty().trim()
            val model = (value["model"] as? String).orEmpty().trim()
            listOf(make, model).filter { it.isNotBlank() }.joinToString(" - ").trim()
        }
        else -> value.toString().trim()
    }
}

/**
 * Identificadores que existen, con su etiqueta, en el orden de prioridad acordado con el usuario:
 * Orden → Serie → Placa. El formulario exige al menos uno, pero datos viejos pueden no tener ninguno.
 */
fun installationIdentifiers(order: Int?, serie: String?, plate: String?): List<String> = listOfNotNull(
    order?.let { "Orden $it" },
    serie?.trim()?.takeIf { it.isNotEmpty() }?.let { "Serie $it" },
    plate?.trim()?.takeIf { it.isNotEmpty() }?.let { "Placa $it" }
)

/** Título de la tarjeta: el primer identificador que exista (nunca queda en blanco). */
fun installationTitle(order: Int?, serie: String?, plate: String?): String =
    installationIdentifiers(order, serie, plate).firstOrNull() ?: "Sin identificador"

/** Línea bajo el título: el vehículo y los identificadores que no quedaron como título. */
fun installationSubtitle(vehicle: String, order: Int?, serie: String?, plate: String?): String =
    (listOf(vehicle.trim()) + installationIdentifiers(order, serie, plate).drop(1))
        .filter { it.isNotEmpty() }
        .joinToString(" · ")

/**
 * Nombre de archivo, sin extensión, de una foto descargada: "Orden 9001" y posición 0 → "Orden_9001_foto_1".
 * Cambia por "_" lo que no sea letra, número o guion, porque serie y placa son texto libre.
 */
fun installationPhotoName(title: String, position: Int): String =
    title.replace(Regex("[^\\p{L}\\p{N}-]+"), "_").trim('_') + "_foto_${position + 1}"
