package com.example.accessoriesmanager.model

/** Por qué una lista no muestra nada: todavía no hay datos, o la búsqueda no encontró ninguno. */
enum class EmptyReason { NO_DATA, NO_RESULTS }

/** Lo que muestra una pantalla de catálogo. [empty] es null si hay elementos o si aún no carga. */
data class CatalogList<T>(val items: List<T>, val empty: EmptyReason?)

/**
 * null si no hay que mostrar mensaje. Mientras no [loaded] tampoco: si no, "Todavía no hay..."
 * aparecería un instante cada vez que se abre la pantalla.
 */
fun emptyReason(loaded: Boolean, isEmpty: Boolean, isFiltered: Boolean): EmptyReason? = when {
    !loaded || !isEmpty -> null
    isFiltered -> EmptyReason.NO_RESULTS
    else -> EmptyReason.NO_DATA
}

/** Busca [query] en cualquier parte del texto, sin distinguir mayúsculas ni tildes. */
fun <T> searchCatalog(all: List<T>, loaded: Boolean, query: String, textOf: (T) -> String): CatalogList<T> {
    val wanted = normalizeForPrefix(query)
    val shown = if (wanted.isEmpty()) all else all.filter { normalizeForPrefix(textOf(it)).contains(wanted) }
    return CatalogList(shown, emptyReason(loaded, shown.isEmpty(), isFiltered = wanted.isNotEmpty() && all.isNotEmpty()))
}
