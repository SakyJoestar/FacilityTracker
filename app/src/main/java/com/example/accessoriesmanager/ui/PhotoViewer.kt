package com.example.accessoriesmanager.ui

import android.app.Dialog
import android.net.Uri
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.viewpager2.widget.ViewPager2
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.adapter.PhotoFullscreenPagerAdapter
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator

/**
 * Visor de fotos a pantalla completa: se desliza entre [photos] y abre en [startPosition].
 *
 * Lo comparten el formulario (pasa [onDelete]) y la tarjeta de Instalaciones (pasa [onDownload]).
 * Cada botón solo se ve si se pasa su acción.
 */
fun Fragment.showPhotoViewer(
    photos: List<Uri>,
    startPosition: Int,
    onDelete: ((Uri) -> Unit)? = null,
    onDownload: ((position: Int) -> Unit)? = null
) {
    if (photos.isEmpty()) return

    val dialog = Dialog(requireContext(), R.style.Theme_PhotoFullscreenDialog)
    val view = layoutInflater.inflate(R.layout.dialog_photo_fullscreen, null)
    dialog.setContentView(view)
    dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    val vpFullscreen = view.findViewById<ViewPager2>(R.id.vpFullscreenPhotos)
    val tabFullscreenIndicator = view.findViewById<TabLayout>(R.id.tabFullscreenIndicator)
    val btnClose = view.findViewById<ImageButton>(R.id.btnCloseFullscreen)
    val btnDelete = view.findViewById<ImageButton>(R.id.btnDeleteFullscreen)
    val btnDownload = view.findViewById<ImageButton>(R.id.btnDownloadFullscreen)

    val fullscreenAdapter = PhotoFullscreenPagerAdapter(photos.toMutableList())
    vpFullscreen.adapter = fullscreenAdapter
    vpFullscreen.setCurrentItem(startPosition.coerceIn(0, photos.lastIndex), false)

    val mediator = TabLayoutMediator(tabFullscreenIndicator, vpFullscreen) { _, _ -> }
    mediator.attach()

    fun refreshDots() {
        for (i in 0 until tabFullscreenIndicator.tabCount) {
            tabFullscreenIndicator.getTabAt(i)?.setIcon(R.drawable.dot_indicator_unselected)
        }
        tabFullscreenIndicator.getTabAt(vpFullscreen.currentItem)
            ?.setIcon(R.drawable.dot_indicator_selected)
    }

    val tabListener = object : TabLayout.OnTabSelectedListener {
        override fun onTabSelected(tab: TabLayout.Tab) {
            tab.setIcon(R.drawable.dot_indicator_selected)
        }
        override fun onTabUnselected(tab: TabLayout.Tab) {
            tab.setIcon(R.drawable.dot_indicator_unselected)
        }
        override fun onTabReselected(tab: TabLayout.Tab) = Unit
    }
    tabFullscreenIndicator.addOnTabSelectedListener(tabListener)
    refreshDots()

    dialog.setOnDismissListener {
        tabFullscreenIndicator.removeOnTabSelectedListener(tabListener)
        mediator.detach()
    }

    btnClose.setOnClickListener { dialog.dismiss() }

    btnDownload.isVisible = onDownload != null
    btnDownload.setOnClickListener { onDownload?.invoke(vpFullscreen.currentItem) }

    btnDelete.isVisible = onDelete != null
    btnDelete.setOnClickListener {
        val position = vpFullscreen.currentItem
        val uri = fullscreenAdapter.removeAt(position) ?: return@setOnClickListener
        onDelete?.invoke(uri)

        if (fullscreenAdapter.itemCount == 0) {
            dialog.dismiss()
        } else {
            vpFullscreen.setCurrentItem(position.coerceAtMost(fullscreenAdapter.itemCount - 1), false)
            refreshDots()
        }
    }

    dialog.show()
}
