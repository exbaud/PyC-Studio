package com.example.runner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.storage.CodeLanguage
import com.example.theme.CodeFontFamily
import com.example.theme.LocalAppTheme
import java.util.Locale

@Composable
fun TerminalScreen(
  uiState: RunnerUiState,
  onRunActiveCode: () -> Unit,
  onStopExecution: () -> Unit,
  onClearTerminal: () -> Unit,
  onStdinDraftChange: (String) -> Unit,
  onSubmitStdin: () -> Unit,
  onSendEof: () -> Unit,
  onTimeoutChange: (Int) -> Unit,
  onMemoryLimitChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val isRunning =
    uiState.status == ExecutionStatus.RUNNING || uiState.status == ExecutionStatus.WAITING_INPUT
  var showLimitsDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxSize().background(theme.background).imePadding(),
  ) {
    TerminalTopToolbar(
      uiState = uiState,
      isRunning = isRunning,
      onRunClick = onRunActiveCode,
      onStopClick = onStopExecution,
      onClearClick = onClearTerminal,
      onLimitsClick = { showLimitsDialog = true },
    )

    HorizontalDivider(color = theme.surfaceVariant)

    if (uiState.waitingForInput) {
      Surface(color = theme.primary.copy(alpha = 0.16f)) {
        Text(
          text = stringResource(R.string.terminal_waiting_input),
          style = MaterialTheme.typography.labelLarge,
          color = theme.primary,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp)
              .testTag("terminal_waiting_input_banner"),
        )
      }
    }

    TerminalConsoleArea(
      uiState = uiState,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    uiState.errorExplanation?.let { explanation ->
      SimplifiedErrorCard(explanation = explanation)
    }

    TerminalInputBar(
      stdinDraft = uiState.stdinDraft,
      isRunning = isRunning,
      waitingForInput = uiState.waitingForInput,
      onDraftChange = onStdinDraftChange,
      onSubmit = onSubmitStdin,
      onSendEof = onSendEof,
    )
  }

  if (showLimitsDialog) {
    RunnerLimitsQuickDialog(
      config = uiState.config,
      onSelectTimeout = onTimeoutChange,
      onSelectMemory = onMemoryLimitChange,
      onDismiss = { showLimitsDialog = false },
    )
  }
}

