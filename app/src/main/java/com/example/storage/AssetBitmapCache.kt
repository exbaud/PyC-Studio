package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bounded ~20 MB in-memory LRU cache for downsampled (~400 px wide) WebP thumbnails,
 * plus on-demand high-resolution decoding for the splash hero zoom.
 */
class AssetBitmapCache(
  private val appContext: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  companion object {
    const val THUMBNAIL_TARGET_WIDTH_PX = 400
    const val CACHE_MAX_BYTES = 20 * 1024 * 1024 // 20 MB

    fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, reqWidth: Int): Int {
      var inSampleSize = 1
      if (srcWidth > reqWidth) {
        val halfWidth = srcWidth / 2
        while (halfWidth / inSampleSize >= reqWidth) {
          inSampleSize *= 2
        }
      }
      return inSampleSize.coerceAtLeast(1)
    }
  }

  private val lruCache =
    object : LruCache<String, Bitmap>(CACHE_MAX_BYTES) {
      override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

  private val inFlightThumbnails = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

  fun getCachedThumbnail(assetPath: String): ImageBitmap? =
    lruCache.get(assetPath)?.takeIf { !it.isRecycled }?.asImageBitmap()

  suspend fun getOrLoadThumbnail(
    assetPath: String,
    targetWidthPx: Int = THUMBNAIL_TARGET_WIDTH_PX,
  ): ImageBitmap? {
    getCachedThumbnail(assetPath)?.let { return it }

    val existing = inFlightThumbnails[assetPath]
    if (existing != null) {
      return existing.await()
    }

    val deferred = CompletableDeferred<ImageBitmap?>()
    val raced = inFlightThumbnails.putIfAbsent(assetPath, deferred)
    if (raced != null) {
      return raced.await()
    }

    return try {
      val decoded =
        withContext(ioDispatcher) {
          decodeSampledBitmap(
            assetPath = assetPath,
            targetWidthPx = targetWidthPx,
            lowRamConfig = true,
          )
        }
      if (decoded != null) {
        lruCache.put(assetPath, decoded)
      }
      val imageBitmap = decoded?.asImageBitmap()
      deferred.complete(imageBitmap)
      imageBitmap
    } catch (t: Throwable) {
      deferred.complete(null)
      null
    } finally {
      inFlightThumbnails.remove(assetPath, deferred)
    }
  }

  suspend fun loadHighResBitmap(
    assetPath: String,
    targetWidthPx: Int,
  ): ImageBitmap? =
    withContext(ioDispatcher) {
      decodeSampledBitmap(
        assetPath = assetPath,
        targetWidthPx = targetWidthPx.coerceIn(480, 1440),
        lowRamConfig = false,
      )?.asImageBitmap()
    }

  fun currentCacheBytes(): Int = lruCache.size()

  fun clear() {
    lruCache.evictAll()
  }

  private fun decodeSampledBitmap(
    assetPath: String,
    targetWidthPx: Int,
    lowRamConfig: Boolean,
  ): Bitmap? {
    val assets = appContext.assets
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching {
        val source = ImageDecoder.createSource(assets, assetPath)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          val srcW = info.size.width.coerceAtLeast(1)
          val srcH = info.size.height.coerceAtLeast(1)
          val clampedW = targetWidthPx.coerceAtMost(srcW)
          val targetH = ((srcH.toLong() * clampedW) / srcW).toInt().coerceAtLeast(1)
          decoder.setTargetSize(clampedW, targetH)
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          decoder.memorySizePolicy =
            if (lowRamConfig) ImageDecoder.MEMORY_POLICY_LOW_RAM
            else ImageDecoder.MEMORY_POLICY_DEFAULT
        }
      }.getOrNull()
    } else {
      runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        assets.open(assetPath).use { stream ->
          BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val srcW = boundsOpts.outWidth.coerceAtLeast(1)
        val srcH = boundsOpts.outHeight.coerceAtLeast(1)
        val sampleSize = calculateInSampleSize(srcW, srcH, targetWidthPx)

        val decodeOpts =
          BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig =
              if (lowRamConfig) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            inMutable = false
          }
        val raw =
          assets.open(assetPath).use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
          } ?: return@runCatching null

        if (raw.width > targetWidthPx * 1.35f) {
          val targetH = ((raw.height.toLong() * targetWidthPx) / raw.width).toInt().coerceAtLeast(1)
          val scaled = Bitmap.createScaledBitmap(raw, targetWidthPx, targetH, true)
          if (scaled !== raw) {
            raw.recycle()
          }
          scaled
        } else {
          raw
        }
      }.getOrNull()
    }
  }
}
