package com.swipeclean.util

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build.VERSION.SDK_INT

enum class Access { NONE, PARTIAL, FULL }

/** Solo los permisos de lectura de medios que exige cada versión de Android. */
fun mediaPermissions(): Array<String> = when {
    SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
    SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
    else -> arrayOf(READ_EXTERNAL_STORAGE)
}

fun Context.mediaAccess(): Access {
    fun has(p: String) = checkSelfPermission(p) == PERMISSION_GRANTED
    return when {
        SDK_INT >= 33 && (has(READ_MEDIA_IMAGES) || has(READ_MEDIA_VIDEO)) -> Access.FULL
        SDK_INT >= 34 && has(READ_MEDIA_VISUAL_USER_SELECTED) -> Access.PARTIAL
        SDK_INT < 33 && has(READ_EXTERNAL_STORAGE) -> Access.FULL
        else -> Access.NONE
    }
}