@Composable
private fun TerminalTopToolbar(
  uiState: RunnerUiState,
  isRunning: Boolean,
  onRunClick: () -> Unit,
  onStopClick: () -> Unit,
  onClearClick: () -> Unit,
  onLimitsClick: () -> Unit,
) {
  val theme = LocalAppTheme.current
  val statusColor =
    when (uiState.status) {
      ExecutionStatus.IDLE -> theme.textMuted
      ExecutionStatus.RUNNING -> theme.primary
      ExecutionStatus.WAITING_INPUT -> theme.accent
      ExecutionStatus.SUCCESS -> theme.syntax.string
      ExecutionStatus.STOPPED -> theme.syntax.number
      ExecutionStatus.TIMEOUT, ExecutionStatus.MEMORY_LIMIT, ExecutionStatus.ERROR -> theme.error
    }

  val statusLabel =
    when (uiState.status) {
      ExecutionStatus.IDLE -> stringResource(R.string.terminal_status_idle)
      ExecutionStatus.RUNNING -> stringResource(R.string.terminal_status_running)
      ExecutionStatus.WAITING_INPUT -> stringResource(R.string.terminal_status_waiting_input)
      ExecutionStatus.SUCCESS -> stringResource(R.string.terminal_status_success)
      ExecutionStatus.STOPPED -> stringResource(R.string.terminal_status_stopped)
      ExecutionStatus.TIMEOUT -> stringResource(R.string.terminal_status_timeout)
      ExecutionStatus.MEMORY_LIMIT -> stringResource(R.string.terminal_status_memory)
      ExecutionStatus.ERROR -> stringResource(R.string.terminal_status_error)
    }

  Surface(color = theme.surface) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Terminal,
          contentDescription = null,
          tint = theme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = uiState.activeFileName.ifBlank { stringResource(R.string.nav_terminal) },
          style = MaterialTheme.typography.titleMedium,
          color = theme.text,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )

        if (uiState.activeFileName.isNotBlank()) {
          val badgeColor =
            if (uiState.activeLanguage == CodeLanguage.PYTHON) theme.primary else theme.accent
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.18f))
                .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Text(
              text = uiState.activeLanguage.extension.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = badgeColor,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = theme.surfaceVariant,
          modifier =
            Modifier
              .heightIn(min = 36.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onLimitsClick)
              .testTag("terminal_limits_chip"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Tune,
              contentDescription = stringResource(R.string.cd_runner_limits),
              tint = theme.textMuted,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                stringResource(
                  R.string.terminal_limits_badge,
                  uiState.config.timeoutSeconds,
                  uiState.config.memoryLimitMb,
                ),
              style = MaterialTheme.typography.labelSmall,
              color = theme.textMuted,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(statusColor.copy(alpha = 0.16f))
              .padding(horizontal = 10.dp, vertical = 5.dp)
              .testTag("terminal_status_badge"),
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            fontWeight = FontWeight.SemiBold,
          )
        }

        if (uiState.durationMs != null) {
          Text(
            text = formatDurationLabel(uiState.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textMuted,
            modifier = Modifier.testTag("terminal_duration_label"),
          )
        }

        if (uiState.peakMemoryBytes != null && uiState.peakMemoryBytes > 0L) {
          Text(
            text = formatMemoryLabel(uiState.peakMemoryBytes),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textMuted,
            modifier = Modifier.testTag("terminal_memory_label"),
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        IconButton(
          onClick = onClearClick,
          modifier = Modifier.size(48.dp).testTag("terminal_clear_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteSweep,
            contentDescription = stringResource(R.string.cd_terminal_clear),
            tint = theme.textMuted,
          )
        }

        if (isRunning) {
          Button(
            onClick = onStopClick,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = theme.error,
                contentColor = theme.background,
              ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("terminal_stop_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Stop,
              contentDescription = stringResource(R.string.cd_terminal_stop),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.terminal_stop_button),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        } else {
          Button(
            onClick = onRunClick,
            enabled = uiState.activeFileName.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = theme.primary,
                contentColor = theme.background,
                disabledContainerColor = theme.surfaceVariant,
                disabledContentColor = theme.textMuted,
              ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("terminal_run_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = stringResource(R.string.cd_terminal_run),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.terminal_run_button),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TerminalConsoleArea(
  uiState: RunnerUiState,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val listState = rememberLazyListState()

  LaunchedEffect(uiState.terminalLines.size, uiState.status) {
    if (uiState.terminalLines.isNotEmpty()) {
      listState.animateScrollToItem(uiState.terminalLines.lastIndex)
    }
  }

  Box(modifier = modifier.background(theme.background).padding(horizontal = 12.dp, vertical = 10.dp)) {
    if (uiState.terminalLines.isEmpty() && uiState.status == ExecutionStatus.IDLE) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text =
            if (uiState.activeFileName.isBlank()) {
              stringResource(R.string.terminal_no_code_selected)
            } else {
              stringResource(R.string.terminal_empty_hint)
            },
          style = MaterialTheme.typography.bodyLarge,
          color = theme.textMuted,
          modifier = Modifier.padding(20.dp),
        )
      }
    } else {
      val footerSummary = buildFooterSummary(uiState)
      SelectionContainer {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().testTag("terminal_output_list"),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (uiState.outputTruncated) {
            item(key = "truncated_notice") {
              Text(
                text = stringResource(R.string.terminal_truncated_notice),
                fontFamily = CodeFontFamily,
                fontSize = 12.sp,
                color = theme.accent,
                modifier = Modifier.padding(bottom = 6.dp),
              )
            }
          }

          items(uiState.terminalLines, key = { line -> "${line.id}_${line.kind}" }) { line ->
            val color =
              when (line.kind) {
                TerminalLineKind.STDOUT -> theme.text
                TerminalLineKind.STDERR -> theme.error
                TerminalLineKind.STDIN_ECHO -> theme.accent
                TerminalLineKind.SYSTEM -> theme.textMuted
              }
            Text(
              text = line.text,
              fontFamily = CodeFontFamily,
              fontSize = 13.sp,
              lineHeight = 19.sp,
              color = color,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          if (footerSummary != null) {
            item(key = "footer_summary") {
              val footerColor =
                when (uiState.status) {
                  ExecutionStatus.SUCCESS -> theme.syntax.string
                  ExecutionStatus.STOPPED, ExecutionStatus.TIMEOUT -> theme.syntax.number
                  ExecutionStatus.MEMORY_LIMIT, ExecutionStatus.ERROR -> theme.error
                  else -> theme.textMuted
                }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = footerSummary,
                fontFamily = CodeFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = footerColor,
                modifier = Modifier.padding(top = 4.dp).testTag("terminal_footer_summary"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun buildFooterSummary(uiState: RunnerUiState): String? {
  return when (uiState.status) {
    ExecutionStatus.SUCCESS -> {
      val dur = formatDurationLabel(uiState.durationMs ?: 0L)
      stringResource(R.string.terminal_finished_success, dur)
    }
    ExecutionStatus.STOPPED -> stringResource(R.string.terminal_finished_stopped)
    ExecutionStatus.TIMEOUT ->
      stringResource(R.string.terminal_finished_timeout, uiState.config.timeoutSeconds)
    ExecutionStatus.MEMORY_LIMIT ->
      stringResource(R.string.terminal_finished_memory, uiState.config.memoryLimitMb)
    ExecutionStatus.ERROR -> {
      val errName = uiState.lastErrorType.ifBlank { "Python" }
      val line = uiState.lastErrorLine
      if (line != null) {
        stringResource(R.string.terminal_finished_error_line, errName, line)
      } else {
        stringResource(R.string.terminal_finished_error, errName)
      }
    }
    ExecutionStatus.IDLE, ExecutionStatus.RUNNING, ExecutionStatus.WAITING_INPUT -> null
  }
}

@Composable
private fun SimplifiedErrorCard(explanation: SimplifiedErrorExplanation) {
  val theme = LocalAppTheme.current
  val title =
    if (explanation.genericErrorName != null) {
      stringResource(explanation.titleRes, explanation.genericErrorName)
    } else {
      stringResource(explanation.titleRes)
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = theme.surface,
    border = BorderStroke(1.dp, theme.error.copy(alpha = 0.55f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .testTag("terminal_error_explanation_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = theme.error,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = theme.text,
          modifier = Modifier.weight(1f),
        )
        if (explanation.line != null) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(theme.error.copy(alpha = 0.18f))
                .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Text(
              text = stringResource(R.string.error_help_line_badge, explanation.line),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = theme.error,
            )
          }
        }
      }

      Text(
        text = stringResource(explanation.bodyRes),
        style = MaterialTheme.typography.bodyMedium,
        color = theme.textMuted,
      )

      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Lightbulb,
          contentDescription = null,
          tint = theme.accent,
          modifier = Modifier.size(16.dp).padding(top = 2.dp),
        )
        Text(
          text = stringResource(R.string.error_help_tip_prefix) + stringResource(explanation.tipRes),
          style = MaterialTheme.typography.bodyMedium,
          color = theme.accent,
        )
      }
    }
  }
}

@Composable
private fun TerminalInputBar(
  stdinDraft: String,
  isRunning: Boolean,
  waitingForInput: Boolean,
  onDraftChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onSendEof: () -> Unit,
) {
  val theme = LocalAppTheme.current
  Surface(color = theme.surface) {
    Column {
      HorizontalDivider(color = if (waitingForInput) theme.primary else theme.surfaceVariant)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = stdinDraft,
          onValueChange = onDraftChange,
          enabled = isRunning,
          singleLine = true,
          placeholder = {
            Text(
              text = stringResource(R.string.terminal_stdin_hint),
              fontFamily = CodeFontFamily,
              fontSize = 13.sp,
              color = theme.textMuted,
            )
          },
          textStyle =
            MaterialTheme.typography.bodyLarge.copy(
              fontFamily = CodeFontFamily,
              fontSize = 14.sp,
              color = theme.text,
            ),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = theme.primary,
              unfocusedBorderColor = if (waitingForInput) theme.primary else theme.surfaceVariant,
              disabledBorderColor = theme.surfaceVariant.copy(alpha = 0.6f),
              focusedTextColor = theme.text,
              unfocusedTextColor = theme.text,
              cursorColor = theme.primary,
            ),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = { onSubmit() }),
          modifier = Modifier.weight(1f).testTag("terminal_stdin_input"),
        )

        if (waitingForInput) {
          OutlinedButton(
            onClick = onSendEof,
            border = BorderStroke(1.dp, theme.textMuted.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.textMuted),
            contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("terminal_eof_button"),
          ) {
            Text(
              text = stringResource(R.string.terminal_eof_button),
              fontFamily = CodeFontFamily,
              fontSize = 12.sp,
            )
          }
        }

        Button(
          onClick = onSubmit,
          enabled = isRunning,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = theme.primary,
              contentColor = theme.background,
              disabledContainerColor = theme.surfaceVariant,
              disabledContentColor = theme.textMuted,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("terminal_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = stringResource(R.string.cd_terminal_send),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun RunnerLimitsQuickDialog(
  config: RunnerConfig,
  onSelectTimeout: (Int) -> Unit,
  onSelectMemory: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalAppTheme.current
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = theme.surface,
      border = BorderStroke(1.dp, theme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().padding(20.dp).widthIn(max = 460.dp),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.settings_runner_title),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
          )
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.themes_cancel_button),
              tint = theme.textMuted,
            )
          }
        }

        Text(
          text = stringResource(R.string.settings_timeout_label),
          style = MaterialTheme.typography.titleMedium,
          color = theme.text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          RunnerConfig.TIMEOUT_OPTIONS.forEach { sec ->
            FilterChip(
              selected = config.timeoutSeconds == sec,
              onClick = { onSelectTimeout(sec) },
              label = { Text(stringResource(R.string.settings_timeout_value, sec)) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = theme.primary.copy(alpha = 0.22f),
                  selectedLabelColor = theme.primary,
                  labelColor = theme.textMuted,
                ),
            )
          }
        }

        Text(
          text = stringResource(R.string.settings_memory_label),
          style = MaterialTheme.typography.titleMedium,
          color = theme.text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          RunnerConfig.MEMORY_OPTIONS_MB.forEach { mb ->
            FilterChip(
              selected = config.memoryLimitMb == mb,
              onClick = { onSelectMemory(mb) },
              label = { Text(stringResource(R.string.settings_memory_value, mb)) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = theme.accent.copy(alpha = 0.22f),
                  selectedLabelColor = theme.accent,
                  labelColor = theme.textMuted,
                ),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun formatDurationLabel(durationMs: Long): String {
  return if (durationMs < 1000L) {
    stringResource(R.string.terminal_duration_ms, durationMs.toInt())
  } else {
    val sec = durationMs / 1000.0
    String.format(Locale.getDefault(), "%.2f s", sec)
  }
}

@Composable
private fun formatMemoryLabel(bytes: Long): String {
  val kb = (bytes / 1024L).coerceAtLeast(1L)
  return if (kb < 1024L) {
    stringResource(R.string.terminal_memory_kb, kb.toInt())
  } else {
    val mb = bytes / (1024.0 * 1024.0)
    stringResource(R.string.terminal_memory_mb, mb)
  }
}
