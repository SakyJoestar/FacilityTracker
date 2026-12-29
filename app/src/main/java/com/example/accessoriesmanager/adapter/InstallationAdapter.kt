package com.example.accessoriesmanager.adapter

import com.example.accessoriesmanager.utils.formatMoney
import com.example.accessoriesmanager.model.PayState
import com.example.accessoriesmanager.model.payStateOf
import android.content.Context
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Tarjetas de Instalaciones (estilo C). Una sola tarjeta que muestra u oculta el detalle según
 * esté abierta; antes había dos layouts (cerrada y abierta) con los mismos datos repetidos.
 */
class InstallationAdapter(
    private val onToggleExpand: (String) -> Unit,
    private val onEdit: (Installation) -> Unit,
    private val onDelete: (Installation) -> Unit,
    private val onMark: (Installation) -> Unit,
    private val onPhotoClick: (Installation, position: Int) -> Unit,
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

    private fun statusLabel(context: Context, ps: PayState, item: Installation): String = when (ps) {
        PayState.PAID -> context.getString(R.string.pagado)
        PayState.INCOMPLETE -> context.getString(R.string.incompleto_debe, formatMoney(item.totalUnpaid ?: 0L))
        PayState.UNPAID -> context.getString(R.string.no_pagado_2)
    }

    // -------------------- Tarjeta --------------------

    inner class VH(
        private val binding: ItemInstallationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val accessoriesAdapter = OpenAccessoriesAdapter()
        private var boundItem: Installation? = null
        private val thumbnailsAdapter = InstallationThumbnailsAdapter { position ->
            boundItem?.let { onPhotoClick(it, position) }
        }

        init {
            binding.rvAccessories.layoutManager = LinearLayoutManager(binding.root.context)
            binding.rvAccessories.adapter = accessoriesAdapter
            binding.rvAccessories.isNestedScrollingEnabled = false
            binding.rvPhotos.adapter = thumbnailsAdapter
        }

        fun bind(item: Installation, expanded: Boolean) = with(binding) {
            val context = root.context
            boundItem = item

            // Clicks
            cardInstallation.setOnClickListener { item.id?.let(onToggleExpand) }
            btnEdit.setOnClickListener { onEdit(item) }
            btnDelete.setOnClickListener { onDelete(item) }
            btnCheck.setOnClickListener { onMark(item) }

            // Mismo criterio que el diálogo de marcar (InstallationsFragment.showMarkAllDialog):
            // si no debe nada, el botón la desmarca
            val fullyPaid = (item.totalUnpaid ?: 0L) == 0L
            btnCheck.setText(if (fullyPaid) R.string.marcar_como_no_pagado else R.string.marcar_pagado)

            // Estado + color
            val ps = payStateOf(item)
            viewStatusBar.setBackgroundColor(ContextCompat.getColor(context, stripColorRes(ps)))
            tvPagadoValue.text = "· ${statusLabel(context, ps, item)}"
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

            tvTotalValue.text = formatMoney(item.totalWorked ?: 0L)

            // Detalle
            layoutDetails.isVisible = expanded
            ivExpand.rotation = if (expanded) 180f else 0f
            if (expanded) {
                tvCondicionValue.text = context.getString(R.string.condicion_valor, item.condition.orEmpty().ifBlank { "-" })
                tvBodegaValue.text = context.getString(R.string.bodega_valor, item.warehouse.orEmpty().ifBlank { "-" })
                tvSedeValue.text = context.getString(R.string.sede_valor, headquarterLabelFromAny(item.headquarter).ifBlank { "-" })
                tvIncrementValue.text = context.getString(R.string.incremento_texto, formatMoney(item.increment ?: 0L))
                tvPaidSplit.text = context.getString(
                    R.string.pagado_y_no_pagado,
                    formatMoney(item.totalPaid ?: 0L), formatMoney(item.totalUnpaid ?: 0L)
                )

                val comment = item.comment.orEmpty().trim()
                tvComment.isVisible = comment.isNotBlank()
                tvComment.text = context.getString(R.string.comentario_valor, comment)

                accessoriesAdapter.submit(item.accessories)

                val photos = item.photos.orEmpty()
                layoutPhotos.isVisible = photos.isNotEmpty()
                thumbnailsAdapter.submitList(photos)
            }
        }
    }

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<Installation>() {
            override fun areItemsTheSame(oldItem: Installation, newItem: Installation): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Installation, newItem: Installation): Boolean =
                oldItem == newItem
        }

        private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    }
}
