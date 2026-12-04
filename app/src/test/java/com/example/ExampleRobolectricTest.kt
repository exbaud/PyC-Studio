package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.AppLanguage
import com.example.i18n.LanguageRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `app name and localized strings resolve in French default and English`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val repo = LanguageRepository(base)

    val frContext = repo.createLocalizedContext(base, AppLanguage.FR)
    assertEquals("PyC Studio", frContext.getString(R.string.app_name))
    assertEquals("Réglages", frContext.getString(R.string.nav_settings))

    val enContext = repo.createLocalizedContext(base, AppLanguage.EN)
    assertEquals("PyC Studio", enContext.getString(R.string.app_name))
    assertEquals("Settings", enContext.getString(R.string.nav_settings))
  }
}
