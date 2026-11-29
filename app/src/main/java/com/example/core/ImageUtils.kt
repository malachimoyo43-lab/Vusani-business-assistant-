package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ImageUtils {
    private const val MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L // 5 MB
    private const val MAX_DIMENSION_PX = 640
    private const val MAX_ENCODED_CHARS = 200_000
    private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/jpg")

    sealed interface ImageProcessResult {
        data class Success(val dataUri: String) : ImageProcessResult
        data class Error(val message: String) : ImageProcessResult
    }

    fun processImageUri(context: Context, uri: Uri): ImageProcessResult {
        return try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)?.lowercase()
            if (mimeType != null && mimeType !in ALLOWED_MIME_TYPES) {
                return ImageProcessResult.Error("Unsupported image format. Use JPEG, PNG, or WebP.")
            }

            // Validate original file size <= 5 MB
            val fileSize = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst() && sizeIdx >= 0) cursor.getLong(sizeIdx) else -1L
            } ?: -1L

            if (fileSize > MAX_FILE_SIZE_BYTES) {
                return ImageProcessResult.Error("Image exceeds the 5 MB maximum file size.")
            }

            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0L
                var read: Int
                while (input.read(chunk).also { read = it } != -1) {
                    total += read
                    if (total > MAX_FILE_SIZE_BYTES) {
                        return ImageProcessResult.Error("Image exceeds the 5 MB maximum file size.")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return ImageProcessResult.Error("Unable to open selected image.")

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return ImageProcessResult.Error("Selected file is not a valid image.")
            }

            val maxSide = max(boundsOptions.outWidth, boundsOptions.outHeight)
            var sampleSize = 1
            while (maxSide / sampleSize > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                ?: return ImageProcessResult.Error("Could not decode selected image.")

            val scale = minOf(
                1f,
                MAX_DIMENSION_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
            )
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it != decoded) decoded.recycle() }
            } else {
                decoded
            }

            var quality = 72
            var encodedString = ""
            while (quality >= 35) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                val candidate = "data:image/jpeg;base64,$b64"
                if (candidate.length <= MAX_ENCODED_CHARS) {
                    encodedString = candidate
                    break
                }
                quality -= 10
            }
            scaled.recycle()

            if (encodedString.isEmpty()) {
                ImageProcessResult.Error("Image is too complex to compress under upload limit.")
            } else {
                ImageProcessResult.Success(encodedString)
            }
        } catch (e: Exception) {
            ImageProcessResult.Error(e.localizedMessage ?: "Failed to process image.")
        }
    }

    fun decodeDataUri(dataUri: String): ImageBitmap? {
        return try {
            val base64Part = dataUri.substringAfter("base64,", dataUri)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}
