package com.melaik.badboda.core.common

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.security.MessageDigest

/**
 * Pictures taken from videos while the VLC engine plays them (Android can't make thumbnails of
 * WMV, RMVB, ProRes MOV…). One small JPEG per video, saved the first time it's watched.
 */
object VlcThumbs {
    private fun dir(context: Context) = File(context.filesDir, "vlc_thumbs").apply { mkdirs() }

    fun file(context: Context, key: String): File {
        val name = MessageDigest.getInstance("MD5").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir(context), "$name.jpg")
    }

    fun has(context: Context, key: String): Boolean = file(context, key).let { it.exists() && it.length() > 0 }

    fun save(context: Context, key: String, bitmap: Bitmap) {
        val target = file(context, key)
        val tmp = File(target.parentFile, target.name + ".tmp")
        runCatching {
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            tmp.renameTo(target)
        }
    }
}
