package com.example.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
  )

private const val THEME_TRANSITION_MS = 300

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
  val animated by animateColorAsState(
    targetValue = target,
    animationSpec = tween(durationMillis = THEME_TRANSITION_MS),
    label = label,
  )
  return animated
}

@Composable
fun PyCStudioTheme(
  appTheme: AppTheme = AppTheme.DefaultDark,
  content: @Composable () -> Unit,
) {
  val animatedTheme =
    AppTheme(
      id = appTheme.id,
      assetPath = appTheme.assetPath,
      characterName = appTheme.characterName,
      series = appTheme.series,
      background = animateThemeColor(appTheme.background, "bg"),
      surface = animateThemeColor(appTheme.surface, "surface"),
      surfaceVariant = animateThemeColor(appTheme.surfaceVariant, "surfaceVariant"),
      primary = animateThemeColor(appTheme.primary, "primary"),
      accent = animateThemeColor(appTheme.accent, "accent"),
      text = animateThemeColor(appTheme.text, "text"),
      textMuted = animateThemeColor(appTheme.textMuted, "textMuted"),
      error = animateThemeColor(appTheme.error, "error"),
      syntax =
        SyntaxColors(
          keyword = animateThemeColor(appTheme.syntax.keyword, "syntaxKeyword"),
          string = animateThemeColor(appTheme.syntax.string, "syntaxString"),
          number = animateThemeColor(appTheme.syntax.number, "syntaxNumber"),
          comment = animateThemeColor(appTheme.syntax.comment, "syntaxComment"),
          function = animateThemeColor(appTheme.syntax.function, "syntaxFunction"),
        ),
    )

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val bgArgb = animatedTheme.background.toArgb()
        window.statusBarColor = bgArgb
        window.navigationBarColor = bgArgb
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false
      }
    }
  }

  CompositionLocalProvider(LocalAppTheme provides animatedTheme) {
    MaterialTheme(
      colorScheme = animatedTheme.toMaterial3ColorScheme(),
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
