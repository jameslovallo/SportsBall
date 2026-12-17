package com.example.notifications

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class NotificationBitmapLoader(
  private val okHttpClient: OkHttpClient,
) {
  private val cache =
    object : LruCache<String, Bitmap>(24) {
      override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

  suspend fun loadTeamLogo(url: String?, maxSizePx: Int = 128): Bitmap? {
    if (url.isNullOrBlank()) return null
    cache.get(url)?.let { cached ->
      if (!cached.isRecycled) return cached
    }

    return withContext(Dispatchers.IO) {
      runCatching {
          val request = Request.Builder().url(url).build()
          okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val bytes = response.body?.bytes() ?: return@runCatching null
            val decoded = decodeSampledBitmap(bytes, maxSizePx, maxSizePx) ?: return@runCatching null
            val scaled = scaleDownIfNeeded(decoded, maxSizePx)
            if (scaled !== decoded) {
              decoded.recycle()
            }
            cache.put(url, scaled)
            scaled
          }
        }
        .getOrNull()
    }
  }

  private fun decodeSampledBitmap(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sampleSize = 1
    if (bounds.outHeight > reqHeight || bounds.outWidth > reqWidth) {
      val halfHeight = bounds.outHeight / 2
      val halfWidth = bounds.outWidth / 2
      while (halfHeight / sampleSize >= reqHeight && halfWidth / sampleSize >= reqWidth) {
        sampleSize *= 2
      }
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxSizePx: Int): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= maxSizePx && h <= maxSizePx) return bitmap
    val ratio = minOf(maxSizePx.toFloat() / w, maxSizePx.toFloat() / h)
    val targetW = (w * ratio).toInt().coerceAtLeast(1)
    val targetH = (h * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
  }
}
