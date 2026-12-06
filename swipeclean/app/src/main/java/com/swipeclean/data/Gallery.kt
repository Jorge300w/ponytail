package com.swipeclean.data

import android.content.ContentResolver
import android.os.Bundle
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Acceso a la galería. Es una interfaz para poder probar el ViewModel sin Android. */
interface Gallery {
    /** Todos los archivos del modo, solo ID y tipo (barato aunque haya decenas de miles). */
    suspend fun refs(mode: Mode): List<MediaRef>

    /** Metadatos de un archivo, o null si ya no existe (borrado desde otra app, etc.). */
    suspend fun resolve(ref: MediaRef): MediaItem?
}

class MediaStoreGallery(private val resolver: ContentResolver) : Gallery {

    private val filesUri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val image = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
    private val video = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO

    override suspend fun refs(mode: Mode): List<MediaRef> = withContext(Dispatchers.IO) {
        val types = when (mode) {
            Mode.IMAGES -> "$image"
            Mode.VIDEOS -> "$video"
            Mode.MIXED -> "$image,$video"
        }
        val projection = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.MEDIA_TYPE)
        // Los archivos ya en la papelera o pendientes de escritura quedan fuera por defecto.
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN ($types)",
            )
        }
        val out = ArrayList<MediaRef>()
        resolver.query(filesUri, projection, args, null)?.use { c ->
            while (c.moveToNext()) out += MediaRef(c.getLong(0), c.getInt(1) == video)
        }
        out
    }

    override suspend fun resolve(ref: MediaRef): MediaItem? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(
                contentUri(ref.id, ref.isVideo),
                arrayOf(MediaStore.MediaColumns.SIZE),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) MediaItem(ref.id, ref.isVideo, c.getLong(0)) else null }
        }.getOrNull() // SecurityException si se revocó el acceso a ese archivo: lo tratamos como inexistente.
    }
}
