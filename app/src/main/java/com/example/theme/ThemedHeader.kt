package com.example.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.storage.AssetBitmapCache

@Composable
fun ThemedTopHeader(
  bitmapCache: AssetBitmapCache,
  onAvatarClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingAction: (@Composable () -> Unit)? = null,
) {
  val theme = LocalAppTheme.current
  var characterBitmap by
    remember(theme.assetPath) {
      mutableStateOf<ImageBitmap?>(
        if (theme.assetPath.isNotEmpty()) bitmapCache.getCachedThumbnail(theme.assetPath) else null,
      )
    }

  LaunchedEffect(theme.assetPath) {
    if (theme.assetPath.isNotEmpty() && characterBitmap == null) {
      characterBitmap = bitmapCache.getOrLoadThumbnail(theme.assetPath)
    }
  }

  Surface(
    color = theme.surface,
    modifier = modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      // Subtle blurred background artwork (18-22% alpha + gradient fade into theme background)
      val bgBitmap = characterBitmap
      if (bgBitmap != null) {
        val imageModifier =
          Modifier
            .matchParentSize()
            .alpha(0.22f)
            .let { base ->
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) base.blur(12.dp) else base
            }
        Image(
          bitmap = bgBitmap,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          alignment = Alignment.TopCenter,
          modifier = imageModifier,
        )
      }

      Box(
        modifier =
          Modifier
            .matchParentSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    theme.surface.copy(alpha = 0.45f),
                    theme.background.copy(alpha = 0.92f),
                  ),
              ),
            ),
      )

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          // Circular top-centered character avatar (48dp touch target)
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("header_character_avatar"),
          ) {
            Surface(
              shape = CircleShape,
              color = theme.surfaceVariant,
              border = BorderStroke(1.5.dp, theme.primary.copy(alpha = 0.8f)),
              modifier = Modifier.size(42.dp),
            ) {
              if (bgBitmap != null) {
                Image(
                  bitmap = bgBitmap,
                  contentDescription =
                    stringResource(R.string.cd_active_character_avatar, theme.characterName),
                  contentScale = ContentScale.Crop,
                  alignment = Alignment.TopCenter,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    tint = theme.primary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.step1_header_title),
              style = MaterialTheme.typography.titleLarge,
              color = theme.text,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.themes_active_label, theme.characterName),
              style = MaterialTheme.typography.labelSmall,
              color = theme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (trailingAction != null) {
          trailingAction()
        }
      }
    }
  }
}
