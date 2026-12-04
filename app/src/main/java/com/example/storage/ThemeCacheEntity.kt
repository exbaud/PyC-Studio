package com.example.storage

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.theme.AppTheme
import com.example.theme.SyntaxColors

@Entity(tableName = "theme_cache")
data class ThemeCacheEntity(
  @PrimaryKey val themeId: String,
  val assetPath: String,
  val backgroundArgb: Int,
  val surfaceArgb: Int,
  val surfaceVariantArgb: Int,
  val primaryArgb: Int,
  val accentArgb: Int,
  val textArgb: Int,
  val textMutedArgb: Int,
  val errorArgb: Int,
  val syntaxKeywordArgb: Int,
  val syntaxStringArgb: Int,
  val syntaxNumberArgb: Int,
  val syntaxCommentArgb: Int,
  val syntaxFunctionArgb: Int,
) {
  fun toAppTheme(asset: CharacterAsset): AppTheme =
    AppTheme(
      id = themeId,
      assetPath = asset.assetPath,
      characterName = asset.characterName,
      series = asset.series,
      background = Color(backgroundArgb),
      surface = Color(surfaceArgb),
      surfaceVariant = Color(surfaceVariantArgb),
      primary = Color(primaryArgb),
      accent = Color(accentArgb),
      text = Color(textArgb),
      textMuted = Color(textMutedArgb),
      error = Color(errorArgb),
      syntax =
        SyntaxColors(
          keyword = Color(syntaxKeywordArgb),
          string = Color(syntaxStringArgb),
          number = Color(syntaxNumberArgb),
          comment = Color(syntaxCommentArgb),
          function = Color(syntaxFunctionArgb),
        ),
    )

  companion object {
    fun fromAppTheme(theme: AppTheme): ThemeCacheEntity =
      ThemeCacheEntity(
        themeId = theme.id,
        assetPath = theme.assetPath,
        backgroundArgb = theme.background.toArgb(),
        surfaceArgb = theme.surface.toArgb(),
        surfaceVariantArgb = theme.surfaceVariant.toArgb(),
        primaryArgb = theme.primary.toArgb(),
        accentArgb = theme.accent.toArgb(),
        textArgb = theme.text.toArgb(),
        textMutedArgb = theme.textMuted.toArgb(),
        errorArgb = theme.error.toArgb(),
        syntaxKeywordArgb = theme.syntax.keyword.toArgb(),
        syntaxStringArgb = theme.syntax.string.toArgb(),
        syntaxNumberArgb = theme.syntax.number.toArgb(),
        syntaxCommentArgb = theme.syntax.comment.toArgb(),
        syntaxFunctionArgb = theme.syntax.function.toArgb(),
      )
  }
}
