package com.example.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.storage.CharacterAsset
import com.example.storage.ThemeCacheDao
import com.example.storage.ThemeCacheEntity
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.themeDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "pyc_studio_theme")

class ThemeRepository(
  private val context: Context,
  private val themeCacheDao: ThemeCacheDao,
  private val themeGenerator: ThemeGenerator,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val selectedThemeKey = stringPreferencesKey("selected_theme_id")
  private val memoryCache = ConcurrentHashMap<String, AppTheme>()

  val selectedThemeId: Flow<String?> =
    context.themeDataStore.data.map { prefs -> prefs[selectedThemeKey] }

  suspend fun getOrComputeTheme(asset: CharacterAsset): AppTheme =
    withContext(ioDispatcher) {
      memoryCache[asset.fileName]?.let { cached ->
        return@withContext cached.copy(
          characterName = asset.characterName,
          series = asset.series,
        )
      }

      val dbCached = themeCacheDao.getById(asset.fileName)
      if (dbCached != null) {
        val restored = dbCached.toAppTheme(asset)
        memoryCache[asset.fileName] = restored
        return@withContext restored
      }

      val generated = themeGenerator.generateTheme(asset)
      themeCacheDao.upsert(ThemeCacheEntity.fromAppTheme(generated))
      memoryCache[asset.fileName] = generated
      generated
    }

  suspend fun ensureInitialTheme(
    eligibleAssets: List<CharacterAsset>,
    random: Random = Random.Default,
  ): AppTheme {
    if (eligibleAssets.isEmpty()) return AppTheme.DefaultDark

    val savedId = selectedThemeId.first()
    val existing = savedId?.let { id -> eligibleAssets.firstOrNull { it.fileName == id } }
    val targetAsset = existing ?: eligibleAssets[random.nextInt(eligibleAssets.size)]

    if (existing == null) {
      context.themeDataStore.edit { prefs ->
        prefs[selectedThemeKey] = targetAsset.fileName
      }
    }
    return getOrComputeTheme(targetAsset)
  }

  suspend fun applyTheme(asset: CharacterAsset): AppTheme {
    val computed = getOrComputeTheme(asset)
    context.themeDataStore.edit { prefs ->
      prefs[selectedThemeKey] = asset.fileName
    }
    return computed
  }
}
