package com.checkmate.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ImageProcessorTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val processor = ImageProcessor(context)

    private fun writeJpeg(width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }
        return File(context.cacheDir, "test_${width}x$height.jpg").apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }
    }

    private fun bounds(bytes: ByteArray) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, this)
    }

    @Test
    fun largePhotoIsDownscaledAndSaved() = runTest {
        val result = processor.process(Uri.fromFile(writeJpeg(4000, 3000)))
        val opts = bounds(result.bytes)
        assertEquals(1600, opts.outWidth)
        assertEquals(1200, opts.outHeight)
        assertTrue(result.file.exists())
        assertEquals(ImageProcessor.DIRECTORY, result.file.parentFile!!.name)
        assertTrue(result.file.readBytes().contentEquals(result.bytes))
        processor.delete(result.file.path)
        assertFalse(result.file.exists())
    }

    @Test
    fun smallPhotoKeepsItsSize() = runTest {
        val result = processor.process(Uri.fromFile(writeJpeg(800, 1200)))
        val opts = bounds(result.bytes)
        assertEquals(800, opts.outWidth)
        assertEquals(1200, opts.outHeight)
        processor.delete(result.file.path)
    }

    @Test
    fun deleteIgnoresFilesOutsideReceiptsFolder() {
        val outside = writeJpeg(10, 10)
        processor.delete(outside.path)
        assertTrue(outside.exists())
        outside.delete()
    }
}
