package com.example.voice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IMAGE_DIMENSION = 1024
private const val JPEG_QUALITY = 80

data class PreparedVisionImage(
    val previewBitmap: Bitmap,
    val base64Jpeg: String
)

/**
 * Safely resizes and JPEG-compresses Bitmaps/Uris off the main thread for Gemini multimodal API calls.
 * Uses only ContentResolver / Photo Picker URIs — requires ZERO storage permissions.
 */
object ImageVisionHelper {

    suspend fun prepareBitmap(source: Bitmap): PreparedVisionImage = withContext(Dispatchers.IO) {
        val scaled = scaleDownIfNeeded(source, MAX_IMAGE_DIMENSION)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
        val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        PreparedVisionImage(previewBitmap = scaled, base64Jpeg = base64)
    }

    suspend fun prepareFromUri(context: Context, uri: Uri): PreparedVisionImage? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        // First decode bounds only so huge gallery photos never cause OOM.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return@withContext null

        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return@withContext null

        prepareBitmap(decoded)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim || w <= 0 || h <= 0) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (w * ratio).roundToInt().coerceAtLeast(1)
        val newH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
