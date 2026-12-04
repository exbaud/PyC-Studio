package com.example.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.storage.AssetBitmapCache
import com.example.storage.CharacterAsset
import com.example.theme.LocalAppTheme
import kotlin.math.floor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private const val GRID_SCROLL_DURATION_MS = 2000f
private const val ZOOM_TRANSITION_DURATION_MS = 500f
private const val SLOTS_PER_COLUMN = 6

@Stable
private class SplashMotionController {
  var scrollDistancePx by mutableFloatStateOf(0f)
  var gridAlpha by mutableFloatStateOf(1f)
  var gridScale by mutableFloatStateOf(1f)
  var heroAlpha by mutableFloatStateOf(0f)
  var heroScale by mutableFloatStateOf(0.36f)
  var rootAlpha by mutableFloatStateOf(1f)
}

@Composable
fun AnimatedSplashScreen(
  splashImages: List<CharacterAsset>,
  bitmapCache: AssetBitmapCache,
  onSplashFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val splashDescription = stringResource(R.string.cd_splash_animation)

  val plan =
    remember(splashImages) {
      SplashSessionPlan.create(splashImages)
    }

  val motion = remember { SplashMotionController() }
  var tapRequested by remember { mutableStateOf(false) }
  var heroBitmap by remember(plan?.heroAsset?.assetPath) { mutableStateOf<ImageBitmap?>(null) }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .graphicsLayer { alpha = motion.rootAlpha }
        .background(theme.background)
        .semantics { contentDescription = splashDescription }
        .pointerInput(Unit) {
          detectTapGestures { tapRequested = true }
        }
        .testTag("splash_screen"),
  ) {
    val density = LocalDensity.current
    val screenWidthPx = with(density) { maxWidth.roundToPx() }

    val horizontalGap = 8.dp
    val verticalGap = 8.dp
    val tileHeightDp: Dp = (maxHeight - verticalGap * 4f) / 3.9f
    val tileHeightPx = with(density) { tileHeightDp.toPx() }
    val verticalGapPx = with(density) { verticalGap.toPx() }
    val stepPx = (tileHeightPx + verticalGapPx).coerceAtLeast(1f)
    val columnWidthDp = ((maxWidth - horizontalGap * 4f) / 3f).coerceAtLeast(48.dp)

    // Preload high-res hero image and first visible thumbnails in parallel on Dispatchers.IO
    LaunchedEffect(plan, screenWidthPx) {
      val currentPlan = plan ?: return@LaunchedEffect
      coroutineScope {
        val heroJob =
          async {
            heroBitmap =
              bitmapCache.loadHighResBitmap(
                assetPath = currentPlan.heroAsset.assetPath,
                targetWidthPx = screenWidthPx,
              )
          }
        val initialThumbPaths =
          currentPlan.columns
            .flatMap { col -> col.assets.take(SLOTS_PER_COLUMN) }
            .map { it.assetPath }
            .distinct()
        val thumbJobs =
          initialThumbPaths.map { path ->
            async { bitmapCache.getOrLoadThumbnail(path) }
          }
        heroJob.await()
        thumbJobs.awaitAll()
      }
    }

    // 60fps frame-driven animation loop using graphicsLayer-only updates (0 recompositions/frame)
    LaunchedEffect(plan, stepPx) {
      if (plan == null) return@LaunchedEffect

      val baseSpeedPxPerSec = stepPx * 1.45f
      var startNanos = -1L
      var lastNanos = -1L
      var zoomStartMs: Float? = null
      var completed = false

      while (!completed) {
        withFrameNanos { frameNanos ->
          if (startNanos < 0L) {
            startNanos = frameNanos
            lastNanos = frameNanos
          }
          val elapsedMs = (frameNanos - startNanos) / 1_000_000f
          val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          lastNanos = frameNanos

          motion.scrollDistancePx += baseSpeedPxPerSec * dtSec

          if (zoomStartMs == null && (tapRequested || elapsedMs >= GRID_SCROLL_DURATION_MS)) {
            zoomStartMs = elapsedMs
          }

          val activeZoomStart = zoomStartMs
          if (activeZoomStart != null) {
            val zRaw = ((elapsedMs - activeZoomStart) / ZOOM_TRANSITION_DURATION_MS).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(zRaw)

            if (zRaw <= 0.65f) {
              val appearPhase = (zRaw / 0.65f).coerceIn(0f, 1f)
              val appearEased = FastOutSlowInEasing.transform(appearPhase)
              motion.heroAlpha = appearEased
              motion.heroScale = 0.36f + (1.04f - 0.36f) * appearEased
              motion.gridAlpha = 1f - 0.85f * appearEased
              motion.gridScale = 1f - 0.06f * appearEased
              motion.rootAlpha = 1f
            } else {
              val fadePhase = ((zRaw - 0.65f) / 0.35f).coerceIn(0f, 1f)
              val fadeEased = FastOutSlowInEasing.transform(fadePhase)
              motion.heroAlpha = 1f
              motion.heroScale = 1.04f + (1.22f - 1.04f) * eased
              motion.gridAlpha = 0.15f * (1f - fadeEased)
              motion.gridScale = 0.94f
              motion.rootAlpha = 1f - fadeEased
            }

            if (zRaw >= 1f) {
              completed = true
            }
          }
        }
      }
      onSplashFinished()
    }

    if (plan != null) {
      // 3-column infinite scrolling grid
      Row(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalGap)
            .graphicsLayer {
              alpha = motion.gridAlpha
              scaleX = motion.gridScale
              scaleY = motion.gridScale
            },
      ) {
        plan.columns.forEachIndexed { colIndex, columnPlan ->
          SplashColumn(
            columnPlan = columnPlan,
            columnWidth = columnWidthDp,
            tileHeight = tileHeightDp,
            stepPx = stepPx,
            scrollDistanceProvider = { motion.scrollDistancePx },
            bitmapCache = bitmapCache,
            surfaceColor = theme.surface,
            modifier =
              Modifier
                .padding(horizontal = horizontalGap / 2f)
                .weight(1f)
                .fillMaxHeight()
                .testTag("splash_column_$colIndex"),
          )
        }
      }

      // Subtle vignette to keep center & edges cohesive on dark background
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    theme.background.copy(alpha = 0.55f),
                    Color.Transparent,
                    theme.background.copy(alpha = 0.65f),
                  ),
              ),
            ),
      )

      // Hero image zoom overlay (uses preloaded high-res bitmap, or cached thumbnail fallback on instant tap)
      val resolvedHeroBitmap =
        heroBitmap ?: bitmapCache.getCachedThumbnail(plan.heroAsset.assetPath)

      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .graphicsLayer {
              alpha = motion.heroAlpha
              scaleX = motion.heroScale
              scaleY = motion.heroScale
            },
        contentAlignment = Alignment.Center,
      ) {
        if (resolvedHeroBitmap != null) {
          Image(
            bitmap = resolvedHeroBitmap,
            contentDescription = stringResource(R.string.cd_splash_hero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      theme.background.copy(alpha = 0.25f),
                      Color.Transparent,
                      theme.background.copy(alpha = 0.72f),
                    ),
                ),
              ),
        )
        Surface(
          color = theme.surface.copy(alpha = 0.85f),
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
        ) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SplashColumn(
  columnPlan: SplashColumnPlan,
  columnWidth: Dp,
  tileHeight: Dp,
  stepPx: Float,
  scrollDistanceProvider: () -> Float,
  bitmapCache: AssetBitmapCache,
  surfaceColor: Color,
  modifier: Modifier = Modifier,
) {
  val directionSign = if (columnPlan.scrollUp) -1f else 1f
  val windowPx = SLOTS_PER_COLUMN * stepPx

  Box(modifier = modifier.clipToBounds()) {
    for (slotIndex in 0 until SLOTS_PER_COLUMN) {
      SplashTileSlot(
        slotIndex = slotIndex,
        assets = columnPlan.assets,
        columnWidth = columnWidth,
        tileHeight = tileHeight,
        stepPx = stepPx,
        windowPx = windowPx,
        directionSign = directionSign,
        speedMultiplier = columnPlan.speedMultiplier,
        scrollDistanceProvider = scrollDistanceProvider,
        bitmapCache = bitmapCache,
        surfaceColor = surfaceColor,
      )
    }
  }
}

