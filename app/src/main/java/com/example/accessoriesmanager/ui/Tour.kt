package com.example.accessoriesmanager.ui

import android.view.View
import androidx.annotation.StringRes

/**
 * Un paso del tutorial: qué elemento resaltar y qué decir de él.
 * [target] se busca en el momento de mostrar el paso (la pantalla puede cambiar mientras el
 * tutorial avanza); null = cuadro centrado, sin resaltar nada (ej. la bienvenida).
 */
class TourStep(
    @StringRes val title: Int,
    @StringRes val body: Int,
    val target: (() -> View?)? = null
)

/**
 * Lleva la cuenta del paso actual. Un paso cuyo elemento no está en pantalla (ej. la lista vacía
 * no tiene tarjetas) se salta. [isAvailable] se consulta cada vez porque la disponibilidad cambia:
 * la lista puede terminar de cargar mientras el usuario lee los primeros pasos.
 */
class TourNavigator(private val size: Int, private val isAvailable: (Int) -> Boolean) {

    var current: Int = -1
        private set

    /** Primer paso disponible, o null si no hay ninguno. */
    fun start(): Int? = move(from = -1, step = +1)

    /** Siguiente paso disponible, o null si ya era el último (el tutorial termina). */
    fun next(): Int? = move(from = current, step = +1)

    /** Paso anterior disponible, o null si es el primero (se queda donde está). */
    fun back(): Int? = move(from = current, step = -1)

    val isFirst: Boolean get() = (0 until current).none(isAvailable)
    val isLast: Boolean get() = (current + 1 until size).none(isAvailable)

    /** Posición para "Paso 2 de 7", contando solo los pasos disponibles. */
    fun progress(): Pair<Int, Int> {
        val available = (0 until size).filter(isAvailable)
        return (available.indexOf(current) + 1).coerceAtLeast(1) to available.size.coerceAtLeast(1)
    }

    private fun move(from: Int, step: Int): Int? {
        var i = from + step
        while (i in 0 until size) {
            if (isAvailable(i)) {
                current = i
                return i
            }
            i += step
        }
        return null
    }
}

/**
 * Dónde va el cuadro del tutorial (su borde de arriba, en px): debajo del elemento si cabe,
 * si no encima, y si no cabe en ninguno, del lado con más espacio sin salirse de la pantalla.
 * Sin elemento ([targetTop] null), centrado.
 */
fun placeTourCard(targetTop: Int?, targetBottom: Int?, cardHeight: Int, containerHeight: Int, gap: Int): Int {
    val maxTop = (containerHeight - gap - cardHeight).coerceAtLeast(gap)
    if (targetTop == null || targetBottom == null) return ((containerHeight - cardHeight) / 2).coerceIn(gap, maxTop)

    val below = targetBottom + gap
    if (below + cardHeight <= containerHeight - gap) return below

    val above = targetTop - gap - cardHeight
    if (above >= gap) return above

    val spaceBelow = containerHeight - targetBottom
    return (if (spaceBelow >= targetTop) below else above).coerceIn(gap, maxTop)
}
