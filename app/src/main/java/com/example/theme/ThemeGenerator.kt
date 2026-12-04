package com.example.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.example.storage.CharacterAsset
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates dark, accessible (>= 4.5:1 WCAG contrast) AppTheme instances
 * on-demand from a reduced (~100 px) bitmap via androidx.palette.graphics.Palette.
 */
class ThemeGenerator(
  private val appContext: Context,
  private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
  companion object {
    const val PALETTE_TARGET_SIZE_PX = 100
    const val MIN_CONTRAST_RATIO = 4.5
  }

  suspend fun generateTheme(asset: CharacterAsset): AppTheme =
    withContext(computeDispatcher) {
      val bitmap = decodeReducedBitmap(asset.assetPath)
      try {
        if (bitmap == null) {
          return@withContext AppTheme.DefaultDark.copy(
            id = asset.fileName,
            assetPath = asset.assetPath,
            characterName = asset.characterName,
            series = asset.series,
          )
        }
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        generateFromPalette(palette = palette, asset = asset)
      } finally {
        bitmap?.recycle()
      }
    }

  @VisibleForTesting
  fun generateFromPalette(palette: Palette, asset: CharacterAsset): AppTheme {
    val allSwatches = palette.swatches.sortedByDescending { it.population }
    val dominantArgb =
      palette.dominantSwatch?.rgb
        ?: allSwatches.firstOrNull()?.rgb
        ?: 0xFF1E293B.toInt()

    val dominantHsl = FloatArray(3)
    ColorUtils.colorToHSL(dominantArgb, dominantHsl)

    val vibrantCandidate =
      palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: palette.darkVibrantSwatch?.rgb
        ?: allSwatches.maxByOrNull { it.hsl[1] * 2f + it.population / 1000f }?.rgb

    val mutedCandidate =
      palette.mutedSwatch?.rgb
        ?: palette.lightMutedSwatch?.rgb
        ?: palette.darkMutedSwatch?.rgb
        ?: allSwatches.getOrNull(1)?.rgb

    // Check if image is nearly monochrome/grayscale or very dark
    val maxSaturation = allSwatches.maxOfOrNull { it.hsl[1] } ?: dominantHsl[1]
    val isLowChroma = maxSaturation < 0.16f
    val fallbackHue = ((abs(asset.fileName.hashCode()) % 12) * 30f + 195f) % 360f

    val baseHue =
      if (isLowChroma) {
        fallbackHue
      } else {
        val candidateHsl = FloatArray(3)
        ColorUtils.colorToHSL(vibrantCandidate ?: dominantArgb, candidateHsl)
        if (candidateHsl[1] >= 0.14f) candidateHsl[0] else dominantHsl[0]
      }

    // 1. Background & Surfaces: always deep dark derived from dominant hue
    val bgHue = if (dominantHsl[1] >= 0.10f) dominantHsl[0] else baseHue
    val bgSat = if (isLowChroma) 0.22f else dominantHsl[1].coerceIn(0.16f, 0.40f)
    val backgroundArgb = ColorUtils.HSLToColor(floatArrayOf(bgHue, bgSat, 0.075f))
    val surfaceArgb = ColorUtils.HSLToColor(floatArrayOf(bgHue, (bgSat * 0.92f).coerceIn(0.14f, 0.36f), 0.12f))
    val surfaceVariantArgb =
      ColorUtils.HSLToColor(floatArrayOf(bgHue, (bgSat * 0.85f).coerceIn(0.12f, 0.32f), 0.175f))

    // 2. Primary: vibrant character color, boosted saturation if low-chroma
    val rawPrimaryHsl = FloatArray(3)
    ColorUtils.colorToHSL(vibrantCandidate ?: dominantArgb, rawPrimaryHsl)
    val primaryHue = if (isLowChroma) baseHue else rawPrimaryHsl[0]
    val primarySat =
      if (isLowChroma) 0.72f else rawPrimaryHsl[1].coerceIn(0.55f, 0.92f)
    val primaryArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(primaryHue, primarySat, 0.66f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )

    // 3. Accent: distinct complementary/triadic color from secondary swatch or hue offset
    val rawAccentHsl = FloatArray(3)
    if (mutedCandidate != null) {
      ColorUtils.colorToHSL(mutedCandidate, rawAccentHsl)
    } else {
      rawAccentHsl[0] = (primaryHue + 145f) % 360f
      rawAccentHsl[1] = 0.75f
      rawAccentHsl[2] = 0.68f
    }
    val hueDiff = hueDistance(primaryHue, rawAccentHsl[0])
    val accentHue =
      if (isLowChroma || hueDiff < 38f || rawAccentHsl[1] < 0.22f) {
        (primaryHue + 140f) % 360f
      } else {
        rawAccentHsl[0]
      }
    val accentSat =
      if (isLowChroma) 0.78f else rawAccentHsl[1].coerceIn(0.58f, 0.92f)
    val accentArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(accentHue, accentSat, 0.68f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )

    // 4. Text & Muted Text: crisp light tint harmonized with theme hue
    val textArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(bgHue, 0.14f, 0.94f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
        minContrast = 7.0,
      )
    val textMutedArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(bgHue, 0.16f, 0.70f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
        minContrast = MIN_CONTRAST_RATIO,
      )

    // 5. Contrast-verified error red
    val errorArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(4f, 0.88f, 0.66f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )

    // 6. Five distinct syntax colors derived from theme hues, all >= 4.5:1 on bg & surface
    val keywordArgb = primaryArgb
    val functionArgb =
      ensureContrastAgainstSurfaces(
        initialArgb =
          ColorUtils.HSLToColor(
            floatArrayOf((primaryHue + 42f) % 360f, if (isLowChroma) 0.76f else 0.78f, 0.70f),
          ),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )
    val stringArgb =
      ensureContrastAgainstSurfaces(
        initialArgb =
          ColorUtils.HSLToColor(
            floatArrayOf(blendTowardHue((primaryHue + 110f) % 360f, 138f, 0.45f), 0.70f, 0.66f),
          ),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )
    val numberArgb = accentArgb
    val commentArgb =
      ensureContrastAgainstSurfaces(
        initialArgb = ColorUtils.HSLToColor(floatArrayOf(bgHue, 0.18f, 0.60f)),
        backgroundArgb = backgroundArgb,
        surfaceArgb = surfaceArgb,
      )

    return AppTheme(
      id = asset.fileName,
      assetPath = asset.assetPath,
      characterName = asset.characterName,
      series = asset.series,
      background = Color(backgroundArgb),
      surface = Color(surfaceArgb),
      surfaceVariant = Color(surfaceVariantArgb),
      primary = Color(primaryArgb),
      accent = Color(accentArgb),
      text = Color(textArgb),
      textMuted = Color(textMutedArgb),
      error = Color(errorArgb),
      syntax =
        SyntaxColors(
          keyword = Color(keywordArgb),
          string = Color(stringArgb),
          number = Color(numberArgb),
          comment = Color(commentArgb),
          function = Color(functionArgb),
        ),
    )
  }

  private fun ensureContrastAgainstSurfaces(
    initialArgb: Int,
    backgroundArgb: Int,
    surfaceArgb: Int,
    minContrast: Double = MIN_CONTRAST_RATIO,
  ): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(initialArgb, hsl)

    var candidate = initialArgb
    var step = 0
    while (
      step < 40 &&
        (ColorUtils.calculateContrast(candidate, backgroundArgb) < minContrast ||
          ColorUtils.calculateContrast(candidate, surfaceArgb) < minContrast)
    ) {
      hsl[2] = (hsl[2] + 0.025f).coerceAtMost(0.98f)
      if (hsl[2] > 0.90f) {
        hsl[1] = (hsl[1] * 0.92f)
      }
      candidate = ColorUtils.HSLToColor(hsl)
      if (hsl[2] >= 0.98f) break
      step++
    }

    // Final safety blend toward white if saturated hue still needs luminance boost
    var blend = 0.05f
    while (
      blend <= 1.0f &&
        (ColorUtils.calculateContrast(candidate, backgroundArgb) < minContrast ||
          ColorUtils.calculateContrast(candidate, surfaceArgb) < minContrast)
    ) {
      candidate = ColorUtils.blendARGB(candidate, 0xFFFFFFFF.toInt(), blend)
      blend += 0.10f
    }
    return candidate
  }

  private fun hueDistance(h1: Float, h2: Float): Float {
    val diff = abs(h1 - h2) % 360f
    return if (diff > 180f) 360f - diff else diff
  }

  private fun blendTowardHue(sourceHue: Float, targetHue: Float, factor: Float): Float {
    var diff = targetHue - sourceHue
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return ((sourceHue + diff * factor) + 360f) % 360f
  }

  private fun decodeReducedBitmap(assetPath: String): Bitmap? {
    val assets = appContext.assets
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching {
        val source = ImageDecoder.createSource(assets, assetPath)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          val srcW = info.size.width.coerceAtLeast(1)
          val srcH = info.size.height.coerceAtLeast(1)
          val targetW = PALETTE_TARGET_SIZE_PX.coerceAtMost(srcW)
          val targetH = ((srcH.toLong() * targetW) / srcW).toInt().coerceAtLeast(1)
          decoder.setTargetSize(targetW, targetH)
          // Palette requires pixel access via getPixels() -> software bitmap
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
      }.getOrNull()
    } else {
      runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, bounds) }
        val srcW = bounds.outWidth.coerceAtLeast(1)
        var sample = 1
        while (srcW / (sample * 2) >= PALETTE_TARGET_SIZE_PX) {
          sample *= 2
        }
        val opts =
          BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
          }
        assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, opts) }
      }.getOrNull()
    }
  }
}
