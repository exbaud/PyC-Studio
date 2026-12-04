package com.example.trash

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.storage.CodeFileEntity
import com.example.theme.LocalAppTheme

@Composable
fun TrashDialog(
  uiState: TrashUiState,
  onRestoreFolder: (Long) -> Unit,
  onDeleteFolderPermanently: (Long) -> Unit,
  onRestoreFile: (Long) -> Unit,
  onDeleteFilePermanently: (CodeFileEntity) -> Unit,
  onRestoreNote: (Long) -> Unit,
  onDeleteNotePermanently: (Long) -> Unit,
  onRequestEmptyTrash: () -> Unit,
  onCancelEmptyTrash: () -> Unit,
  onConfirmEmptyTrash: () -> Unit,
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
      modifier = Modifier.fillMaxWidth().padding(16.dp).widthIn(max = 540.dp).heightIn(max = 640.dp),
    ) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.trash_title),
            style = MaterialTheme.typography.titleLarge,
            color = theme.text,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("trash_close_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.editor_cancel_button),
              tint = theme.textMuted,
            )
          }
        }

        if (uiState.totalCount > 0) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.trash_summary_count, uiState.totalCount),
              style = MaterialTheme.typography.bodyMedium,
              color = theme.textMuted,
            )
            TextButton(
              onClick = onRequestEmptyTrash,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.testTag("trash_empty_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.trash_empty_action),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        HorizontalDivider(color = theme.surfaceVariant)

        if (uiState.totalCount == 0) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.trash_empty_state),
              style = MaterialTheme.typography.bodyLarge,
              color = theme.textMuted,
              modifier = Modifier.testTag("trash_empty_state_text"),
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (uiState.trashedFolders.isNotEmpty()) {
              item(key = "section_folders") {
                TrashSectionHeader(title = stringResource(R.string.trash_section_folders))
              }
              items(uiState.trashedFolders, key = { "folder_${it.id}" }) { folder ->
                TrashItemRow(
                  icon = Icons.Outlined.Folder,
                  title = folder.name,
                  subtitle = null,
                  onRestore = { onRestoreFolder(folder.id) },
                  onDeleteForever = { onDeleteFolderPermanently(folder.id) },
                  tagPrefix = "trash_folder_${folder.id}",
                )
              }
            }

            if (uiState.trashedFiles.isNotEmpty()) {
              item(key = "section_files") {
                TrashSectionHeader(title = stringResource(R.string.trash_section_files))
              }
              items(uiState.trashedFiles, key = { "file_${it.id}" }) { file ->
                TrashItemRow(
                  icon = Icons.Outlined.Description,
                  title = file.name,
                  subtitle = file.codeLanguage.extension.uppercase(),
                  onRestore = { onRestoreFile(file.id) },
                  onDeleteForever = { onDeleteFilePermanently(file) },
                  tagPrefix = "trash_code_${file.id}",
                )
              }
            }

            if (uiState.trashedNotes.isNotEmpty()) {
              item(key = "section_notes") {
                TrashSectionHeader(title = stringResource(R.string.trash_section_notes))
              }
              items(uiState.trashedNotes, key = { "note_${it.id}" }) { note ->
                TrashItemRow(
                  icon = Icons.Outlined.EditNote,
                  title = note.title,
                  subtitle = note.tags.take(3).joinToString(" ") { "#$it" }.ifEmpty { null },
                  onRestore = { onRestoreNote(note.id) },
                  onDeleteForever = { onDeleteNotePermanently(note.id) },
                  tagPrefix = "trash_note_${note.id}",
                )
              }
            }
          }
        }
      }
    }
  }

  if (uiState.showConfirmEmptyDialog) {
    AlertDialog(
      onDismissRequest = onCancelEmptyTrash,
      containerColor = theme.surface,
      title = {
        Text(
          text = stringResource(R.string.trash_empty_confirm_title),
          color = theme.text,
        )
      },
      text = {
        Text(
          text = stringResource(R.string.trash_empty_confirm_body),
          color = theme.textMuted,
        )
      },
      confirmButton = {
        Button(
          onClick = onConfirmEmptyTrash,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          modifier = Modifier.testTag("trash_confirm_empty_button"),
        ) {
          Text(stringResource(R.string.trash_confirm_button))
        }
      },
      dismissButton = {
        TextButton(onClick = onCancelEmptyTrash) {
          Text(stringResource(R.string.editor_cancel_button), color = theme.textMuted)
        }
      },
    )
  }
}

@Composable
private fun TrashSectionHeader(title: String) {
  val theme = LocalAppTheme.current
  Spacer(modifier = Modifier.height(4.dp))
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold,
    color = theme.primary,
  )
}

@Composable
private fun TrashItemRow(
  icon: ImageVector,
  title: String,
  subtitle: String?,
  onRestore: () -> Unit,
  onDeleteForever: () -> Unit,
  tagPrefix: String,
) {
  val theme = LocalAppTheme.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = theme.surfaceVariant.copy(alpha = 0.65f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = theme.accent,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge,
          color = theme.text,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = theme.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(
        onClick = onRestore,
        modifier = Modifier.size(48.dp).testTag("${tagPrefix}_restore"),
      ) {
        Icon(
          imageVector = Icons.Rounded.RestoreFromTrash,
          contentDescription = stringResource(R.string.trash_restore_button),
          tint = theme.primary,
        )
      }
      IconButton(
        onClick = onDeleteForever,
        modifier = Modifier.size(48.dp).testTag("${tagPrefix}_delete"),
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteForever,
          contentDescription = stringResource(R.string.trash_delete_forever_button),
          tint = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
