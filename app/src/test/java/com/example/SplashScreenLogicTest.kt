package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.splash.SplashSessionPlan
import com.example.storage.AssetBitmapCache
import com.example.storage.CharacterAsset
import com.example.storage.SplashAssetsRepository
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SplashScreenLogicTest {

  @Test
  fun `session plan distributes all N images across 3 columns including img_60`() {
    val images =
      (1..60).map { i ->
        val file = "img_%02d.webp".format(i)
        CharacterAsset(
          fileName = file,
          assetPath = "splash/$file",
          index = i,
          characterName = "Char $i",
          series = "Series",
          sourceUrl = "",
          dimensions = "1000x1400 px",
          sizeKb = 120.0,
          isInterfacePreview = i == 60,
          hasManifestEntry = true,
        )
      }

    val plan = SplashSessionPlan.create(images, Random(42))
    assertNotNull(plan)
    plan!!

    assertEquals(3, plan.columns.size)
    assertEquals(60, plan.columns.sumOf { it.assets.size })
    assertTrue(plan.heroAsset in images)
  }

  @Test
  fun `session plan handles fewer than 3 images safely`() {
    val oneImage =
      listOf(
        CharacterAsset(
          fileName = "img_01.webp",
          assetPath = "splash/img_01.webp",
          index = 1,
          characterName = "Ash Ketchum",
          series = "Pokémon",
          sourceUrl = "",
          dimensions = "917x938 px",
          sizeKb = 289.35,
          isInterfacePreview = false,
          hasManifestEntry = true,
        ),
      )

    val plan = SplashSessionPlan.create(oneImage, Random(7))
    assertNotNull(plan)
    assertEquals(3, plan!!.columns.size)
    assertTrue(plan.columns.all { it.assets.isNotEmpty() })
  }

  @Test
  fun `bitmap cache decodes reduced thumbnails under 20MB LRU bound`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val catalog = SplashAssetsRepository(context).loadCatalog(context)
    val cache = AssetBitmapCache(context)

    val sample = catalog.allSplashImages.take(5)
    sample.forEach { asset ->
      val thumb = cache.getOrLoadThumbnail(asset.assetPath)
      assertNotNull("Expected thumbnail for ${asset.fileName}", thumb)
      assertTrue(
        "Thumbnail width ${thumb!!.width} should be <= 400px",
        thumb.width <= AssetBitmapCache.THUMBNAIL_TARGET_WIDTH_PX,
      )
    }

    assertTrue(cache.currentCacheBytes() > 0)
    assertTrue(cache.currentCacheBytes() <= AssetBitmapCache.CACHE_MAX_BYTES)
    cache.clear()
  }
}
