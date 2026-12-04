package com.example.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.storage.AssetBitmapCache
import com.example.storage.CharacterAsset
import com.example.ui.CatalogUiState

@Composable
fun ThemePickerScreen(
  catalogState: CatalogUiState,
  activeThemeId: String,
  searchQuery: String,
  bitmapCache: AssetBitmapCache,
  previewAsset: CharacterAsset?,
  previewTheme: AppTheme?,
  isGeneratingPreview: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onRetry: () -> Unit,
  onThemeCardClick: (CharacterAsset) -> Unit,
  onRandomClick: () -> Unit,
  onApplyPreview: () -> Unit,
  onDismissPreview: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp)) {
      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = stringResource(R.string.themes_screen_title),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
          )
          Text(
            text = stringResource(R.string.themes_screen_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textMuted,
          )
        }

        OutlinedButton(
          onClick = onRandomClick,
          border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.primary),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.height(48.dp).testTag("random_theme_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Shuffle,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.themes_random_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = {
          Text(text = stringResource(R.string.step1_search_hint), color = theme.textMuted)
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.cd_search_icon),
            tint = theme.primary,
          )
        },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchQueryChange("") },
              modifier = Modifier.testTag("clear_search_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Clear,
                contentDescription = stringResource(R.string.cd_clear_search),
                tint = theme.textMuted,
              )
            }
          }
        },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.surfaceVariant,
            focusedContainerColor = theme.surface,
            unfocusedContainerColor = theme.surface,
            focusedTextColor = theme.text,
            unfocusedTextColor = theme.text,
            cursorColor = theme.primary,
          ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("theme_search_input"),
      )

      Spacer(modifier = Modifier.height(12.dp))

      when (catalogState) {
        is CatalogUiState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = theme.primary)
          }
        }

        is CatalogUiState.Error -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = stringResource(R.string.step1_error_loading),
                tint = theme.error,
                modifier = Modifier.size(40.dp),
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = stringResource(R.string.step1_error_loading),
                color = theme.text,
                style = MaterialTheme.typography.titleMedium,
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                modifier = Modifier.testTag("retry_catalog_button"),
              ) {
                Text(text = stringResource(R.string.step1_retry), color = theme.background)
              }
            }
          }
        }

        is CatalogUiState.Success -> {
          if (catalogState.filteredAssets.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = stringResource(R.string.step1_empty_search),
                color = theme.textMuted,
                style = MaterialTheme.typography.bodyLarge,
              )
            }
          } else {
            LazyVerticalGrid(
              columns = GridCells.Adaptive(minSize = 152.dp),
              contentPadding = PaddingValues(bottom = 24.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize().testTag("themes_grid"),
            ) {
              items(
                items = catalogState.filteredAssets,
                key = { it.fileName },
              ) { asset ->
                CharacterThemeCard(
                  asset = asset,
                  isActive = asset.fileName == activeThemeId,
                  bitmapCache = bitmapCache,
                  onClick = { onThemeCardClick(asset) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (previewAsset != null) {
    MiniThemePreviewDialog(
      asset = previewAsset,
      previewTheme = previewTheme,
      isGenerating = isGeneratingPreview,
      isAlreadyActive = previewAsset.fileName == activeThemeId,
      bitmapCache = bitmapCache,
      onApply = onApplyPreview,
      onDismiss = onDismissPreview,
    )
  }
}

@Composable
private fun CharacterThemeCard(
  asset: CharacterAsset,
  isActive: Boolean,
  bitmapCache: AssetBitmapCache,
  onClick: () -> Unit,
) {
  val theme = LocalAppTheme.current
  var bitmap by
    remember(asset.assetPath) {
      mutableStateOf(bitmapCache.getCachedThumbnail(asset.assetPath))
    }

  LaunchedEffect(asset.assetPath) {
    if (bitmap == null) {
      bitmap = bitmapCache.getOrLoadThumbnail(asset.assetPath)
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = theme.surface),
    border =
      if (isActive) BorderStroke(2.dp, theme.primary)
      else BorderStroke(1.dp, theme.surfaceVariant),
    shape = MaterialTheme.shapes.medium,
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("theme_card_${asset.fileName}"),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().aspectRatio(0.78f).background(theme.surfaceVariant),
    ) {
      val currentBitmap = bitmap
      if (currentBitmap != null) {
        Image(
          bitmap = currentBitmap,
          contentDescription = stringResource(R.string.cd_theme_thumbnail, asset.characterName),
          contentScale = ContentScale.Crop,
          alignment = Alignment.TopCenter,
          modifier = Modifier.fillMaxSize(),
        )
      }

      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.Transparent,
                    Color.Transparent,
                    theme.background.copy(alpha = 0.90f),
                  ),
              ),
            ),
      )

      if (isActive) {
        Surface(
          color = theme.primary,
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = null,
              tint = theme.background,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = stringResource(R.string.themes_active_badge),
              color = theme.background,
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }

      Column(
        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
      ) {
        Text(
          text = asset.characterName,
          style = MaterialTheme.typography.titleMedium,
          color = theme.text,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = asset.series,
          style = MaterialTheme.typography.labelSmall,
          color = theme.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun MiniThemePreviewDialog(
  asset: CharacterAsset,
  previewTheme: AppTheme?,
  isGenerating: Boolean,
  isAlreadyActive: Boolean,
  bitmapCache: AssetBitmapCache,
  onApply: () -> Unit,
  onDismiss: () -> Unit,
) {
  val currentTheme = LocalAppTheme.current
  val shownTheme = previewTheme ?: currentTheme
  var showPython by remember { mutableStateOf(true) }
  var thumbBitmap by
    remember(asset.assetPath) {
      mutableStateOf(bitmapCache.getCachedThumbnail(asset.assetPath))
    }

  LaunchedEffect(asset.assetPath) {
    if (thumbBitmap == null) {
      thumbBitmap = bitmapCache.getOrLoadThumbnail(asset.assetPath)
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Card(
      colors = CardDefaults.cardColors(containerColor = shownTheme.surface),
      border = BorderStroke(1.5.dp, shownTheme.primary.copy(alpha = 0.65f)),
      shape = MaterialTheme.shapes.large,
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 420.dp)
          .testTag("theme_mini_preview_dialog"),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        // Header with thumbnail + character name (tapping also applies!)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .clickable(enabled = !isGenerating && previewTheme != null, onClick = onApply)
              .padding(4.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = shownTheme.surfaceVariant,
            border = BorderStroke(2.dp, shownTheme.primary),
            modifier = Modifier.size(56.dp),
          ) {
            val bmp: ImageBitmap? = thumbBitmap
            if (bmp != null) {
              Image(
                bitmap = bmp,
                contentDescription = stringResource(R.string.cd_theme_thumbnail, asset.characterName),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
              )
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = asset.characterName,
              style = MaterialTheme.typography.titleLarge,
              color = shownTheme.text,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = asset.series,
              style = MaterialTheme.typography.bodyMedium,
              color = shownTheme.textMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (isGenerating || previewTheme == null) {
          Box(
            modifier = Modifier.fillMaxWidth().height(160.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              CircularProgressIndicator(color = shownTheme.primary)
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = stringResource(R.string.themes_generating_palette),
                color = shownTheme.textMuted,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        } else {
          // 5 color swatches (background, surface, primary, accent, text)
          Text(
            text = stringResource(R.string.themes_preview_palette_label),
            style = MaterialTheme.typography.labelSmall,
            color = previewTheme.textMuted,
          )
          Spacer(modifier = Modifier.height(8.dp))

          val swatches =
            listOf(
              "bg" to previewTheme.background,
              "surface" to previewTheme.surface,
              "primary" to previewTheme.primary,
              "accent" to previewTheme.accent,
              "text" to previewTheme.text,
            )
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().testTag("preview_palette_swatches"),
          ) {
            swatches.forEach { (name, color) ->
              Box(
                modifier =
                  Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.5.dp, previewTheme.text.copy(alpha = 0.35f), CircleShape)
                    .testTag("swatch_$name"),
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))

          // 4 lines of syntax-highlighted Python or C code
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(R.string.themes_preview_code_label),
              style = MaterialTheme.typography.labelSmall,
              color = previewTheme.textMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = showPython,
                onClick = { showPython = true },
                label = {
                  Text(
                    text = stringResource(R.string.themes_lang_python),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = previewTheme.primary.copy(alpha = 0.22f),
                    selectedLabelColor = previewTheme.primary,
                    labelColor = previewTheme.textMuted,
                  ),
                modifier = Modifier.testTag("preview_toggle_python"),
              )
              FilterChip(
                selected = !showPython,
                onClick = { showPython = false },
                label = {
                  Text(
                    text = stringResource(R.string.themes_lang_c),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = previewTheme.accent.copy(alpha = 0.22f),
                    selectedLabelColor = previewTheme.accent,
                    labelColor = previewTheme.textMuted,
                  ),
                modifier = Modifier.testTag("preview_toggle_c"),
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          SyntaxHighlightedCodePreview(
            previewTheme = previewTheme,
            isPython = showPython,
            modifier = Modifier.testTag("preview_code_block"),
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = onDismiss,
            modifier = Modifier.height(48.dp).testTag("preview_cancel_button"),
          ) {
            Text(
              text = stringResource(R.string.themes_cancel_button),
              color = shownTheme.textMuted,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = onApply,
            enabled = !isGenerating && previewTheme != null,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = shownTheme.primary,
                contentColor = shownTheme.background,
              ),
            modifier = Modifier.height(48.dp).testTag("preview_apply_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                if (isAlreadyActive) stringResource(R.string.themes_applied_button)
                else stringResource(R.string.themes_apply_button),
            )
          }
        }
      }
    }
  }
}
