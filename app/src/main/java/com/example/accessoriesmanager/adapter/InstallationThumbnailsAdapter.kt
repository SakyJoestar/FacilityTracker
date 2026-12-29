package com.example.accessoriesmanager.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.ItemInstallationThumbnailBinding
import com.example.accessoriesmanager.ui.tintedIcon

/** Miniaturas de las fotos (enlaces de Cloudinary) dentro de la tarjeta abierta. */
class InstallationThumbnailsAdapter(
    private val onClick: (position: Int) -> Unit
) : ListAdapter<String, InstallationThumbnailsAdapter.VH>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemInstallationThumbnailBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

    inner class VH(
        private val binding: ItemInstallationThumbnailBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.ivThumbnail.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(position)
            }
        }

        fun bind(url: String) {
            val context = binding.root.context
            Glide.with(binding.ivThumbnail)
                .load(url)
                .centerCrop()
                // Sin conexión y sin copia en caché: nube tachada en vez de un cuadro vacío
                .error(context.tintedIcon(R.drawable.ic_cloud_off, R.color.text_secondary))
                .into(binding.ivThumbnail)
        }
    }

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(oldItem: String, newItem: String): Boolean = oldItem == newItem
            override fun areContentsTheSame(oldItem: String, newItem: String): Boolean = oldItem == newItem
        }
    }
}
