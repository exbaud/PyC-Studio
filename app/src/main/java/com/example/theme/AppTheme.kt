package com.example.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SyntaxColors(
  val keyword: Color,
  val string: Color,
  val number: Color,
  val comment: Color,
  val function: Color,
)

@Immutable
data class AppTheme(
  val id: String,
  val assetPath: String,
  val characterName: String,
  val series: String,
  val background: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val primary: Color,
  val accent: Color,
  val text: Color,
  val textMuted: Color,
  val error: Color,
  val syntax: SyntaxColors,
) {
  fun toMaterial3ColorScheme(): ColorScheme =
    darkColorScheme(
      primary = primary,
      onPrimary = background,
      primaryContainer = surfaceVariant,
      onPrimaryContainer = text,
      secondary = accent,
      onSecondary = background,
      secondaryContainer = surfaceVariant,
      onSecondaryContainer = text,
      tertiary = syntax.function,
      onTertiary = background,
      background = background,
      onBackground = text,
      surface = surface,
      onSurface = text,
      surfaceVariant = surfaceVariant,
      onSurfaceVariant = textMuted,
      surfaceContainer = surface,
      surfaceContainerHigh = surfaceVariant,
      surfaceContainerLow = background,
      outline = textMuted.copy(alpha = 0.42f),
      outlineVariant = textMuted.copy(alpha = 0.22f),
      error = error,
      onError = Color(0xFF1A0505),
    )

  companion object {
    val DefaultDark =
      AppTheme(
        id = "default",
        assetPath = "",
        characterName = "PyC Studio",
        series = "",
        background = Color(0xFF0D0F14),
        surface = Color(0xFF151923),
        surfaceVariant = Color(0xFF1E2433),
        primary = Color(0xFF38BDF8),
        accent = Color(0xFFFBBF24),
        text = Color(0xFFF1F5F9),
        textMuted = Color(0xFF94A3B8),
        error = Color(0xFFFF6B6B),
        syntax =
          SyntaxColors(
            keyword = Color(0xFFC084FC),
            string = Color(0xFF4ADE80),
            number = Color(0xFFFBBF24),
            comment = Color(0xFF94A3B8),
            function = Color(0xFF38BDF8),
          ),
      )
  }
}

val LocalAppTheme = staticCompositionLocalOf { AppTheme.DefaultDark }
