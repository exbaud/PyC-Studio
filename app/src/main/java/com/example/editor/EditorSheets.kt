package com.example.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestoreFromTrash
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.ProjectFolderEntity
import com.example.theme.CodeFontFamily
import com.example.theme.LocalAppTheme

private enum class ExplorerCreateMode {
  NONE,
  NEW_FILE,
  NEW_FOLDER,
}

@Composable
fun FileExplorerDialog(
  folders: List<ProjectFolderEntity>,
  files: List<CodeFileEntity>,
  activeFileId: Long?,
  onSelectFile: (CodeFileEntity) -> Unit,
  onCreateFile: (folderId: Long?, name: String, language: CodeLanguage) -> Unit,
  onCreateFolder: (name: String) -> Unit,
  onRenameFolder: (folderId: Long, newName: String) -> Unit,
  onMoveFolderToTrash: (ProjectFolderEntity) -> Unit,
  onMoveFileToTrash: (CodeFileEntity) -> Unit,
  onExportFile: (CodeFileEntity) -> Unit,
  onOpenTrash: () -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalAppTheme.current
  var createMode by remember { mutableStateOf(ExplorerCreateMode.NONE) }
  var newFileName by remember { mutableStateOf("") }
  var newFileLanguage by remember { mutableStateOf(CodeLanguage.PYTHON) }
  var selectedFolderId by remember(folders) { mutableStateOf<Long?>(folders.firstOrNull()?.id) }
  var newFolderName by remember { mutableStateOf("") }
  var renamingFolderId by remember { mutableStateOf<Long?>(null) }
  var renameFolderDraft by remember { mutableStateOf("") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = theme.surface,
      border = BorderStroke(1.dp, theme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().padding(16.dp).widthIn(max = 540.dp).heightIn(max = 640.dp),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.editor_explorer_title),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = {
              onDismiss()
              onOpenTrash()
            },
            modifier = Modifier.size(48.dp).testTag("explorer_open_trash_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.RestoreFromTrash,
              contentDescription = stringResource(R.string.cd_open_trash),
              tint = theme.accent,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("explorer_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.editor_cancel_button),
              tint = theme.textMuted,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              createMode =
                if (createMode == ExplorerCreateMode.NEW_FILE) ExplorerCreateMode.NONE
                else ExplorerCreateMode.NEW_FILE
            },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = theme.primary,
                contentColor = theme.background,
              ),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("explorer_new_file_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.editor_new_file), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          OutlinedButton(
            onClick = {
              createMode =
                if (createMode == ExplorerCreateMode.NEW_FOLDER) ExplorerCreateMode.NONE
                else ExplorerCreateMode.NEW_FOLDER
            },
            border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.primary),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("explorer_new_folder_btn"),
          ) {
            Icon(
              imageVector = Icons.Outlined.CreateNewFolder,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.editor_new_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (createMode == ExplorerCreateMode.NEW_FILE) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = theme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = newFileName,
                onValueChange = { newFileName = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.editor_file_name_hint), color = theme.textMuted) },
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.primary,
                    unfocusedBorderColor = theme.textMuted.copy(alpha = 0.4f),
                    focusedTextColor = theme.text,
                    unfocusedTextColor = theme.text,
                    cursorColor = theme.primary,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("new_file_name_input"),
              )

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = stringResource(R.string.editor_language_label),
                  style = MaterialTheme.typography.bodyMedium,
                  color = theme.textMuted,
                )
                CodeLanguage.entries.forEach { lang ->
                  val selected = newFileLanguage == lang
                  FilterChip(
                    selected = selected,
                    onClick = { newFileLanguage = lang },
                    label = {
                      Text(
                        text =
                          if (lang == CodeLanguage.PYTHON) stringResource(R.string.themes_lang_python)
                          else stringResource(R.string.themes_lang_c),
                      )
                    },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = theme.primary.copy(alpha = 0.22f),
                        selectedLabelColor = theme.primary,
                        labelColor = theme.textMuted,
                      ),
                    modifier = Modifier.testTag("new_file_lang_${lang.extension}"),
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.editor_folder_label),
                  style = MaterialTheme.typography.bodyMedium,
                  color = theme.textMuted,
                )
                FilterChip(
                  selected = selectedFolderId == null,
                  onClick = { selectedFolderId = null },
                  label = { Text(stringResource(R.string.editor_root_folder)) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = theme.accent.copy(alpha = 0.22f),
                      selectedLabelColor = theme.accent,
                      labelColor = theme.textMuted,
                    ),
                )
                folders.forEach { folder ->
                  FilterChip(
                    selected = selectedFolderId == folder.id,
                    onClick = { selectedFolderId = folder.id },
                    label = { Text(folder.name) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = theme.accent.copy(alpha = 0.22f),
                        selectedLabelColor = theme.accent,
                        labelColor = theme.textMuted,
                      ),
                  )
                }
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { createMode = ExplorerCreateMode.NONE }) {
                  Text(stringResource(R.string.editor_cancel_button), color = theme.textMuted)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                  onClick = {
                    val trimmed = newFileName.trim()
                    if (trimmed.isNotEmpty()) {
                      onCreateFile(selectedFolderId, trimmed, newFileLanguage)
                      newFileName = ""
                      createMode = ExplorerCreateMode.NONE
                    }
                  },
                  enabled = newFileName.trim().isNotEmpty(),
                  colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.background),
                  modifier = Modifier.testTag("confirm_create_file_btn"),
                ) {
                  Text(stringResource(R.string.editor_create_button))
                }
              }
            }
          }
        } else if (createMode == ExplorerCreateMode.NEW_FOLDER) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = theme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = newFolderName,
                onValueChange = { newFolderName = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.editor_folder_name_hint), color = theme.textMuted) },
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = theme.primary,
                    unfocusedBorderColor = theme.textMuted.copy(alpha = 0.4f),
                    focusedTextColor = theme.text,
                    unfocusedTextColor = theme.text,
                    cursorColor = theme.primary,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("new_folder_name_input"),
              )
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { createMode = ExplorerCreateMode.NONE }) {
                  Text(stringResource(R.string.editor_cancel_button), color = theme.textMuted)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                  onClick = {
                    val trimmed = newFolderName.trim()
                    if (trimmed.isNotEmpty()) {
                      onCreateFolder(trimmed)
                      newFolderName = ""
                      createMode = ExplorerCreateMode.NONE
                    }
                  },
                  enabled = newFolderName.trim().isNotEmpty(),
                  colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.background),
                  modifier = Modifier.testTag("confirm_create_folder_btn"),
                ) {
                  Text(stringResource(R.string.editor_create_button))
                }
              }
            }
          }
        }

        HorizontalDivider(color = theme.surfaceVariant)

        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val rootFiles = files.filter { it.folderId == null }
          if (rootFiles.isNotEmpty()) {
            item(key = "root_header") {
              FolderHeaderRow(
                title = stringResource(R.string.editor_root_folder),
                count = rootFiles.size,
              )
            }
            items(rootFiles, key = { "file_${it.id}" }) { file ->
              ExplorerFileRow(
                file = file,
                isActive = file.id == activeFileId,
                onClick = { onSelectFile(file) },
                onExport = { onExportFile(file) },
                onMoveToTrash = { onMoveFileToTrash(file) },
              )
            }
          }

          folders.forEach { folder ->
            val folderFiles = files.filter { it.folderId == folder.id }
            item(key = "folder_${folder.id}") {
              FolderHeaderRow(
                title = folder.name,
                count = folderFiles.size,
                folderId = folder.id,
                onStartRename = {
                  renamingFolderId = folder.id
                  renameFolderDraft = folder.name
                },
                onMoveToTrash = { onMoveFolderToTrash(folder) },
              )
            }
            if (renamingFolderId == folder.id) {
              item(key = "folder_rename_${folder.id}") {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = theme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedTextField(
                      value = renameFolderDraft,
                      onValueChange = { renameFolderDraft = it },
                      singleLine = true,
                      placeholder = { Text(stringResource(R.string.folder_rename_hint), color = theme.textMuted) },
                      colors =
                        OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = theme.primary,
                          unfocusedBorderColor = theme.textMuted.copy(alpha = 0.4f),
                          focusedTextColor = theme.text,
                          unfocusedTextColor = theme.text,
                          cursorColor = theme.primary,
                        ),
                      modifier = Modifier.weight(1f).testTag("rename_folder_input_${folder.id}"),
                    )
                    Button(
                      onClick = {
                        val trimmed = renameFolderDraft.trim()
                        if (trimmed.isNotEmpty()) {
                          onRenameFolder(folder.id, trimmed)
                          renamingFolderId = null
                        }
                      },
                      enabled = renameFolderDraft.trim().isNotEmpty(),
                      colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.background),
                      modifier = Modifier.testTag("confirm_rename_folder_${folder.id}"),
                    ) {
                      Text(stringResource(R.string.folder_save_button))
                    }
                  }
                }
              }
            }
            if (folderFiles.isEmpty()) {
              item(key = "folder_empty_${folder.id}") {
                Text(
                  text = stringResource(R.string.editor_empty_folder),
                  style = MaterialTheme.typography.bodyMedium,
                  color = theme.textMuted,
                  modifier = Modifier.padding(start = 28.dp, bottom = 4.dp),
                )
              }
            } else {
              items(folderFiles, key = { "file_${it.id}" }) { file ->
                ExplorerFileRow(
                  file = file,
                  isActive = file.id == activeFileId,
                  onClick = { onSelectFile(file) },
                  onExport = { onExportFile(file) },
                  onMoveToTrash = { onMoveFileToTrash(file) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FolderHeaderRow(
  title: String,
  count: Int,
  folderId: Long? = null,
  onStartRename: (() -> Unit)? = null,
  onMoveToTrash: (() -> Unit)? = null,
) {
  val theme = LocalAppTheme.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.Folder,
      contentDescription = stringResource(R.string.cd_folder_icon),
      tint = theme.accent,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = theme.text,
      modifier = Modifier.weight(1f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelMedium,
      color = theme.textMuted,
    )
    if (onStartRename != null && folderId != null) {
      IconButton(
        onClick = onStartRename,
        modifier = Modifier.size(40.dp).testTag("rename_folder_btn_$folderId"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = stringResource(R.string.folder_rename_action),
          tint = theme.textMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    }
    if (onMoveToTrash != null && folderId != null) {
      IconButton(
        onClick = onMoveToTrash,
        modifier = Modifier.size(40.dp).testTag("trash_folder_btn_$folderId"),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.folder_trash_action),
          tint = theme.textMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun ExplorerFileRow(
  file: CodeFileEntity,
  isActive: Boolean,
  onClick: () -> Unit,
  onExport: () -> Unit,
  onMoveToTrash: () -> Unit,
) {
  val theme = LocalAppTheme.current
  val badgeColor = if (file.codeLanguage == CodeLanguage.PYTHON) theme.primary else theme.accent
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (isActive) theme.primary.copy(alpha = 0.14f) else theme.surfaceVariant.copy(alpha = 0.7f),
    border = if (isActive) BorderStroke(1.dp, theme.primary) else null,
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .testTag("explorer_file_${file.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Description,
        contentDescription = stringResource(R.string.cd_file_icon),
        tint = badgeColor,
        modifier = Modifier.size(18.dp),
      )
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeColor.copy(alpha = 0.18f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = file.codeLanguage.extension.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = badgeColor,
        )
      }
      Text(
        text = file.name,
        style = MaterialTheme.typography.bodyLarge,
        color = theme.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (isActive) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = stringResource(R.string.themes_active_badge),
          tint = theme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(
        onClick = onExport,
        modifier = Modifier.size(44.dp).testTag("export_file_${file.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Share,
          contentDescription = stringResource(R.string.cd_export_code),
          tint = theme.accent,
          modifier = Modifier.size(18.dp),
        )
      }
      IconButton(
        onClick = onMoveToTrash,
        modifier = Modifier.size(44.dp).testTag("trash_file_${file.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.cd_move_to_trash),
          tint = theme.textMuted,
        )
      }
    }
  }
}

@Composable
fun SnippetsDialog(
  initialLanguage: CodeLanguage,
  onSelectSnippet: (CodeSnippet) -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalAppTheme.current
  var selectedLanguage by remember(initialLanguage) { mutableStateOf(initialLanguage) }
  val snippets = remember(selectedLanguage) { SnippetsCatalog.forLanguage(selectedLanguage) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = theme.surface,
      border = BorderStroke(1.dp, theme.surfaceVariant),
      modifier = Modifier.fillMaxWidth().padding(16.dp).widthIn(max = 540.dp).heightIn(max = 620.dp),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.editor_snippets_title),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("snippets_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.editor_cancel_button),
              tint = theme.textMuted,
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CodeLanguage.entries.forEach { lang ->
            FilterChip(
              selected = selectedLanguage == lang,
              onClick = { selectedLanguage = lang },
              label = {
                Text(
                  text =
                    if (lang == CodeLanguage.PYTHON) stringResource(R.string.themes_lang_python)
                    else stringResource(R.string.themes_lang_c),
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = theme.primary.copy(alpha = 0.22f),
                  selectedLabelColor = theme.primary,
                  labelColor = theme.textMuted,
                ),
            )
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(snippets, key = { it.id }) { snippet ->
            val highlighted =
              remember(snippet.id, snippet.code, theme) {
                CodeSyntaxHighlighter.highlight(snippet.code.trimEnd(), snippet.language, theme)
              }
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = theme.background,
              border = BorderStroke(1.dp, theme.surfaceVariant),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onSelectSnippet(snippet) }
                  .testTag("snippet_item_${snippet.id}"),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = stringResource(snippet.titleRes),
                  style = MaterialTheme.typography.titleMedium,
                  color = theme.primary,
                )
                Text(
                  text = highlighted,
                  fontFamily = CodeFontFamily,
                  fontSize = 12.sp,
                  lineHeight = 17.sp,
                )
              }
            }
          }
        }
      }
    }
  }
}
