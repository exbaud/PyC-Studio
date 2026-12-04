package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.i18n.AppLanguage
import com.example.runner.RunnerConfig
import com.example.theme.LocalAppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  currentLanguage: AppLanguage,
  runnerConfig: RunnerConfig,
  trashedCount: Int,
  onSelectLanguage: (AppLanguage) -> Unit,
  onSelectTimeoutSeconds: (Int) -> Unit,
  onSelectMemoryLimitMb: (Int) -> Unit,
  onOpenTrash: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineSmall,
        color = theme.text,
      )

      Spacer(modifier = Modifier.height(16.dp))

      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Language,
              contentDescription = stringResource(R.string.cd_language_icon),
              tint = theme.primary,
              modifier = Modifier.size(24.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.settings_language_title),
                style = MaterialTheme.typography.titleMedium,
                color = theme.text,
              )
              Text(
                text = stringResource(R.string.settings_language_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textMuted,
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          LanguageOptionRow(
            label = stringResource(R.string.language_french),
            selected = currentLanguage == AppLanguage.FR,
            onClick = { onSelectLanguage(AppLanguage.FR) },
            testTag = "language_option_fr",
          )

          LanguageOptionRow(
            label = stringResource(R.string.language_english),
            selected = currentLanguage == AppLanguage.EN,
            onClick = { onSelectLanguage(AppLanguage.EN) },
            testTag = "language_option_en",
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Memory,
              contentDescription = stringResource(R.string.cd_runner_limits),
              tint = theme.accent,
              modifier = Modifier.size(24.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.settings_runner_title),
                style = MaterialTheme.typography.titleMedium,
                color = theme.text,
              )
              Text(
                text = stringResource(R.string.settings_runner_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textMuted,
              )
            }
          }

          Text(
            text = stringResource(R.string.settings_timeout_label),
            style = MaterialTheme.typography.bodyLarge,
            color = theme.text,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            RunnerConfig.TIMEOUT_OPTIONS.forEach { sec ->
              FilterChip(
                selected = runnerConfig.timeoutSeconds == sec,
                onClick = { onSelectTimeoutSeconds(sec) },
                label = { Text(stringResource(R.string.settings_timeout_value, sec)) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = theme.primary.copy(alpha = 0.22f),
                    selectedLabelColor = theme.primary,
                    labelColor = theme.textMuted,
                  ),
                modifier = Modifier.testTag("settings_timeout_$sec"),
              )
            }
          }

          Text(
            text = stringResource(R.string.settings_memory_label),
            style = MaterialTheme.typography.bodyLarge,
            color = theme.text,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            RunnerConfig.MEMORY_OPTIONS_MB.forEach { mb ->
              FilterChip(
                selected = runnerConfig.memoryLimitMb == mb,
                onClick = { onSelectMemoryLimitMb(mb) },
                label = { Text(stringResource(R.string.settings_memory_value, mb)) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = theme.accent.copy(alpha = 0.22f),
                    selectedLabelColor = theme.accent,
                    labelColor = theme.textMuted,
                  ),
                modifier = Modifier.testTag("settings_memory_$mb"),
              )
            }
          }

          Text(
            text = stringResource(R.string.settings_stdlib_note),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textMuted,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = stringResource(R.string.cd_open_trash),
              tint = theme.primary,
              modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.settings_trash_title),
                style = MaterialTheme.typography.titleMedium,
                color = theme.text,
              )
              Text(
                text =
                  if (trashedCount == 0) {
                    stringResource(R.string.trash_summary_empty)
                  } else {
                    stringResource(R.string.trash_summary_count, trashedCount)
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textMuted,
              )
            }
          }

          Button(
            onClick = onOpenTrash,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = theme.primary,
                contentColor = theme.background,
              ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_open_trash_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.RestoreFromTrash,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.trash_open_button))
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.IosShare,
            contentDescription = null,
            tint = theme.accent,
            modifier = Modifier.size(24.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = stringResource(R.string.settings_export_title),
              style = MaterialTheme.typography.titleMedium,
              color = theme.text,
            )
            Text(
              text = stringResource(R.string.settings_export_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = theme.textMuted,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Surface(
        color = theme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Security,
            contentDescription = stringResource(R.string.cd_offline_shield),
            tint = theme.syntax.string,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.settings_offline_badge),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.text,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text = stringResource(R.string.settings_version_footer, BuildConfig.VERSION_NAME),
        style = MaterialTheme.typography.labelMedium,
        color = theme.textMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
      )
    }
  }
}

@Composable
private fun LanguageOptionRow(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val theme = LocalAppTheme.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(52.dp)
        .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
        .padding(horizontal = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(
      selected = selected,
      onClick = null,
      colors =
        RadioButtonDefaults.colors(
          selectedColor = theme.primary,
          unselectedColor = theme.textMuted,
        ),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      color = if (selected) theme.primary else theme.text,
      modifier = Modifier.padding(start = 10.dp),
    )
  }
}
