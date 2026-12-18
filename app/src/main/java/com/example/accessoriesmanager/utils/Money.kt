package com.example.accessoriesmanager.utils

import java.text.NumberFormat
import java.util.Locale

/**
 * Formato de dinero de toda la app: pesos colombianos sin decimales ("$ 45.000").
 * NumberFormat no es seguro entre hilos, por eso hay uno por hilo y no uno compartido.
 */
private val moneyFormat = ThreadLocal.withInitial {
    NumberFormat.getNumberInstance(Locale("es", "CO")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
}

fun formatMoney(value: Long): String = "$ " + moneyFormat.get()!!.format(value)
