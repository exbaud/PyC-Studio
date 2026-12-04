package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.i18n.AppLanguage
import com.example.i18n.LanguageRepository
import com.example.storage.CharacterAsset
import com.example.storage.SplashAssetsCatalog
import com.example.storage.SplashAssetsRepository
import com.example.theme.AppTheme
import com.example.theme.ThemeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CatalogUiState {
  data object Loading : CatalogUiState

  data class Success(
    val catalog: SplashAssetsCatalog,
    val filteredAssets: List<CharacterAsset>,
  ) : CatalogUiState

  data object Error : CatalogUiState
}

data class ThemePreviewState(
  val previewAsset: CharacterAsset? = null,
  val previewTheme: AppTheme? = null,
  val isGenerating: Boolean = false,
)

data class MainUiState(
  val showSplash: Boolean = true,
  val language: AppLanguage = AppLanguage.FR,
  val searchQuery: String = "",
  val catalogState: CatalogUiState = CatalogUiState.Loading,
  val activeTheme: AppTheme = AppTheme.DefaultDark,
  val themePreview: ThemePreviewState = ThemePreviewState(),
)

class MainViewModel(
  private val languageRepository: LanguageRepository,
  private val splashAssetsRepository: SplashAssetsRepository,
  private val themeRepository: ThemeRepository,
) : ViewModel() {

  private val showSplashFlow = MutableStateFlow(true)
  private val searchQueryFlow = MutableStateFlow("")
  private val rawCatalogFlow = MutableStateFlow<SplashAssetsCatalog?>(null)
  private val loadErrorFlow = MutableStateFlow(false)
  private val activeThemeFlow = MutableStateFlow(AppTheme.DefaultDark)
  private val previewStateFlow = MutableStateFlow(ThemePreviewState())

  private val baseStateFlow =
    combine(
      showSplashFlow,
      languageRepository.currentLanguage,
      searchQueryFlow,
      rawCatalogFlow,
      loadErrorFlow,
    ) { showSplash, language, query, catalog, hasError ->
      val catalogState =
        when {
          hasError -> CatalogUiState.Error
          catalog == null -> CatalogUiState.Loading
          else -> {
            val trimmed = query.trim()
            val eligible = catalog.themeEligibleImages
            val filtered =
              if (trimmed.isEmpty()) {
                eligible
              } else {
                eligible.filter { asset ->
                  asset.characterName.contains(trimmed, ignoreCase = true) ||
                    asset.series.contains(trimmed, ignoreCase = true) ||
                    asset.fileName.contains(trimmed, ignoreCase = true)
                }
              }
            CatalogUiState.Success(catalog = catalog, filteredAssets = filtered)
          }
        }
      Triple(showSplash, language, query) to catalogState
    }

  val uiState: StateFlow<MainUiState> =
    combine(
      baseStateFlow,
      activeThemeFlow,
      previewStateFlow,
    ) { (meta, catalogState), activeTheme, previewState ->
      MainUiState(
        showSplash = meta.first,
        language = meta.second,
        searchQuery = meta.third,
        catalogState = catalogState,
        activeTheme = activeTheme,
        themePreview = previewState,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = MainUiState(),
    )

  fun reloadCatalog(localizedContext: Context) {
    viewModelScope.launch {
      loadErrorFlow.value = false
      runCatching { splashAssetsRepository.loadCatalog(localizedContext) }
        .onSuccess { loaded ->
          rawCatalogFlow.value = loaded
          val initialTheme = themeRepository.ensureInitialTheme(loaded.themeEligibleImages)
          activeThemeFlow.value = initialTheme
        }
        .onFailure { loadErrorFlow.value = true }
    }
  }

  fun onSplashFinished() {
    showSplashFlow.value = false
  }

  fun onSearchQueryChange(query: String) {
    searchQueryFlow.value = query
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch {
      languageRepository.setLanguage(language)
    }
  }

  fun onThemeCardClick(asset: CharacterAsset) {
    previewStateFlow.value =
      ThemePreviewState(
        previewAsset = asset,
        previewTheme = null,
        isGenerating = true,
      )
    viewModelScope.launch {
      val generated = themeRepository.getOrComputeTheme(asset)
      // Update only if user hasn't dismissed or switched preview
      if (previewStateFlow.value.previewAsset?.fileName == asset.fileName) {
        previewStateFlow.value =
          ThemePreviewState(
            previewAsset = asset,
            previewTheme = generated,
            isGenerating = false,
          )
      }
    }
  }

  fun onRandomThemeClick() {
    val eligible = rawCatalogFlow.value?.themeEligibleImages.orEmpty()
    if (eligible.isEmpty()) return
    val currentId = activeThemeFlow.value.id
    val pool = eligible.filter { it.fileName != currentId }.ifEmpty { eligible }
    onThemeCardClick(pool.random())
  }

  fun onApplyPreview() {
    val asset = previewStateFlow.value.previewAsset ?: return
    previewStateFlow.value = ThemePreviewState()
    viewModelScope.launch {
      val applied = themeRepository.applyTheme(asset)
      activeThemeFlow.value = applied
    }
  }

  fun onDismissPreview() {
    previewStateFlow.value = ThemePreviewState()
  }

  class Factory(
    private val languageRepository: LanguageRepository,
    private val splashAssetsRepository: SplashAssetsRepository,
    private val themeRepository: ThemeRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MainViewModel(languageRepository, splashAssetsRepository, themeRepository) as T
    }
  }
}
