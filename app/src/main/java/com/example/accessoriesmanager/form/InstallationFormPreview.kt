package com.example.accessoriesmanager.form

import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.model.installationSubtitle
import com.example.accessoriesmanager.model.installationTitle
import com.google.android.material.button.MaterialButtonToggleGroup

/**
 * Bloque oscuro de arriba del formulario de instalación: muestra la instalación tal como
 * se verá en la lista (título, vehículo, estado de pago y totales) mientras se llena.
 *
 * Solo lee los campos del formulario; no guarda nada. Los totales y el estado de pago
 * los sigue calculando [InstallationTotalsController], que los escribe en campos ocultos
 * (`etTotalWorked`, `etPaid`, `etUnpaid`, `tgPaymentStatus`): aquí se copian de ahí.
 */
internal fun bindInstallationPreview(container: View) {
    val etOrder = container.findViewById<TextView>(R.id.etOrder)
    val etSerie = container.findViewById<TextView>(R.id.etSerie)
    val etPlate = container.findViewById<TextView>(R.id.etPlate)
    val actVehicle = container.findViewById<TextView>(R.id.actVehicle)
    val etTotal = container.findViewById<TextView>(R.id.etTotalWorked)
    val etPaid = container.findViewById<TextView>(R.id.etPaid)
    val etUnpaid = container.findViewById<TextView>(R.id.etUnpaid)
    val tgPayment = container.findViewById<MaterialButtonToggleGroup>(R.id.tgPaymentStatus)

    val tvTitle = container.findViewById<TextView>(R.id.tvPreviewTitle)
    val tvStatus = container.findViewById<TextView>(R.id.tvPreviewStatus)
    val tvSubtitle = container.findViewById<TextView>(R.id.tvPreviewSubtitle)
    val tvTotal = container.findViewById<TextView>(R.id.tvPreviewTotal)
    val tvPaid = container.findViewById<TextView>(R.id.tvPreviewPaid)
    val tvUnpaid = container.findViewById<TextView>(R.id.tvPreviewUnpaid)

    fun money(view: TextView) = "$ " + view.text?.toString()?.trim().orEmpty().ifEmpty { "0" }

    fun refresh() {
        val order = etOrder.text?.toString()?.trim()?.toIntOrNull()
        val serie = etSerie.text?.toString()
        val plate = etPlate.text?.toString()
        val vehicle = actVehicle.text?.toString().orEmpty()

        tvTitle.text = installationTitle(order, serie, plate)
        val subtitle = installationSubtitle(vehicle, order, serie, plate)
        tvSubtitle.text = subtitle
        tvSubtitle.isVisible = subtitle.isNotEmpty()

        tvTotal.text = money(etTotal)
        tvPaid.text = container.context.getString(R.string.pagado_valor, money(etPaid))
        tvUnpaid.text = container.context.getString(R.string.no_pagado_valor, money(etUnpaid))

        val (label, color) = when (tgPayment.checkedButtonId) {
            R.id.btnPaid -> container.context.getString(R.string.pagado) to R.color.hero_paid
            R.id.btnPartiallyPaid -> container.context.getString(R.string.incompleto) to R.color.hero_partial
            else -> container.context.getString(R.string.no_pagado_2) to R.color.hero_unpaid
        }
        tvStatus.text = label
        tvStatus.setTextColor(ContextCompat.getColor(container.context, color))
    }

    listOf(etOrder, etSerie, etPlate, actVehicle, etTotal, etPaid, etUnpaid)
        .forEach { it.doAfterTextChanged { refresh() } }
    tgPayment.addOnButtonCheckedListener { _, _, _ -> refresh() }
    refresh()
}
