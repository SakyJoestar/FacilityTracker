package com.example.accessoriesmanager.model

/** Estado de pago que se muestra en la tarjeta de una instalación. */
enum class PayState { PAID, INCOMPLETE, UNPAID }

/**
 * Lee el estado guardado (acepta los nombres viejos que hay en Firestore); si no lo reconoce,
 * lo deduce de los totales.
 */
fun payStateOf(item: Installation): PayState =
    when (item.state?.trim()?.lowercase().orEmpty()) {
        "paid", "pagado", "pago", "pagada", "pagado_total", "pagado_ok",
        "pagado✅", "pagado_okay" -> PayState.PAID

        "incomplete", "incompleto", "abonado", "abono", "partial", "parcial",
        "parcialmente_pagado" -> PayState.INCOMPLETE

        "unpaid", "no_pagado", "nopagado", "no pagado", "pendiente", "no_pagada" -> PayState.UNPAID

        else -> {
            val total = item.totalWorked ?: 0L
            val unpaid = item.totalUnpaid ?: 0L
            val paid = item.totalPaid ?: 0L
            when {
                total <= 0L -> PayState.UNPAID
                unpaid == 0L -> PayState.PAID
                paid == 0L -> PayState.UNPAID
                else -> PayState.INCOMPLETE
            }
        }
    }
