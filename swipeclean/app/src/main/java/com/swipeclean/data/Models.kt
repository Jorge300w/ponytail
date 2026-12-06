package com.swipeclean.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

/** Modo de revisión elegido en la barra superior. */
enum class Mode { IMAGES, VIDEOS, MIXED }

/** Referencia ligera a un archivo: lo único que se guarda en memoria para todo el mazo. */
data class MediaRef(val id: Long, val isVideo: Boolean)

/** Archivo ya resuelto en MediaStore (existe), listo para mostrar. */
data class MediaItem(val id: Long, val isVideo: Boolean, val size: Long)

/** URI de contenido apta para Coil, ExoPlayer y createTrashRequest. */
fun contentUri(id: Long, isVideo: Boolean): Uri = ContentUris.withAppendedId(
    if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
    id,
)

val MediaItem.uri: Uri get() = contentUri(id, isVideo)
