package com.example

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.storage.AppDatabase
import com.example.storage.SplashAssetsRepository
import com.example.theme.AppTheme
import com.example.theme.ThemeGenerator
import com.example.theme.ThemeRepository
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeGeneratorAndRepositoryTest {

  private lateinit var context: Context
  private lateinit var db: AppDatabase

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  private fun assertContrastAtLeast(fgArgb: Int, bgArgb: Int, label: String, minRatio: Double = 4.5) {
    val ratio = ColorUtils.calculateContrast(fgArgb, bgArgb)
    assertTrue(
      "Contrast for $label was $ratio (expected >= $minRatio)",
      ratio >= minRatio,
    )
  }

  private fun verifyThemeReadability(theme: AppTheme) {
    val bg = theme.background.toArgb()
    val surf = theme.surface.toArgb()

    // Background must always be dark
    assertTrue(
      "Background luminance ${ColorUtils.calculateLuminance(bg)} should be dark (< 0.12)",
      ColorUtils.calculateLuminance(bg) < 0.12,
    )

    listOf(
      "text" to theme.text.toArgb(),
      "textMuted" to theme.textMuted.toArgb(),
      "primary" to theme.primary.toArgb(),
      "accent" to theme.accent.toArgb(),
      "error" to theme.error.toArgb(),
      "syntax.keyword" to theme.syntax.keyword.toArgb(),
      "syntax.string" to theme.syntax.string.toArgb(),
      "syntax.number" to theme.syntax.number.toArgb(),
      "syntax.comment" to theme.syntax.comment.toArgb(),
      "syntax.function" to theme.syntax.function.toArgb(),
    ).forEach { (name, fg) ->
      assertContrastAtLeast(fg, bg, "$name vs background")
      assertContrastAtLeast(fg, surf, "$name vs surface")
    }
  }

  @Test
  fun `generated themes satisfy minimum contrast for vibrant and grayscale images`() = runTest {
    val catalog = SplashAssetsRepository(context).loadCatalog(context)
    val generator = ThemeGenerator(context)

    // Test colorful + dark + B&W manga images
    val testFiles = listOf("img_01.webp", "img_07.webp", "img_12.webp", "img_13.webp", "img_24.webp", "img_59.webp")
    val selected = catalog.themeEligibleImages.filter { it.fileName in testFiles }
    assertEquals(testFiles.size, selected.size)

    selected.forEach { asset ->
      val theme = generator.generateTheme(asset)
      verifyThemeReadability(theme)
    }
  }

  @Test
  fun `repository caches generated palettes in Room and selects random eligible theme on first launch`() =
    runTest {
      val catalog = SplashAssetsRepository(context).loadCatalog(context)
      val generator = ThemeGenerator(context)
      val dao = db.themeCacheDao()
      val repository = ThemeRepository(context, dao, generator)

      val initial = repository.ensureInitialTheme(catalog.themeEligibleImages, Random(123))
      assertTrue(catalog.themeEligibleImages.any { it.fileName == initial.id })
      verifyThemeReadability(initial)

      val cachedRow = dao.getById(initial.id)
      assertNotNull("Expected theme ${initial.id} to be cached in Room", cachedRow)

      // Apply another theme and confirm persistence
      val target = catalog.themeEligibleImages.last()
      val applied = repository.applyTheme(target)
      assertEquals(target.fileName, applied.id)
      assertNotNull(dao.getById(target.fileName))
    }
}
