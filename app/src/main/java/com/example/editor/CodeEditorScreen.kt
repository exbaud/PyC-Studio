package com.example.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.ProjectFolderEntity
import com.example.theme.CodeFontFamily
import com.example.theme.LocalAppTheme

@Composable
fun CodeEditorScreen(
  uiState: EditorUiState,
  onCodeChange: (androidx.compose.ui.text.input.TextFieldValue) -> Unit,
  onShortcutClick: (EditorShortcut) -> Unit,
  onSuggestionClick: (String) -> Unit,
  onOpenExplorer: () -> Unit,
  onCloseExplorer: () -> Unit,
  onOpenSnippets: () -> Unit,
  onCloseSnippets: () -> Unit,
  onOpenShortcutsDialog: () -> Unit,
  onCloseShortcutsDialog: () -> Unit,
  onAddCustomShortcut: (String, String) -> Unit,
  onRemoveShortcut: (String) -> Unit,
  onMoveShortcut: (String, Int) -> Unit,
  onResetShortcuts: () -> Unit,
  onSelectFile: (CodeFileEntity) -> Unit,
  onCreateFile: (Long?, String, CodeLanguage) -> Unit,
  onCreateFolder: (String) -> Unit,
  onRenameFolder: (Long, String) -> Unit,
  onMoveFolderToTrash: (ProjectFolderEntity) -> Unit,
  onMoveFileToTrash: (CodeFileEntity) -> Unit,
  onExportActiveFile: () -> Unit,
  onExportExplorerFile: (CodeFileEntity) -> Unit,
  onOpenTrash: () -> Unit,
  onInsertSnippet: (CodeSnippet) -> Unit,
  onRunCode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val activeFile = uiState.activeFile

  Column(
    modifier = modifier.fillMaxSize().background(theme.background).imePadding(),
  ) {
    EditorToolbar(
      activeFile = activeFile,
      isSaving = uiState.isSaving,
      cursorLine = uiState.cursorLine,
      cursorColumn = uiState.cursorColumn,
      onOpenExplorer = onOpenExplorer,
      onOpenSnippets = onOpenSnippets,
      onExportActiveFile = onExportActiveFile,
      onRunCode = onRunCode,
    )

    HorizontalDivider(color = theme.surfaceVariant)

    if (uiState.isLoading) {
      Box(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = theme.primary)
      }
    } else if (activeFile == null) {
      EditorEmptyState(
        onOpenExplorer = onOpenExplorer,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    } else {
      CodeEditorCanvas(
        uiState = uiState,
        activeLanguage = activeFile.codeLanguage,
        onCodeChange = onCodeChange,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    }

    if (uiState.suggestions.isNotEmpty() && activeFile != null) {
      AutocompleteSuggestionsBar(
        suggestions = uiState.suggestions,
        onSuggestionClick = onSuggestionClick,
      )
    }

    if (activeFile != null) {
      CodeSymbolBar(
        shortcuts = uiState.shortcuts,
        onShortcutClick = onShortcutClick,
        onOpenShortcutsManager = onOpenShortcutsDialog,
      )
    }
  }

  if (uiState.showExplorerDialog) {
    FileExplorerDialog(
      folders = uiState.folders,
      files = uiState.files,
      activeFileId = activeFile?.id,
      onSelectFile = onSelectFile,
      onCreateFile = onCreateFile,
      onCreateFolder = onCreateFolder,
      onRenameFolder = onRenameFolder,
      onMoveFolderToTrash = onMoveFolderToTrash,
      onMoveFileToTrash = onMoveFileToTrash,
      onExportFile = onExportExplorerFile,
      onOpenTrash = onOpenTrash,
      onDismiss = onCloseExplorer,
    )
  }

  if (uiState.showSnippetsDialog) {
    SnippetsDialog(
      initialLanguage = activeFile?.codeLanguage ?: CodeLanguage.PYTHON,
      onSelectSnippet = onInsertSnippet,
      onDismiss = onCloseSnippets,
    )
  }

  if (uiState.showShortcutsDialog) {
    ShortcutsManagerDialog(
      shortcuts = uiState.shortcuts,
      onAddShortcut = onAddCustomShortcut,
      onRemoveShortcut = onRemoveShortcut,
      onMoveShortcut = onMoveShortcut,
      onResetDefaults = onResetShortcuts,
      onDismiss = onCloseShortcutsDialog,
    )
  }
}

@Composable
private fun EditorToolbar(
  activeFile: CodeFileEntity?,
  isSaving: Boolean,
  cursorLine: Int,
  cursorColumn: Int,
  onOpenExplorer: () -> Unit,
  onOpenSnippets: () -> Unit,
  onExportActiveFile: () -> Unit,
  onRunCode: () -> Unit,
) {
  val theme = LocalAppTheme.current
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
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = theme.surfaceVariant,
          border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.45f)),
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onOpenExplorer)
              .testTag("editor_files_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.FolderOpen,
              contentDescription = stringResource(R.string.cd_open_files),
              tint = theme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = activeFile?.name ?: stringResource(R.string.editor_files_button),
              style = MaterialTheme.typography.titleMedium,
              color = theme.text,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Icon(
              imageVector = Icons.Rounded.ArrowDropDown,
              contentDescription = null,
              tint = theme.textMuted,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = theme.surfaceVariant,
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(enabled = activeFile != null, onClick = onOpenSnippets)
              .testTag("editor_snippets_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.AutoAwesome,
              contentDescription = stringResource(R.string.cd_open_snippets),
              tint = theme.accent,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.editor_snippets_button),
              style = MaterialTheme.typography.labelLarge,
              color = theme.text,
              maxLines = 1,
            )
          }
        }

        IconButton(
          onClick = onExportActiveFile,
          enabled = activeFile != null,
          modifier = Modifier.size(48.dp).testTag("editor_export_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Share,
            contentDescription = stringResource(R.string.cd_export_code),
            tint = if (activeFile != null) theme.accent else theme.textMuted,
          )
        }

        Button(
          onClick = onRunCode,
          enabled = activeFile != null,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = theme.primary,
              contentColor = theme.background,
              disabledContainerColor = theme.surfaceVariant,
              disabledContentColor = theme.textMuted,
            ),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("editor_run_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.cd_run_code),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.editor_run_button),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }

      if (activeFile != null) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              if (isSaving) stringResource(R.string.editor_status_saving)
              else stringResource(R.string.editor_status_saved),
            style = MaterialTheme.typography.labelSmall,
            color = if (isSaving) theme.accent else theme.textMuted,
            modifier = Modifier.testTag("editor_save_status"),
          )
          Text(
            text = stringResource(R.string.editor_line_col_indicator, cursorLine, cursorColumn),
            style = MaterialTheme.typography.labelMedium,
            color = theme.textMuted,
            modifier = Modifier.testTag("editor_cursor_indicator"),
          )
        }
      }
    }
  }
}

