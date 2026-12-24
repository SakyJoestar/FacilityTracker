package com.example.accessoriesmanager.ui

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Espera a que la pantalla termine de dibujarse y la lista cargue antes de resaltar algo. */
private const val TOUR_DELAY_MS = 700L

/**
 * Muestra el tutorial de esta pantalla la primera vez que se abre. [key] es la marca de "ya visto"
 * en [OnboardingPrefs]. Se llama desde `onViewCreated`.
 *
 * Vive lo mismo que la vista: si se destruye con el tutorial abierto (ej. se gira el teléfono),
 * el tutorial se cierra sin darse por visto y vuelve a salir la próxima vez.
 */
fun Fragment.showTourOnce(key: String, steps: List<TourStep>) {
    val activity = requireActivity() as? AppCompatActivity ?: return
    if (OnboardingPrefs.isSeen(activity, key)) return

    viewLifecycleOwner.lifecycleScope.launch {
        delay(TOUR_DELAY_MS)
        val tour = TourOverlay.start(activity, steps) { OnboardingPrefs.markSeen(activity, key) }
            ?: return@launch
        try {
            awaitCancellation()
        } finally {
            tour.dismiss()
        }
    }
}

/** El contenedor más cercano de tipo [T] que envuelve a esta vista (ej. la tarjeta de un campo). */
inline fun <reified T : View> View.enclosing(): T? =
    generateSequence<View>(this) { it.parent as? View }.filterIsInstance<T>().firstOrNull()
