package com.example.accessoriesmanager.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.accessoriesmanager.R

/**
 * Ícono para el título de un modal, pintado con [color] (ej. el embudo naranja de "Filtrar").
 * Se usa `mutate()` para no cambiarle el color al mismo ícono en el resto de la app.
 */
fun Context.tintedIcon(@DrawableRes icon: Int, @ColorRes color: Int): Drawable? =
    ContextCompat.getDrawable(this, icon)?.mutate()?.apply {
        setTint(ContextCompat.getColor(this@tintedIcon, color))
    }

/**
 * Pinta de rojo el botón principal de un modal que borra algo, para que no se confunda
 * con un "Aceptar" normal. Llamar después de `show()`, cuando el botón ya existe.
 */
fun AlertDialog.markDestructive(): AlertDialog = apply {
    getButton(AlertDialog.BUTTON_POSITIVE)?.backgroundTintList =
        ColorStateList.valueOf(ContextCompat.getColor(context, R.color.error))
}
