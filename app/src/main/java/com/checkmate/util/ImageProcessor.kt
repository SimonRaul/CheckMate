package com.checkmate.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Prepares a receipt photo (camera file or gallery content:// Uri) for upload and storage:
 * rotates it upright (ImageDecoder applies EXIF orientation), downscales so the longest
 * side is at most [MAX_DIMENSION] px, compresses to JPEG and saves it in app-private storage.
 * Smaller uploads = faster scans and less Gemini quota.
 */
@Singleton
class ImageProcessor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    class ProcessedImage(val file: File, val bytes: ByteArray)

    private val receiptsDir: File get() = File(context.filesDir, DIRECTORY).apply { mkdirs() }

    suspend fun process(uri: Uri): ProcessedImage = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // needed for compress()
            val width = info.size.width
            val height = info.size.height
            val scale = MAX_DIMENSION.toFloat() / max(width, height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            bitmap.recycle()
            out.toByteArray()
        }
        val file = File(receiptsDir, "receipt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
        file.writeBytes(bytes)
        ProcessedImage(file, bytes)
    }

    /** Where the camera writes the full-size capture before processing. */
    fun newCaptureFile(): File =
        File(File(context.cacheDir, "captures").apply { mkdirs() }, "capture_${System.currentTimeMillis()}.jpg")

    /** Removes a saved photo (e.g. when a draft is discarded). Only touches our own folder. */
    fun delete(path: String?) {
        val file = path?.let(::File) ?: return
        if (file.parentFile?.canonicalPath == receiptsDir.canonicalPath) file.delete()
    }

    companion object {
        const val MAX_DIMENSION = 1600
        const val JPEG_QUALITY = 85
        const val DIRECTORY = "receipts"
    }
}
