package com.example.storage

data class ManifestRow(
  val fileName: String,
  val characterName: String,
  val series: String,
  val sourceUrl: String,
  val dimensions: String,
  val sizeKb: Double?,
)

data class CharacterAsset(
  val fileName: String,
  val assetPath: String,
  val index: Int,
  val characterName: String,
  val series: String,
  val sourceUrl: String,
  val dimensions: String,
  val sizeKb: Double?,
  val isInterfacePreview: Boolean,
  val hasManifestEntry: Boolean,
) {
  val includeInThemes: Boolean
    get() = !isInterfacePreview
}

data class SplashAssetsCatalog(
  val allSplashImages: List<CharacterAsset>,
  val themeEligibleImages: List<CharacterAsset>,
  val hasInterfacePreviewImage: Boolean,
  val distinctCharacterCount: Int,
  val missingManifestCount: Int,
)
