package com.example.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class AppLanguage(val code: String) {
  FR("fr"),
  EN("en");

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: FR
  }
}

private val Context.languageDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "pyc_studio_i18n")

class LanguageRepository(private val context: Context) {
  private val languageKey = stringPreferencesKey("app_language")

  val currentLanguage: Flow<AppLanguage> =
    context.languageDataStore.data.map { prefs ->
      AppLanguage.fromCode(prefs[languageKey])
    }

  suspend fun setLanguage(language: AppLanguage) {
    context.languageDataStore.edit { prefs ->
      prefs[languageKey] = language.code
    }
  }

  fun createLocalizedContext(baseContext: Context, language: AppLanguage): Context {
    val locale = Locale(language.code)
    Locale.setDefault(locale)
    val config = Configuration(baseContext.resources.configuration)
    config.setLocale(locale)
    config.setLocales(LocaleList(locale))
    config.setLayoutDirection(locale)
    return baseContext.createConfigurationContext(config)
  }
}
