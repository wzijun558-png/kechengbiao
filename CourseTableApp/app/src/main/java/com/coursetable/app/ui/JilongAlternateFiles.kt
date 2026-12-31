package com.coursetable.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import com.coursetable.app.engine.JilongOutfit
import java.io.File

/** Device-local, non-backed-up images; stable outfit IDs preserve earlier imported files. */
object JilongAlternateFiles {
    private const val MAX_BYTES = 12 * 1024 * 1024
    private const val MAX_EDGE = 4096
    private fun folder(context: Context) = File(context.noBackupFilesDir, "wardrobe_variants")
    private fun asset(context: Context, outfit: JilongOutfit): File =
        File(folder(context), outfit.name + ".img")
    private fun legacy(context: Context, outfit: JilongOutfit): File =
        File(File(context.filesDir, "wardrobe_variants"), outfit.name + ".img")

    @Synchronized
    fun migrate(context: Context) {
        JilongOutfit.selectable().forEach { migratedFile(context, it) }
    }

    private fun migratedFile(context: Context, outfit: JilongOutfit): File {
        val destination = asset(context, outfit)
        val old = AtomicFile(legacy(context, outfit))
        // Let AtomicFile recover an interrupted legacy write before deciding whether it exists.
        if (destination.exists()) return destination
        try {
            old.openRead().use { input ->
                destination.parentFile?.mkdirs()
                val target = AtomicFile(destination)
                val stream = target.startWrite()
                try {
                    input.copyTo(stream)
                    target.finishWrite(stream)
                    // Delete only after the complete copy has been committed.
                    old.delete()
                } catch (error: Exception) {
                    target.failWrite(stream)
                    return old.baseFile
                }
            }
        } catch (_: Exception) {
            if (old.baseFile.exists()) return old.baseFile
        }
        return destination
    }

    @Synchronized
    fun hasImage(context: Context, outfit: JilongOutfit): Boolean =
        outfit in JilongOutfit.selectable() && migratedFile(context, outfit).isFile

    @Synchronized
    fun importImage(context: Context, outfit: JilongOutfit, uri: Uri): Boolean {
        if (outfit !in JilongOutfit.selectable()) return false
        val destination = asset(context, outfit)
        destination.parentFile?.mkdirs()
        val scratch = try { File.createTempFile("wardrobe-", ".tmp", folder(context)) } catch (_: Exception) { return false }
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
            val probe = decode(scratch) ?: return false
            probe.recycle()
            val atomic = AtomicFile(destination)
            val stream = atomic.startWrite()
            try {
                scratch.inputStream().use { it.copyTo(stream) }
                atomic.finishWrite(stream)
                AtomicFile(legacy(context, outfit)).delete()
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

    @Synchronized
    fun delete(context: Context, outfit: JilongOutfit): Boolean {
        if (outfit !in JilongOutfit.selectable()) return false
        AtomicFile(asset(context, outfit)).delete()
        AtomicFile(legacy(context, outfit)).delete()
        return !asset(context, outfit).exists() && !legacy(context, outfit).exists()
    }

    @Synchronized
    fun read(context: Context, outfit: JilongOutfit): Bitmap? {
        if (outfit !in JilongOutfit.selectable()) return null
        val file = migratedFile(context, outfit)
        return try {
            AtomicFile(file).openRead().close()
            decode(file)
        } catch (_: Exception) { null }
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth !in 1..MAX_EDGE || bounds.outHeight !in 1..MAX_EDGE ||
            bounds.outWidth.toLong() * bounds.outHeight > 12_000_000L ||
            bounds.outMimeType !in setOf("image/png", "image/jpeg", "image/webp")) return null
        // Bound memory even on small devices. Keep the original bytes intact on disk.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply {
            inSampleSize = sample
        }) ?: return null
        val orientation = runCatching { ExifInterface(file.path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
            .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f,1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f,-1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f,1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f,1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    // Keep the 00–30 export order stable even if the wardrobe UI is reordered.
    private val batchOrder = listOf(
        JilongOutfit.SCHOLAR,
        JilongOutfit.SWIMWEAR,
        JilongOutfit.PREPPY,
        JilongOutfit.GOWN,
        JilongOutfit.MAID,
        JilongOutfit.QIPAO,
        JilongOutfit.KIMONO,
        JilongOutfit.KNIGHT,
        JilongOutfit.WEDDING_WHITE,
        JilongOutfit.WEDDING_CHINESE,
        JilongOutfit.WEDDING_STAR,
        JilongOutfit.WEDDING_BLACK,
        JilongOutfit.MOON,
        JilongOutfit.SCARLET,
        JilongOutfit.IVORY_QIPAO,
        JilongOutfit.INK_QIPAO,
        JilongOutfit.MORNING,
        JilongOutfit.WINTER,
        JilongOutfit.OFFICE,
        JilongOutfit.VELVET,
        JilongOutfit.SAKURA,
        JilongOutfit.GODDESS,
        JilongOutfit.WITCH,
        JilongOutfit.STEAMPUNK,
        JilongOutfit.WILD,
        JilongOutfit.STARSHIP,
        JilongOutfit.SNOW,
        JilongOutfit.MERMAID,
        JilongOutfit.JAZZ,
        JilongOutfit.GARDEN,
        JilongOutfit.SCHOLAR_NEW
    )

    enum class BatchMode { FILL_EMPTY, REPLACE }

    fun importBatch(context: Context, uri: Uri, mode: BatchMode = BatchMode.FILL_EMPTY): Int {
        val root = folder(context)
        val staged = mutableMapOf<JilongOutfit, File>()
        var saved = 0
        try {
            root.mkdirs()
            val source = context.contentResolver.openInputStream(uri) ?: return -1
            java.util.zip.ZipInputStream(source.buffered()).use { zip ->
                var total = 0L
                var entries = 0
                val buffer = ByteArray(32768)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(++entries <= 64)
                    if (entry.isDirectory) {
                        require(zip.read() == -1)
                        continue
                    }
                    val name = entry.name.substringAfterLast('/')
                    require(name.matches(Regex("[0-9]{2}_.+[.](png|jpg|jpeg|webp)", RegexOption.IGNORE_CASE)))
                    // Numbered chibi sets are separate from the private banner slots.
                    require(!name.contains("Q版", ignoreCase = true) && !name.contains("chibi", ignoreCase = true))
                    val outfit = batchOrder[name.take(2).toInt()]
                    require(outfit !in staged && outfit in JilongOutfit.selectable())
                    val tmp = File.createTempFile("batch-", ".tmp", root)
                    staged[outfit] = tmp
                    tmp.outputStream().use { out ->
                        var bytes = 0
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            total += n
                            bytes += n
                            require(bytes <= MAX_BYTES && total <= 128L * 1024 * 1024)
                            out.write(buffer, 0, n)
                        }
                    }
                    val probe = decode(tmp) ?: return -1
                    probe.recycle()
                }
            }
            require(staged.size == batchOrder.size)
            synchronized(this) {
                for ((outfit, tmp) in staged) {
                    if (mode == BatchMode.FILL_EMPTY && hasImage(context, outfit)) continue
                    // Same directory: replace each file only after all 31 entries have decoded.
                    if (!tmp.renameTo(asset(context, outfit))) return -2
                    saved++
                    if (mode == BatchMode.REPLACE) AtomicFile(legacy(context, outfit)).delete()
                }
            }
            return saved
        } catch (_: Exception) {
            return if (saved == 0) -1 else -2
        } finally {
            staged.values.forEach { it.delete() }
        }
    }
}
