package com.example.accessoriesmanager.model

/** [options]: marcas que se pueden elegir en el filtro; [selected]: las elegidas (vacío = sin filtro). */
data class BrandFilterState(
    val options: List<String> = emptyList(),
    val selected: Set<String> = emptySet()
)

/**
 * Como [searchCatalog], para catálogos con marcas: además filtra por [brands] y busca por marca y por
 * modelo. "Swift" encuentra lo que es de Suzuki porque en [vehicles] hay un Suzuki Swift.
 *
 * Lo que es para todas las marcas (sin prefijos) solo sale por su nombre: si saliera en cada marca y
 * en cada modelo, el filtro no serviría para encontrar lo que es propio de una marca.
 */
fun <T> searchCatalogByBrand(
    all: List<T>,
    loaded: Boolean,
    query: String,
    brands: Set<String>,
    vehicles: List<Vehicle>,
    nameOf: (T) -> String,
    prefixesOf: (T) -> List<String>
): CatalogList<T> {
    val wanted = normalizeForPrefix(query)
    // Se buscan una sola vez, y no por cada elemento de la lista: esto corre con cada letra que se escribe
    val foundVehicles =
        if (wanted.isEmpty()) emptyList() else vehicles.map { it.displayName }.filter { hasWordStartingWith(it, wanted) }

    fun matchesQuery(item: T): Boolean {
        if (wanted.isEmpty() || normalizeForPrefix(nameOf(item)).contains(wanted)) return true
        val prefixes = prefixesOf(item)
        if (prefixes.isEmpty()) return false
        return prefixes.any { hasWordStartingWith(it, wanted) } ||
            foundVehicles.any { matchesVehiclePrefixes(it, prefixes) }
    }

    val shown = all.filter { matchesBrands(prefixesOf(it), brands) && matchesQuery(it) }
    val isFiltered = (wanted.isNotEmpty() || brands.isNotEmpty()) && all.isNotEmpty()
    return CatalogList(shown, emptyReason(loaded, shown.isEmpty(), isFiltered))
}

/** Basta tener una de las marcas elegidas. "Ford" incluye a quien solo usa "Ford Fiesta". */
private fun matchesBrands(prefixes: List<String>, brands: Set<String>): Boolean =
    brands.isEmpty() || prefixes.any { matchesVehiclePrefixes(it, brands.toList()) }

/** [wanted] ya viene normalizado. "Suzuki - Grand Vitara" coincide con "vitara" y con "grand vi", no con "tara". */
private fun hasWordStartingWith(text: String, wanted: String): Boolean =
    " ${normalizeForPrefix(text)}".contains(" $wanted")