@Composable
private fun CodeEditorCanvas(
  uiState: EditorUiState,
  activeLanguage: CodeLanguage,
  onCodeChange: (androidx.compose.ui.text.input.TextFieldValue) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val verticalScroll = rememberScrollState()
  val horizontalScroll = rememberScrollState()
  var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

  val visualTransformation =
    remember(activeLanguage, theme) {
      CodeSyntaxVisualTransformation(activeLanguage, theme)
    }

  val textStyle =
    remember {
      TextStyle(
        fontFamily = CodeFontFamily,
        fontSize = 14.sp,
        lineHeight = 21.sp,
      )
    }

  val selectionColors =
    remember(theme.primary) {
      TextSelectionColors(
        handleColor = theme.primary,
        backgroundColor = theme.primary.copy(alpha = 0.28f),
      )
    }

  val lineCount = remember(uiState.textFieldValue.text) {
    uiState.textFieldValue.text.count { it == '\n' } + 1
  }
  val gutterNumbersText =
    remember(lineCount) {
      (1..lineCount).joinToString(separator = "\n")
    }
  val gutterMinWidth = if (lineCount >= 100) 44.dp else 36.dp

  BoxWithConstraints(modifier = modifier.background(theme.background)) {
    val editorAreaMinWidth = (maxWidth - gutterMinWidth - 24.dp).coerceAtLeast(200.dp)
    Row(
      modifier = Modifier.fillMaxSize().verticalScroll(verticalScroll).padding(vertical = 10.dp),
    ) {
      Text(
        text = gutterNumbersText,
        style = textStyle.copy(color = theme.textMuted.copy(alpha = 0.6f), textAlign = TextAlign.End),
        modifier =
          Modifier
            .widthIn(min = gutterMinWidth)
            .padding(start = 8.dp, end = 10.dp)
            .testTag("editor_line_gutter"),
      )

      Box(
        modifier =
          Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(theme.surfaceVariant),
      )

      CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        Box(
          modifier =
            Modifier
              .weight(1f)
              .horizontalScroll(horizontalScroll)
              .padding(start = 10.dp, end = 16.dp),
        ) {
          if (uiState.textFieldValue.text.isEmpty()) {
            Text(
              text = stringResource(R.string.editor_code_placeholder),
              style = textStyle.copy(color = theme.textMuted.copy(alpha = 0.55f)),
            )
          }

          val activeLineHighlightColor = theme.surfaceVariant.copy(alpha = 0.5f)
          val cursorOffset = uiState.textFieldValue.selection.start

          BasicTextField(
            value = uiState.textFieldValue,
            onValueChange = onCodeChange,
            textStyle = textStyle.copy(color = theme.text),
            cursorBrush = SolidColor(theme.primary),
            visualTransformation = visualTransformation,
            onTextLayout = { textLayoutResult = it },
            keyboardOptions =
              KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
              ),
            modifier =
              Modifier
                .widthIn(min = editorAreaMinWidth)
                .drawBehind {
                  val layout = textLayoutResult ?: return@drawBehind
                  if (layout.layoutInput.text.isEmpty()) return@drawBehind
                  val safeOffset = cursorOffset.coerceIn(0, layout.layoutInput.text.length)
                  val line = layout.getLineForOffset(safeOffset)
                  val top = layout.getLineTop(line)
                  val bottom = layout.getLineBottom(line)
                  drawRect(
                    color = activeLineHighlightColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, bottom - top),
                  )
                }
                .testTag("code_editor_input"),
          )
        }
      }
    }
  }
}

