package com.example.accessoriesmanager.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.TextView
import androidx.core.view.isVisible
import com.example.accessoriesmanager.R
import com.google.android.material.appbar.MaterialToolbar

/**
 * Barra superior en dos líneas: el nombre de la app arriba (fijo, en el layout) y la sección
 * abajo. El título llega por el camino normal (`supportActionBar.title`, la navegación o los
 * formularios) y aquí se pasa al TextView propio, así ninguna pantalla tiene que saber del diseño.
 * Sin título (Accesorios, Vehículos, Sedes: su bloque ya lo muestra grande) queda solo el nombre.
 */
class SectionToolbar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.toolbarStyle
) : MaterialToolbar(context, attrs, defStyleAttr) {

    override fun setTitle(title: CharSequence?) {
        // Puede llamarse desde el constructor, antes de que existan las vistas hijas
        val titleView = findViewById<TextView?>(R.id.tvToolbarTitle)
        if (titleView == null) {
            super.setTitle(title)
            return
        }
        titleView.text = title
        titleView.isVisible = !title.isNullOrBlank()
        super.setTitle(null)
    }
}
