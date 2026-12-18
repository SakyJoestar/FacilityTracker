package com.example.accessoriesmanager.ui

import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.example.accessoriesmanager.R

/**
 * Muestra un cuadrito con [text] bajo esta vista, alineado a su borde derecho. No bloquea la
 * pantalla: se cierra solo a los [durationMs] o al tocar fuera de él.
 */
fun View.showTooltip(
    text: CharSequence,
    @DrawableRes icon: Int? = null,
    @ColorRes iconColor: Int? = null,
    durationMs: Long = 3_000
): PopupWindow {
    val content = LayoutInflater.from(context).inflate(R.layout.view_tooltip, null) as TextView
    content.text = text
    if (icon != null) {
        val drawable = if (iconColor != null) context.tintedIcon(icon, iconColor) else context.getDrawable(icon)
        content.setCompoundDrawablesRelativeWithIntrinsicBounds(drawable, null, null, null)
    }

    val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
    val popup = PopupWindow(content, wrap, wrap, false).apply {
        // Con fondo propio el PopupWindow se cierra al tocar fuera
        setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        isOutsideTouchable = true
        animationStyle = android.R.style.Animation_Toast
    }

    content.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
    popup.showAsDropDown(this, width - content.measuredWidth, 0)

    val dismiss = Runnable { if (popup.isShowing) popup.dismiss() }
    postDelayed(dismiss, durationMs)
    popup.setOnDismissListener { removeCallbacks(dismiss) }
    return popup
}
