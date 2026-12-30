package com.example.accessoriesmanager.photo

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.bumptech.glide.Glide
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val PICTURES_SUBFOLDER = "FacilityTracker"

/**
 * Guarda fotos de Cloudinary en Pictures/FacilityTracker con MediaStore, el índice que leen Google Fotos
 * y las demás galerías. Desde Android 10 no hace falta permiso para que una app agregue sus propias
 * imágenes (el minSdk de esta app ya es mayor).
 * https://developer.android.com/training/data-storage/shared/media
 */
@Singleton
class PhotoGallerySaver @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /** Guarda la foto original de [url] como [name] (sin extensión) y devuelve la carpeta donde quedó. */
    suspend fun save(url: String, name: String): String = withContext(Dispatchers.IO) {
        // downloadOnly() da el archivo original, sin recomprimir, y usa la caché si la foto ya se vio
        val target = Glide.with(context).downloadOnly().load(url).submit()
        try {
            copyToGallery(target.get(), name)
        } finally {
            Glide.with(context).clear(target)
        }
    }

    private fun copyToGallery(photo: File, name: String): String {
        val folder = "${Environment.DIRECTORY_PICTURES}/$PICTURES_SUBFOLDER"
        val mimeType = imageMimeType(photo)
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.$extension")
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            // Mientras esté pendiente ninguna otra app la ve: la galería nunca muestra una foto a medias
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo crear la foto en la galería")

        try {
            val output = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("No se pudo abrir la foto para escritura")
            output.use { out -> photo.inputStream().use { it.copyTo(out) } }

            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, published, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // que no quede un archivo vacío si falla a mitad
            throw e
        }
        return folder
    }

    /** Se lee del contenido: el archivo de la caché de Glide no tiene extensión. */
    private fun imageMimeType(photo: File): String {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.path, options)
        return options.outMimeType ?: "image/jpeg"
    }
}
