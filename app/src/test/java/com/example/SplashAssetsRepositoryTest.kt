package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.AppLanguage
import com.example.i18n.LanguageRepository
import com.example.storage.SplashAssetsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SplashAssetsRepositoryTest {

  @Test
  fun `loads all 59 splash images and manifest character names`() = runTest {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val frContext = LanguageRepository(base).createLocalizedContext(base, AppLanguage.FR)
    val repository = SplashAssetsRepository(base)
    val catalog = repository.loadCatalog(frContext)

    assertEquals(59, catalog.allSplashImages.size)
    assertEquals(59, catalog.themeEligibleImages.size)
    assertFalse(catalog.hasInterfacePreviewImage)
    assertEquals(23, catalog.distinctCharacterCount)
    assertEquals(0, catalog.missingManifestCount)
    assertEquals("Ash Ketchum", catalog.allSplashImages.first().characterName)
    assertEquals("Vegeta", catalog.allSplashImages.last().characterName)
  }

  @Test
  fun `excludes img_60 from themes while keeping in splash and falls back on missing row`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val langRepo = LanguageRepository(base)
    val frContext = langRepo.createLocalizedContext(base, AppLanguage.FR)
    val enContext = langRepo.createLocalizedContext(base, AppLanguage.EN)

    val manifest =
      SplashAssetsRepository.parseManifestCsv(
        """
        fichier,personnage,série,URL source,dimensions,poids en Ko
        img_01.webp,Ash Ketchum,Pokémon,https://example.com,917x938 px,289.35
        """.trimIndent(),
      )

    val catalogFr =
      SplashAssetsRepository.buildCatalog(
        webpFiles = listOf("img_01.webp", "img_02.webp", "img_60.webp"),
        manifestByFile = manifest,
        fallbackNameProvider = { idx -> frContext.getString(R.string.theme_fallback_name, idx) },
        previewLabel = frContext.getString(R.string.interface_preview_label),
        unknownSeriesLabel = frContext.getString(R.string.unknown_series),
      )

    assertEquals(3, catalogFr.allSplashImages.size)
    assertEquals(2, catalogFr.themeEligibleImages.size)
    assertTrue(catalogFr.hasInterfacePreviewImage)
    assertEquals("Thème 02", catalogFr.allSplashImages[1].characterName)
    assertFalse(catalogFr.allSplashImages[2].includeInThemes)

    val catalogEn =
      SplashAssetsRepository.buildCatalog(
        webpFiles = listOf("img_02.webp"),
        manifestByFile = manifest,
        fallbackNameProvider = { idx -> enContext.getString(R.string.theme_fallback_name, idx) },
        previewLabel = enContext.getString(R.string.interface_preview_label),
        unknownSeriesLabel = enContext.getString(R.string.unknown_series),
      )
    assertEquals("Theme 02", catalogEn.allSplashImages.first().characterName)
  }
}
