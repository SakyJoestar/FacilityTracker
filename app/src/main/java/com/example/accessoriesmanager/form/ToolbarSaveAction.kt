package com.example.accessoriesmanager.form

import com.example.accessoriesmanager.R
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import androidx.core.view.MenuProvider
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.google.android.material.button.MaterialButton

/**
 * Agrega a la barra superior un "Guardar" que equivale a tocar [saveButton] (el botón de abajo
 * del formulario), para poder guardar aunque el teclado lo tape. No tiene lógica propia: pasa por
 * la misma validación, y si el de abajo está desactivado (ej. "Guardando..."), este no hace nada.
 * Se quita solo al salir del formulario, porque el menú sigue el ciclo de vida de la vista.
 */
fun Fragment.addToolbarSaveAction(saveButton: MaterialButton) {
    requireActivity().addMenuProvider(object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menu.add(Menu.NONE, MENU_SAVE_ID, Menu.NONE, R.string.guardar)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }

        override fun onPrepareMenu(menu: Menu) {
            // Mismo texto que el de abajo: "Guardar" al crear, "Actualizar" al editar
            menu.findItem(MENU_SAVE_ID)?.title = saveButton.text.takeIf { saveButton.isEnabled } ?: saveButton.context.getString(R.string.guardar)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            if (menuItem.itemId != MENU_SAVE_ID) return false
            if (saveButton.isEnabled) saveButton.performClick()
            return true
        }
    }, viewLifecycleOwner, Lifecycle.State.RESUMED)

    // El texto del botón de abajo cambia después (ej. "Verificando..." mientras carga y luego
    // "Actualizar" al editar): cada cambio vuelve a armar la barra para que el de arriba lo copie.
    saveButton.doAfterTextChanged { activity?.invalidateMenu() }
}

private const val MENU_SAVE_ID = 0x5A7E
