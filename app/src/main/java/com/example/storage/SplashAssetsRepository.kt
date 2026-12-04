package com.example.storage

import android.content.Context
import android.content.res.AssetManager
import com.example.R
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SplashAssetsRepository(
  private val appContext: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  companion object {
    const val SPLASH_ASSET_DIR = "splash"
    const val MANIFEST_FILE_NAME = "manifest.csv"
    const val INTERFACE_PREVIEW_FILE = "img_60.webp"

    private val INDEX_REGEX = Regex("""img_(\d+)""", RegexOption.IGNORE_CASE)

    fun extractIndex(fileName: String, fallbackOrder: Int): Int {
      val match = INDEX_REGEX.find(fileName)
      return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackOrder
    }

    fun parseManifestCsv(csvContent: String): Map<String, ManifestRow> {
      val cleaned = csvContent.removePrefix("\uFEFF")
      val lines = cleaned.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
      if (lines.isEmpty()) return emptyMap()

      val result = LinkedHashMap<String, ManifestRow>()
      lines.forEachIndexed { lineIdx, rawLine ->
        val columns = splitCsvLine(rawLine)
        if (columns.isEmpty()) return@forEachIndexed
        val firstCol = columns[0].trim()
        if (lineIdx == 0 && firstCol.equals("fichier", ignoreCase = true)) {
          return@forEachIndexed
        }
        if (firstCol.isEmpty()) return@forEachIndexed

        val character = columns.getOrNull(1)?.trim().orEmpty()
        val series = columns.getOrNull(2)?.trim().orEmpty()
        val sourceUrl = columns.getOrNull(3)?.trim().orEmpty()
        val dimensions = columns.getOrNull(4)?.trim().orEmpty()
        val sizeKb = columns.getOrNull(5)?.trim()?.replace(",", ".")?.toDoubleOrNull()

        result[firstCol.lowercase()] =
          ManifestRow(
            fileName = firstCol,
            characterName = character,
            series = series,
            sourceUrl = sourceUrl,
            dimensions = dimensions,
            sizeKb = sizeKb,
          )
      }
      return result
    }

    fun splitCsvLine(line: String): List<String> {
      val fields = ArrayList<String>(6)
      val current = StringBuilder()
      var inQuotes = false
      var i = 0
      while (i < line.length) {
        val ch = line[i]
        when {
          ch == '"' -> {
            if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
              current.append('"')
              i++
            } else {
              inQuotes = !inQuotes
            }
          }
          ch == ',' && !inQuotes -> {
            fields.add(current.toString())
            current.clear()
          }
          else -> current.append(ch)
        }
        i++
      }
      fields.add(current.toString())
      return fields
    }

    fun buildCatalog(
      webpFiles: List<String>,
      manifestByFile: Map<String, ManifestRow>,
      fallbackNameProvider: (Int) -> String,
      previewLabel: String,
      unknownSeriesLabel: String,
    ): SplashAssetsCatalog {
      val sortedFiles =
        webpFiles
          .filter { it.endsWith(".webp", ignoreCase = true) }
          .sortedWith(compareBy({ extractIndex(it, Int.MAX_VALUE) }, { it.lowercase() }))

      var missingCount = 0
      val assets =
        sortedFiles.mapIndexed { pos, fileName ->
          val index = extractIndex(fileName, pos + 1)
          val row = manifestByFile[fileName.lowercase()]
          val isPreview = fileName.equals(INTERFACE_PREVIEW_FILE, ignoreCase = true)
          val hasRow = row != null && row.characterName.isNotBlank()
          if (!hasRow && !isPreview) {
            missingCount++
          }

          val displayName =
            when {
              hasRow -> row!!.characterName
              isPreview -> previewLabel
              else -> fallbackNameProvider(index)
            }

          val seriesName =
            row?.series?.takeIf { it.isNotBlank() } ?: unknownSeriesLabel

          CharacterAsset(
            fileName = fileName,
            assetPath = "$SPLASH_ASSET_DIR/$fileName",
            index = index,
            characterName = displayName,
            series = seriesName,
            sourceUrl = row?.sourceUrl.orEmpty(),
            dimensions = row?.dimensions.orEmpty(),
            sizeKb = row?.sizeKb,
            isInterfacePreview = isPreview,
            hasManifestEntry = hasRow,
          )
        }

      val themeEligible = assets.filter { it.includeInThemes }
      val distinctCharacters = themeEligible.map { it.characterName }.distinct().size
      val hasPreview = assets.any { it.isInterfacePreview }

      return SplashAssetsCatalog(
        allSplashImages = assets,
        themeEligibleImages = themeEligible,
        hasInterfacePreviewImage = hasPreview,
        distinctCharacterCount = distinctCharacters,
        missingManifestCount = missingCount,
      )
    }
  }

  suspend fun loadCatalog(localizedContext: Context = appContext): SplashAssetsCatalog =
    withContext(ioDispatcher) {
      val assetManager: AssetManager = appContext.assets
      val files = assetManager.list(SPLASH_ASSET_DIR)?.toList().orEmpty()
      val webpFiles = files.filter { it.endsWith(".webp", ignoreCase = true) }

      val manifestText =
        runCatching {
          assetManager.open("$SPLASH_ASSET_DIR/$MANIFEST_FILE_NAME").use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
          }
        }.getOrDefault("")

      val manifestMap = parseManifestCsv(manifestText)

      buildCatalog(
        webpFiles = webpFiles,
        manifestByFile = manifestMap,
        fallbackNameProvider = { idx ->
          localizedContext.getString(R.string.theme_fallback_name, idx)
        },
        previewLabel = localizedContext.getString(R.string.interface_preview_label),
        unknownSeriesLabel = localizedContext.getString(R.string.unknown_series),
      )
    }
}
