package com.example.firebase

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

data class OptimizedSelfiePayload(
  val analysisBitmap: Bitmap,
  val tryOnBitmap: Bitmap,
  val photoHash: String,
  val originalBytes: Int,
  val optimizedBytes: Int,
  val prepTimeMs: Long,
)

class InvalidSelfieException(message: String) : IllegalArgumentException(message)

object SalonAiImageOptimizer {
  const val MAX_INPUT_BYTES = 20 * 1024 * 1024 // 20 MB guard
  const val MAX_ANALYSIS_DIM = 512
  const val MAX_TRY_ON_DIM = 768
  const val JPEG_TRANSFER_QUALITY = 82

  fun loadAndOptimize(context: Context, uri: Uri): OptimizedSelfiePayload {
    val startMs = SystemClock.elapsedRealtime()
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
      readBoundedBytes(stream, MAX_INPUT_BYTES)
    } ?: throw InvalidSelfieException("Could not open the selected image. Please try another photo.")

    if (rawBytes.isEmpty()) {
      throw InvalidSelfieException("The selected photo file is empty.")
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw InvalidSelfieException("Unsupported or corrupted image file. Please select a clear JPEG, PNG, or WebP selfie.")
    }

    val targetDecodeMax = MAX_TRY_ON_DIM
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > targetDecodeMax * 2 || bounds.outHeight / sampleSize > targetDecodeMax * 2) {
      sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val rawBitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
      ?: throw InvalidSelfieException("Could not decode the selected photo. Please try another image.")

    val rotationDegrees = readExifRotation(rawBytes)
    val hash = sha256Hex(rawBytes)

    return optimizeBitmapPair(
      rawBitmap = rawBitmap,
      rotationDegrees = rotationDegrees,
      originalBytes = rawBytes.size,
      photoHashHint = hash,
      startedAtMs = startMs,
    )
  }

  fun optimizeBitmapPair(
    rawBitmap: Bitmap,
    rotationDegrees: Float = 0f,
    originalBytes: Int = 0,
    photoHashHint: String? = null,
    maxAnalysisDim: Int = MAX_ANALYSIS_DIM,
    maxTryOnDim: Int = MAX_TRY_ON_DIM,
    startedAtMs: Long = SystemClock.elapsedRealtime(),
  ): OptimizedSelfiePayload {
    if (rawBitmap.width <= 0 || rawBitmap.height <= 0) {
      throw InvalidSelfieException("Invalid image dimensions.")
    }

    val oriented = if (rotationDegrees != 0f) {
      val matrix = Matrix().apply { postRotate(rotationDegrees) }
      Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
    } else {
      rawBitmap
    }

    val tryOnBitmap = scaleDownIfNeeded(oriented, maxTryOnDim)
    val analysisBitmap = scaleDownIfNeeded(tryOnBitmap, maxAnalysisDim)

    val out = ByteArrayOutputStream()
    analysisBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_TRANSFER_QUALITY, out)
    val optimizedBytes = out.size()

    val effectiveHash = photoHashHint ?: sha256Hex(out.toByteArray())
    val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(1L)

    return OptimizedSelfiePayload(
      analysisBitmap = analysisBitmap,
      tryOnBitmap = tryOnBitmap,
      photoHash = effectiveHash,
      originalBytes = if (originalBytes > 0) originalBytes else tryOnBitmap.allocationByteCount,
      optimizedBytes = optimizedBytes,
      prepTimeMs = elapsedMs,
    )
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
    val currentMax = maxOf(bitmap.width, bitmap.height)
    if (currentMax <= maxDim) return bitmap
    val scale = maxDim.toFloat() / currentMax.toFloat()
    val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, w, h, true)
  }

  private fun readExifRotation(bytes: ByteArray): Float = runCatching {
    ByteArrayInputStream(bytes).use { stream ->
      val exif = ExifInterface(stream)
      when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
      }
    }
  }.getOrDefault(0f)

  private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArray(16 * 1024)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = stream.read(buffer)
      if (read <= 0) break
      total += read
      if (total > maxBytes) {
        throw InvalidSelfieException("Selected image exceeds the 20 MB limit. Please choose a smaller selfie.")
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }
}