@Composable
private fun AutocompleteSuggestionsBar(
  suggestions: List<String>,
  onSuggestionClick: (String) -> Unit,
) {
  val theme = LocalAppTheme.current
  Surface(color = theme.surfaceVariant.copy(alpha = 0.7f)) {
    LazyRow(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(suggestions, key = { it }) { word ->
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = theme.surface,
          border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.5f)),
          modifier =
            Modifier
              .heightIn(min = 36.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable { onSuggestionClick(word) }
              .testTag("suggestion_chip_$word"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = word,
              fontFamily = CodeFontFamily,
              fontSize = 13.sp,
              color = theme.primary,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CodeSymbolBar(
  shortcuts: List<EditorShortcut>,
  onShortcutClick: (EditorShortcut) -> Unit,
  onOpenShortcutsManager: () -> Unit,
) {
  val theme = LocalAppTheme.current
  Surface(
    color = theme.surface,
    tonalElevation = 0.dp,
  ) {
    Column {
      HorizontalDivider(color = theme.surfaceVariant)
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          shortcuts.forEach { shortcut ->
            val isDefaultTab = shortcut.insertText == "tab" && shortcut.label == "tab"
            val label =
              if (isDefaultTab) stringResource(R.string.editor_tab_key) else shortcut.label
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = theme.surfaceVariant,
              modifier =
                Modifier
                  .heightIn(min = 42.dp)
                  .widthIn(min = if (isDefaultTab) 52.dp else 40.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { onShortcutClick(shortcut) }
                  .testTag("symbol_key_${shortcut.id}"),
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = label,
                  fontFamily = CodeFontFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  color =
                    when {
                      isDefaultTab -> theme.accent
                      shortcut.isCustom -> theme.primary
                      else -> theme.text
                    },
                  maxLines = 1,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.width(6.dp))
        Box(
          modifier =
            Modifier
              .width(1.dp)
              .height(28.dp)
              .background(theme.surfaceVariant),
        )
        Spacer(modifier = Modifier.width(4.dp))

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = theme.primary.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.55f)),
          modifier =
            Modifier
              .size(42.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenShortcutsManager)
              .testTag("symbol_bar_customize_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = stringResource(R.string.cd_manage_shortcuts),
              tint = theme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EditorEmptyState(
  onOpenExplorer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  Column(
    modifier = modifier.padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(
      imageVector = Icons.Rounded.Code,
      contentDescription = null,
      tint = theme.primary,
      modifier = Modifier.size(48.dp),
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = stringResource(R.string.editor_no_file_selected),
      style = MaterialTheme.typography.titleMedium,
      color = theme.text,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
      onClick = onOpenExplorer,
      colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.background),
      modifier = Modifier.heightIn(min = 48.dp).testTag("empty_open_files_btn"),
    ) {
      Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(text = stringResource(R.string.editor_files_button))
    }
  }
}