@Composable
private fun SplashTileSlot(
  slotIndex: Int,
  assets: List<CharacterAsset>,
  columnWidth: Dp,
  tileHeight: Dp,
  stepPx: Float,
  windowPx: Float,
  directionSign: Float,
  speedMultiplier: Float,
  scrollDistanceProvider: () -> Float,
  bitmapCache: AssetBitmapCache,
  surfaceColor: Color,
) {
  val assetIndex by
    remember(slotIndex, assets.size, stepPx, directionSign, speedMultiplier) {
      derivedStateOf {
        val rawOffset =
          slotIndex * stepPx + directionSign * speedMultiplier * scrollDistanceProvider()
        val cycle = floor((rawOffset + stepPx) / windowPx).toInt()
        val virtualIdx = cycle * SLOTS_PER_COLUMN + slotIndex
        ((virtualIdx % assets.size) + assets.size) % assets.size
      }
    }

  val asset = assets[assetIndex]
  var bitmap by
    remember(asset.assetPath) {
      mutableStateOf(bitmapCache.getCachedThumbnail(asset.assetPath))
    }

  LaunchedEffect(asset.assetPath) {
    if (bitmap == null) {
      bitmap = bitmapCache.getOrLoadThumbnail(asset.assetPath)
    }
  }

  Box(
    modifier =
      Modifier
        .width(columnWidth)
        .height(tileHeight)
        .graphicsLayer {
          val rawOffset =
            slotIndex * stepPx + directionSign * speedMultiplier * scrollDistanceProvider()
          val cycle = floor((rawOffset + stepPx) / windowPx)
          translationY = rawOffset - cycle * windowPx
        }
        .clip(RoundedCornerShape(14.dp))
        .background(surfaceColor),
  ) {
    val currentBitmap = bitmap
    if (currentBitmap != null) {
      Image(
        bitmap = currentBitmap,
        contentDescription = asset.characterName,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}
