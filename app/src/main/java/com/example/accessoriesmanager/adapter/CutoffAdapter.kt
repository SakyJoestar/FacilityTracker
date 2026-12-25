package com.example.accessoriesmanager.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.ItemCutoffBinding
import com.example.accessoriesmanager.model.CutoffStatus
import com.example.accessoriesmanager.viewmodel.CutoffsViewModel
import java.time.format.DateTimeFormatter

class CutoffAdapter(
    private val onEdit: (CutoffsViewModel.Row) -> Unit,
    private val onDelete: (CutoffsViewModel.Row) -> Unit
) : ListAdapter<CutoffsViewModel.Row, CutoffAdapter.VH>(Diff) {

    inner class VH(private val binding: ItemCutoffBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: CutoffsViewModel.Row) = with(binding) {
            tvCutoffRange.text = "${row.cutoff.from.format(fmt)} - ${row.cutoff.to.format(fmt)}"

            // Solo se etiquetan el vigente y los próximos; los pasados no llevan etiqueta
            val (label, bg, fg) = when (row.status) {
                CutoffStatus.CURRENT -> Triple(R.string.vigente, R.color.status_paid_bg, R.color.status_paid_text)
                CutoffStatus.UPCOMING -> Triple(R.string.proximo, R.color.status_info_bg, R.color.status_info_text)
                CutoffStatus.PAST -> Triple(null, 0, 0)
            }
            tvCutoffStatus.isVisible = label != null
            if (label != null) {
                tvCutoffStatus.setText(label)
                tvCutoffStatus.background.mutate().setTint(ContextCompat.getColor(root.context, bg))
                tvCutoffStatus.setTextColor(ContextCompat.getColor(root.context, fg))
            }

            tvCutoffOverlap.isVisible = row.overlaps

            btnEditCutoff.setOnClickListener { onEdit(row) }
            btnDeleteCutoff.setOnClickListener { onDelete(row) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemCutoffBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    private companion object {
        val fmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        val Diff = object : DiffUtil.ItemCallback<CutoffsViewModel.Row>() {
            override fun areItemsTheSame(a: CutoffsViewModel.Row, b: CutoffsViewModel.Row) = a.cutoff.id == b.cutoff.id
            override fun areContentsTheSame(a: CutoffsViewModel.Row, b: CutoffsViewModel.Row) = a == b
        }
    }
}
