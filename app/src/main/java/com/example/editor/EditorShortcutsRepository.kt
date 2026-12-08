package com.example.editor

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.shortcutsDataStore: DataStore<Preferences> by preferencesDataStore(name = "editor_shortcuts_prefs")

@Serializable
data class EditorShortcut(
  val id: String,
  val label: String,
  val insertText: String,
  val isCustom: Boolean = false,
)

class EditorShortcutsRepository(private val appContext: Context) {

  private val json = Json { ignoreUnknownKeys = true }

  val shortcuts: Flow<List<EditorShortcut>> =
    appContext.shortcutsDataStore.data.map { prefs ->
      val raw = prefs[SHORTCUTS_KEY]
      if (raw.isNullOrBlank()) {
        DEFAULT_SHORTCUTS
      } else {
        runCatching { json.decodeFromString<List<EditorShortcut>>(raw) }
          .getOrDefault(DEFAULT_SHORTCUTS)
          .ifEmpty { DEFAULT_SHORTCUTS }
      }
    }

  suspend fun addShortcut(label: String, insertText: String): Boolean {
    if (insertText.isEmpty() || insertText.isBlank() && !insertText.contains(' ')) return false
    val normalizedInsert = insertText
    val cleanLabel = label.trim().ifEmpty { normalizedInsert.trim().ifEmpty { normalizedInsert } }

    var added = false
    appContext.shortcutsDataStore.edit { prefs ->
      val current = readListFromPrefs(prefs).toMutableList()
      if (current.none { it.insertText == normalizedInsert }) {
        current.add(
          EditorShortcut(
            id = "custom_${UUID.randomUUID()}",
            label = cleanLabel,
            insertText = normalizedInsert,
            isCustom = true,
          ),
        )
        prefs[SHORTCUTS_KEY] = json.encodeToString(current)
        added = true
      }
    }
    return added
  }

  suspend fun removeShortcut(id: String) {
    appContext.shortcutsDataStore.edit { prefs ->
      val current = readListFromPrefs(prefs).toMutableList()
      if (current.size <= 1) return@edit
      current.removeAll { it.id == id }
      prefs[SHORTCUTS_KEY] = json.encodeToString(current)
    }
  }

  suspend fun moveShortcut(id: String, delta: Int) {
    appContext.shortcutsDataStore.edit { prefs ->
      val current = readListFromPrefs(prefs).toMutableList()
      val index = current.indexOfFirst { it.id == id }
      val target = index + delta
      if (index != -1 && target in current.indices) {
        val item = current.removeAt(index)
        current.add(target, item)
        prefs[SHORTCUTS_KEY] = json.encodeToString(current)
      }
    }
  }

  suspend fun resetToDefaults() {
    appContext.shortcutsDataStore.edit { prefs ->
      prefs[SHORTCUTS_KEY] = json.encodeToString(DEFAULT_SHORTCUTS)
    }
  }

  private fun readListFromPrefs(prefs: Preferences): List<EditorShortcut> {
    val raw = prefs[SHORTCUTS_KEY]
    return if (raw.isNullOrBlank()) {
      DEFAULT_SHORTCUTS
    } else {
      runCatching { json.decodeFromString<List<EditorShortcut>>(raw) }
        .getOrDefault(DEFAULT_SHORTCUTS)
        .ifEmpty { DEFAULT_SHORTCUTS }
    }
  }

  companion object {
    private val SHORTCUTS_KEY = stringPreferencesKey("editor_shortcuts_json")

    val DEFAULT_SHORTCUTS: List<EditorShortcut> =
      listOf("tab", ";", "{", "}", "[", "]", "(", ")", "\"", "'", "#", "*", "&").map { symbol ->
        EditorShortcut(
          id = "default_$symbol",
          label = symbol,
          insertText = symbol,
          isCustom = false,
        )
      }

    val EXTRA_PRESETS: List<Pair<String, String>> =
      listOf(
        ":" to ":",
        "=" to "=",
        "+" to "+",
        "-" to "-",
        "/" to "/",
        "%" to "%",
        "<" to "<",
        ">" to ">",
        "!" to "!",
        "|" to "|",
        "_" to "_",
        "\\" to "\\",
        "->" to "->",
        "==" to "==",
        "!=" to "!=",
        "<=" to "<=",
        ">=" to ">=",
        "print()" to "print()",
        "printf()" to "printf()",
        "return " to "return ",
      )
  }
}
