package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val TAG = "ImageStorageHelper"
private const val THUMB_DIR = "scan_thumbs"

object ImageStorageHelper {

    fun scaleDown(bitmap: Bitmap, maxDimension: Int = 1024): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun rotateBitmap(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun imageProxyToBitmap(image: ImageProxy, maxDimension: Int = 1024): Bitmap? {
        return try {
            val raw = image.toBitmap()
            val rotated = rotateBitmap(raw, image.imageInfo.rotationDegrees)
            if (rotated !== raw) raw.recycle()
            val scaled = scaleDown(rotated, maxDimension)
            if (scaled !== rotated) rotated.recycle()
            scaled
        } catch (e: Exception) {
            Log.e(TAG, "Failed to convert ImageProxy to Bitmap", e)
            null
        }
    }

    suspend fun loadBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val largest = max(info.size.width, info.size.height)
                    if (largest > maxDimension) {
                        val ratio = maxDimension.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).toInt().coerceAtLeast(1),
                            (info.size.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                var sampleSize = 1
                while (max(boundsOpts.outWidth, boundsOpts.outHeight) / sampleSize > maxDimension * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: return@withContext null
                scaleDown(decoded, maxDimension)
            }
            scaleDown(bitmap, maxDimension)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load gallery image from Uri", e)
            null
        }
    }

    suspend fun saveThumbnail(
        context: Context,
        scanId: String,
        bitmap: Bitmap
    ): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, THUMB_DIR).apply { if (!exists()) mkdirs() }
            val outFile = File(dir, "$scanId.jpg")
            val thumb = scaleDown(bitmap, 720)
            val stream = ByteArrayOutputStream()
            thumb.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            FileOutputStream(outFile).use { it.write(stream.toByteArray()) }
            outFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save scan thumbnail", e)
            null
        }
    }
}
