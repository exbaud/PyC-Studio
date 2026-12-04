package com.example.runner

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.runnerSettingsDataStore by preferencesDataStore(name = "runner_settings")

class RunnerPreferencesRepository(private val context: Context) {
  private val timeoutKey = intPreferencesKey("timeout_seconds")
  private val memoryLimitKey = intPreferencesKey("memory_limit_mb")

  val config: Flow<RunnerConfig> =
    context.runnerSettingsDataStore.data.map { prefs ->
      RunnerConfig(
        timeoutSeconds =
          (prefs[timeoutKey] ?: RunnerConfig.DEFAULT_TIMEOUT_SECONDS).coerceIn(5, 120),
        memoryLimitMb =
          (prefs[memoryLimitKey] ?: RunnerConfig.DEFAULT_MEMORY_LIMIT_MB).coerceIn(32, 512),
      )
    }

  suspend fun setTimeoutSeconds(seconds: Int) {
    context.runnerSettingsDataStore.edit { prefs ->
      prefs[timeoutKey] = seconds.coerceIn(5, 120)
    }
  }

  suspend fun setMemoryLimitMb(mb: Int) {
    context.runnerSettingsDataStore.edit { prefs ->
      prefs[memoryLimitKey] = mb.coerceIn(32, 512)
    }
  }
}
