package com.coursetable.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import com.coursetable.app.engine.JilongOutfit
import java.io.File

/** 用户选取的静态图片保存在应用私有目录，以稳定衣装键区分；与课程数据无关。 */
object JilongAlternateFiles {
    private const val MAX_BYTES = 12 * 1024 * 1024
    private const val MAX_EDGE = 4096
    private fun asset(context: Context, outfit: JilongOutfit): File =
        File(File(context.filesDir, "wardrobe_variants"), outfit.name + ".img")

    fun importImage(context: Context, outfit: JilongOutfit, uri: Uri): Boolean {
        if (outfit !in JilongOutfit.selectable()) return false
        val destination = asset(context, outfit)
        destination.parentFile?.mkdirs()
        val scratch = try { File.createTempFile("wardrobe-", ".tmp", context.cacheDir) } catch (_: Exception) { return false }
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                scratch.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) return false
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return false
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(scratch.path, options)
            if (options.outWidth !in 1..MAX_EDGE || options.outHeight !in 1..MAX_EDGE ||
                options.outWidth.toLong() * options.outHeight > 12_000_000L ||
                options.outMimeType !in setOf("image/png","image/jpeg","image/webp")) return false
            val probe = BitmapFactory.decodeFile(scratch.path) ?: return false
            probe.recycle()
            val atomic = AtomicFile(destination)
            val stream = atomic.startWrite()
            try {
                scratch.inputStream().use { it.copyTo(stream) }
                atomic.finishWrite(stream)
            } catch (error: Exception) {
                atomic.failWrite(stream)
                return false
            }
            return true
        } catch (_: Exception) {
            return false
        } finally {
            scratch.delete()
        }
    }

    fun read(context: Context, outfit: JilongOutfit): Bitmap? {
        val file = asset(context, outfit)
        return try {
            AtomicFile(file).openRead().use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) { null }
    }
}
