package com.example.accessoriesmanager.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.ItemInstallationBinding
import com.example.accessoriesmanager.model.Installation
import com.example.accessoriesmanager.model.headquarterLabelFromAny
import com.example.accessoriesmanager.model.installationSubtitle
import com.example.accessoriesmanager.model.installationTitle
import com.example.accessoriesmanager.model.vehicleLabelFromAny
import java.text.NumberFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Tarjetas de Instalaciones (estilo C). Una sola tarjeta que muestra u oculta el detalle según
 * esté abierta; antes había dos layouts (cerrada y abierta) con los mismos datos repetidos.
 */
class InstallationAdapter(
    private val onToggleExpand: (String) -> Unit,
    private val onEdit: (Installation) -> Unit,
    private val onDelete: (Installation) -> Unit,
    private val onMark: (Installation) -> Unit,
) : ListAdapter<Installation, InstallationAdapter.VH>(Diff) {

    private var expandedIds: Set<String> = emptySet()

    fun submitWithExpanded(
        list: List<Installation>,
        expanded: Set<String>,
        onCommitted: (() -> Unit)? = null
    ) {
        val old = expandedIds
        expandedIds = expanded

        submitList(list) {
            val changed = (old - expandedIds) + (expandedIds - old)
            changed.forEach { id ->
                val pos = currentList.indexOfFirst { it.id == id }
                if (pos != -1) notifyItemChanged(pos)
            }

            onCommitted?.invoke() // ✅ aquí ya puedes scrollear seguro
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemInstallationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        holder.bind(item, expanded = item.id != null && expandedIds.contains(item.id))
    }

    // -------------------- Estado / Color --------------------

    private enum class PayState { PAID, INCOMPLETE, UNPAID }

    private fun normalizePayState(item: Installation): PayState {
        val s = item.state?.trim()?.lowercase().orEmpty()

        return when (s) {
            "paid", "pagado", "pago", "pagada", "pagado_total", "pagado_ok",
            "pagado✅", "pagado_okay", "pagado " -> PayState.PAID

            "incomplete", "incompleto", "abonado", "abono", "partial", "parcial",
            "parcialmente_pagado", "abonado " -> PayState.INCOMPLETE

            "unpaid", "no_pagado", "nopagado", "no pagado", "pendiente", "no_pagada" -> PayState.UNPAID

            // Compatibilidad con tus toggles
            "pagado" -> PayState.PAID
            "no_pagado" -> PayState.UNPAID
            "parcial" -> PayState.INCOMPLETE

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
    }

    /** Color de la franja superior y del texto de estado. */
    private fun stripColorRes(ps: PayState): Int = when (ps) {
        PayState.PAID -> R.color.inst_paid_bg
        PayState.INCOMPLETE -> R.color.inst_incomplete_bg
        PayState.UNPAID -> R.color.inst_unpaid_bg
    }

    private fun statusTextColorRes(ps: PayState): Int = when (ps) {
        PayState.PAID -> R.color.status_paid_fg
        PayState.INCOMPLETE -> R.color.status_partial_fg
        PayState.UNPAID -> R.color.status_unpaid_fg
    }

    private fun statusLabel(ps: PayState, item: Installation): String = when (ps) {
        PayState.PAID -> "Pagado"
        PayState.INCOMPLETE -> "Incompleto · debe ${money(item.totalUnpaid ?: 0L)}"
        PayState.UNPAID -> "No pagado"
    }

    // -------------------- Tarjeta --------------------

    inner class VH(
        private val binding: ItemInstallationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val accessoriesAdapter = OpenAccessoriesAdapter()

        init {
            binding.rvAccessories.layoutManager = LinearLayoutManager(binding.root.context)
            binding.rvAccessories.adapter = accessoriesAdapter
            binding.rvAccessories.isNestedScrollingEnabled = false
        }

        fun bind(item: Installation, expanded: Boolean) = with(binding) {
            val context = root.context

            // Clicks
            cardInstallation.setOnClickListener { item.id?.let(onToggleExpand) }
            btnEdit.setOnClickListener { onEdit(item) }
            btnDelete.setOnClickListener { onDelete(item) }
            btnCheck.setOnClickListener { onMark(item) }

            // Mismo criterio que el diálogo de marcar (InstallationsFragment.showMarkAllDialog):
            // si no debe nada, el botón la desmarca
            val fullyPaid = (item.totalUnpaid ?: 0L) == 0L
            btnCheck.text = if (fullyPaid) "Marcar como no pagado" else "Marcar pagado"

            // Estado + color
            val ps = normalizePayState(item)
            viewStatusBar.setBackgroundColor(ContextCompat.getColor(context, stripColorRes(ps)))
            tvPagadoValue.text = "· ${statusLabel(ps, item)}"
            tvPagadoValue.setTextColor(ContextCompat.getColor(context, statusTextColorRes(ps)))

            // Título Orden → Serie → Placa; lo que no es título va debajo junto al vehículo
            tvTitle.text = installationTitle(item.order, item.serie, item.plate)
            tvSubtitle.text = installationSubtitle(
                vehicleLabelFromAny(item.vehicle), item.order, item.serie, item.plate
            )
            tvSubtitle.isVisible = tvSubtitle.text.isNotEmpty()

            tvFecha.text = item.date?.toDate()
                ?.toInstant()
                ?.atZone(ZoneId.systemDefault())
                ?.toLocalDate()
                ?.format(dateFormatter)
                ?: "-"

            tvTotalValue.text = money(item.totalWorked ?: 0L)

            // Detalle
            layoutDetails.isVisible = expanded
            ivExpand.rotation = if (expanded) 180f else 0f
            if (expanded) {
                tvCondicionValue.text = "Condición: ${item.condition.orEmpty().ifBlank { "-" }}"
                tvBodegaValue.text = "Bodega: ${item.warehouse.orEmpty().ifBlank { "-" }}"
                tvSedeValue.text = "Sede: ${headquarterLabelFromAny(item.headquarter).ifBlank { "-" }}"
                tvIncrementValue.text = "Incremento: ${money(item.increment ?: 0L)}"
                tvPaidSplit.text =
                    "Pagado ${money(item.totalPaid ?: 0L)} · No pagado ${money(item.totalUnpaid ?: 0L)}"

                val comment = item.comment.orEmpty().trim()
                tvComment.isVisible = comment.isNotBlank()
                tvComment.text = "Comentario: $comment"

                accessoriesAdapter.submit(item.accessories)
            }
        }
    }

    private fun money(value: Long): String = "$ ${numberFormatter.format(value)}"

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<Installation>() {
            override fun areItemsTheSame(oldItem: Installation, newItem: Installation): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Installation, newItem: Installation): Boolean =
                oldItem == newItem
        }

        private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        private val numberFormatter = NumberFormat
            .getNumberInstance(Locale("es", "CO"))
            .apply {
                maximumFractionDigits = 0
                minimumFractionDigits = 0
            }
    }
}
