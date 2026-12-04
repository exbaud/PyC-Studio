package com.example.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.NoteEntity
import com.example.theme.CodeFontFamily
import com.example.theme.LocalAppTheme

@Composable
fun NotesScreen(
  uiState: NotesUiState,
  onSelectSubTab: (NotesSubTab) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectTag: (String?) -> Unit,
  onSelectNote: (NoteEntity) -> Unit,
  onCloseDetail: () -> Unit,
  onCreateNewNote: (String) -> Unit,
  onSetEditMode: (Boolean) -> Unit,
  onTitleChange: (String) -> Unit,
  onTagsChange: (String) -> Unit,
  onMarkdownChange: (String) -> Unit,
  onSelectLinkedFile: (Long?) -> Unit,
  onOpenLinkedFileInEditor: (CodeFileEntity) -> Unit,
  onMoveNoteToTrash: (NoteEntity) -> Unit,
  onExportNoteMarkdown: (title: String, tagsCsv: String, markdown: String) -> Unit,
  onExportNotePdf: (title: String, tagsCsv: String, linkedFileName: String?, markdown: String) -> Unit,
  onSelectCheatSheetFilter: (CodeLanguage?) -> Unit,
  onRunCodeBlock: (String, CodeLanguage, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current

  Column(
    modifier = modifier.fillMaxSize().background(theme.background).padding(horizontal = 16.dp),
  ) {
    Spacer(modifier = Modifier.height(10.dp))
    NotesSubTabHeader(
      selectedTab = uiState.subTab,
      onSelectTab = onSelectSubTab,
    )
    Spacer(modifier = Modifier.height(10.dp))

    when (uiState.subTab) {
      NotesSubTab.MY_NOTES ->
        MyNotesPane(
          uiState = uiState,
          onSearchQueryChange = onSearchQueryChange,
          onSelectTag = onSelectTag,
          onSelectNote = onSelectNote,
          onCloseDetail = onCloseDetail,
          onCreateNewNote = onCreateNewNote,
          onSetEditMode = onSetEditMode,
          onTitleChange = onTitleChange,
          onTagsChange = onTagsChange,
          onMarkdownChange = onMarkdownChange,
          onSelectLinkedFile = onSelectLinkedFile,
          onOpenLinkedFileInEditor = onOpenLinkedFileInEditor,
          onMoveNoteToTrash = onMoveNoteToTrash,
          onExportNoteMarkdown = onExportNoteMarkdown,
          onExportNotePdf = onExportNotePdf,
          onRunCodeBlock = onRunCodeBlock,
          modifier = Modifier.weight(1f),
        )

      NotesSubTab.CHEAT_SHEETS ->
        CheatSheetsPane(
          selectedFilter = uiState.cheatSheetFilter,
          items = uiState.cheatSheets,
          onSelectFilter = onSelectCheatSheetFilter,
          onRunCodeBlock = onRunCodeBlock,
          modifier = Modifier.weight(1f),
        )
    }
  }
}

@Composable
private fun NotesSubTabHeader(
  selectedTab: NotesSubTab,
  onSelectTab: (NotesSubTab) -> Unit,
) {
  val theme = LocalAppTheme.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = theme.surface,
    border = BorderStroke(1.dp, theme.surfaceVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SubTabPill(
        label = stringResource(R.string.notes_tab_my_notes),
        icon = Icons.Rounded.EditNote,
        selected = selectedTab == NotesSubTab.MY_NOTES,
        onClick = { onSelectTab(NotesSubTab.MY_NOTES) },
        modifier = Modifier.weight(1f).testTag("notes_tab_my_notes"),
      )
      SubTabPill(
        label = stringResource(R.string.notes_tab_cheat_sheets),
        icon = Icons.AutoMirrored.Rounded.MenuBook,
        selected = selectedTab == NotesSubTab.CHEAT_SHEETS,
        onClick = { onSelectTab(NotesSubTab.CHEAT_SHEETS) },
        modifier = Modifier.weight(1f).testTag("notes_tab_cheat_sheets"),
      )
    }
  }
}

@Composable
private fun SubTabPill(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) theme.primary else theme.surface,
    modifier = modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) theme.background else theme.textMuted,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) theme.background else theme.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun MyNotesPane(
  uiState: NotesUiState,
  onSearchQueryChange: (String) -> Unit,
  onSelectTag: (String?) -> Unit,
  onSelectNote: (NoteEntity) -> Unit,
  onCloseDetail: () -> Unit,
  onCreateNewNote: (String) -> Unit,
  onSetEditMode: (Boolean) -> Unit,
  onTitleChange: (String) -> Unit,
  onTagsChange: (String) -> Unit,
  onMarkdownChange: (String) -> Unit,
  onSelectLinkedFile: (Long?) -> Unit,
  onOpenLinkedFileInEditor: (CodeFileEntity) -> Unit,
  onMoveNoteToTrash: (NoteEntity) -> Unit,
  onExportNoteMarkdown: (title: String, tagsCsv: String, markdown: String) -> Unit,
  onExportNotePdf: (title: String, tagsCsv: String, linkedFileName: String?, markdown: String) -> Unit,
  onRunCodeBlock: (String, CodeLanguage, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isWideLayout = maxWidth >= 840.dp

    if (isWideLayout) {
      Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        NotesListPane(
          uiState = uiState,
          onSearchQueryChange = onSearchQueryChange,
          onSelectTag = onSelectTag,
          onSelectNote = onSelectNote,
          onCreateNewNote = onCreateNewNote,
          modifier = Modifier.weight(0.38f).fillMaxHeight(),
        )
        Box(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
          val selected = uiState.selectedNote
          if (selected != null) {
            NoteDetailPane(
              uiState = uiState,
              selectedNote = selected,
              showBackButton = false,
              onBack = onCloseDetail,
              onSetEditMode = onSetEditMode,
              onTitleChange = onTitleChange,
              onTagsChange = onTagsChange,
              onMarkdownChange = onMarkdownChange,
              onSelectLinkedFile = onSelectLinkedFile,
              onOpenLinkedFileInEditor = onOpenLinkedFileInEditor,
              onMoveNoteToTrash = onMoveNoteToTrash,
              onExportNoteMarkdown = onExportNoteMarkdown,
              onExportNotePdf = onExportNotePdf,
              onRunCodeBlock = onRunCodeBlock,
            )
          } else {
            EmptyNoteSelectionState()
          }
        }
      }
    } else {
      val selected = uiState.selectedNote
      if (uiState.showDetailPane && selected != null) {
        BackHandler(onBack = onCloseDetail)
        NoteDetailPane(
          uiState = uiState,
          selectedNote = selected,
          showBackButton = true,
          onBack = onCloseDetail,
          onSetEditMode = onSetEditMode,
          onTitleChange = onTitleChange,
          onTagsChange = onTagsChange,
          onMarkdownChange = onMarkdownChange,
          onSelectLinkedFile = onSelectLinkedFile,
          onOpenLinkedFileInEditor = onOpenLinkedFileInEditor,
          onMoveNoteToTrash = onMoveNoteToTrash,
          onExportNoteMarkdown = onExportNoteMarkdown,
          onExportNotePdf = onExportNotePdf,
          onRunCodeBlock = onRunCodeBlock,
        )
      } else {
        NotesListPane(
          uiState = uiState,
          onSearchQueryChange = onSearchQueryChange,
          onSelectTag = onSelectTag,
          onSelectNote = onSelectNote,
          onCreateNewNote = onCreateNewNote,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun NotesListPane(
  uiState: NotesUiState,
  onSearchQueryChange: (String) -> Unit,
  onSelectTag: (String?) -> Unit,
  onSelectNote: (NoteEntity) -> Unit,
  onCreateNewNote: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val defaultNewTitle = stringResource(R.string.notes_default_new_title)
  val filesById = remember(uiState.linkedFiles) { uiState.linkedFiles.associateBy { it.id } }

  Column(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = onSearchQueryChange,
        singleLine = true,
        placeholder = {
          Text(
            text = stringResource(R.string.notes_search_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.cd_search_icon),
            tint = theme.textMuted,
          )
        },
        trailingIcon = {
          if (uiState.searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchQueryChange("") }) {
              Icon(
                imageVector = Icons.Rounded.Clear,
                contentDescription = stringResource(R.string.cd_clear_search),
                tint = theme.textMuted,
              )
            }
          }
        },
        colors = themedTextFieldColors(),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).testTag("notes_search_input"),
      )

      Button(
        onClick = { onCreateNewNote(defaultNewTitle) },
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = theme.primary,
            contentColor = theme.background,
          ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        modifier = Modifier.heightIn(min = 52.dp).testTag("notes_new_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.notes_new_button),
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.notes_new_button),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      }
    }

    if (uiState.availableTags.isNotEmpty()) {
      Spacer(modifier = Modifier.height(8.dp))
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        item {
          FilterChip(
            selected = uiState.selectedTag == null,
            onClick = { onSelectTag(null) },
            label = { Text(stringResource(R.string.notes_all_tags)) },
            colors = themedFilterChipColors(),
          )
        }
        items(uiState.availableTags, key = { it }) { tag ->
          FilterChip(
            selected = uiState.selectedTag == tag,
            onClick = { onSelectTag(tag) },
            label = { Text("#$tag") },
            colors = themedFilterChipColors(),
            modifier = Modifier.testTag("notes_tag_chip_$tag"),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (uiState.filteredNotes.isEmpty() && !uiState.isLoading) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = theme.surface,
        border = BorderStroke(1.dp, theme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.notes_empty_list),
          style = MaterialTheme.typography.bodyLarge,
          color = theme.textMuted,
          modifier = Modifier.padding(20.dp),
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
      ) {
        items(uiState.filteredNotes, key = { it.id }) { note ->
          val linkedFile = note.linkedFileId?.let { filesById[it] }
          val isSelected = uiState.selectedNote?.id == note.id
          NoteListCard(
            note = note,
            linkedFile = linkedFile,
            isSelected = isSelected,
            onClick = { onSelectNote(note) },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteListCard(
  note: NoteEntity,
  linkedFile: CodeFileEntity?,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val theme = LocalAppTheme.current
  val snippet =
    remember(note.markdownContent) {
      note.markdownContent
        .lineSequence()
        .map { it.trim().removePrefix("#").trim() }
        .firstOrNull { it.isNotEmpty() && !it.startsWith("```") }
        .orEmpty()
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (isSelected) theme.surfaceVariant.copy(alpha = 0.72f) else theme.surface,
    border = BorderStroke(1.dp, if (isSelected) theme.primary else theme.surfaceVariant),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag("note_card_${note.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = note.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = theme.text,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (linkedFile != null) {
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = theme.accent.copy(alpha = 0.16f),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Code,
                contentDescription = null,
                tint = theme.accent,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = linkedFile.name,
                style = MaterialTheme.typography.labelSmall,
                color = theme.accent,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
      }

      if (snippet.isNotEmpty()) {
        Text(
          text = snippet,
          style = MaterialTheme.typography.bodyMedium,
          color = theme.textMuted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (note.tags.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          note.tags.forEach { tag ->
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = theme.primary.copy(alpha = 0.14f),
            ) {
              Text(
                text = "#$tag",
                style = MaterialTheme.typography.labelSmall,
                color = theme.primary,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteDetailPane(
  uiState: NotesUiState,
  selectedNote: NoteEntity,
  showBackButton: Boolean,
  onBack: () -> Unit,
  onSetEditMode: (Boolean) -> Unit,
  onTitleChange: (String) -> Unit,
  onTagsChange: (String) -> Unit,
  onMarkdownChange: (String) -> Unit,
  onSelectLinkedFile: (Long?) -> Unit,
  onOpenLinkedFileInEditor: (CodeFileEntity) -> Unit,
  onMoveNoteToTrash: (NoteEntity) -> Unit,
  onExportNoteMarkdown: (title: String, tagsCsv: String, markdown: String) -> Unit,
  onExportNotePdf: (title: String, tagsCsv: String, linkedFileName: String?, markdown: String) -> Unit,
  onRunCodeBlock: (String, CodeLanguage, String) -> Unit,
) {
  val theme = LocalAppTheme.current
  var showFileMenu by remember { mutableStateOf(false) }
  var showExportMenu by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = theme.surface,
    border = BorderStroke(1.dp, theme.surfaceVariant),
    modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (showBackButton) {
            IconButton(
              onClick = onBack,
              modifier = Modifier.testTag("notes_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.notes_back_to_list),
                tint = theme.text,
              )
            }
          }

          Text(
            text =
              if (uiState.isSaving) {
                stringResource(R.string.editor_status_saving)
              } else {
                stringResource(R.string.editor_status_saved)
              },
            style = MaterialTheme.typography.labelMedium,
            color = if (uiState.isSaving) theme.accent else theme.textMuted,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FilterChip(
            selected = !uiState.isEditMode,
            onClick = { onSetEditMode(false) },
            label = { Text(stringResource(R.string.notes_mode_preview)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            colors = themedFilterChipColors(),
            modifier = Modifier.testTag("notes_mode_preview_chip"),
          )
          FilterChip(
            selected = uiState.isEditMode,
            onClick = { onSetEditMode(true) },
            label = { Text(stringResource(R.string.notes_mode_edit)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            colors = themedFilterChipColors(),
            modifier = Modifier.testTag("notes_mode_edit_chip"),
          )
          Box {
            IconButton(
              onClick = { showExportMenu = true },
              modifier = Modifier.testTag("note_export_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = stringResource(R.string.cd_export_note),
                tint = theme.accent,
              )
            }
            DropdownMenu(
              expanded = showExportMenu,
              onDismissRequest = { showExportMenu = false },
              containerColor = theme.surface,
            ) {
              val activeTitle = uiState.titleDraft.ifBlank { selectedNote.title }
              DropdownMenuItem(
                text = { Text(stringResource(R.string.export_markdown_action), color = theme.text) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = theme.primary,
                  )
                },
                onClick = {
                  showExportMenu = false
                  onExportNoteMarkdown(activeTitle, uiState.tagsDraft, uiState.markdownDraft)
                },
                modifier = Modifier.testTag("note_export_md_item"),
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.export_pdf_action), color = theme.text) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = theme.accent,
                  )
                },
                onClick = {
                  showExportMenu = false
                  onExportNotePdf(
                    activeTitle,
                    uiState.tagsDraft,
                    uiState.linkedFileForSelectedNote?.name,
                    uiState.markdownDraft,
                  )
                },
                modifier = Modifier.testTag("note_export_pdf_item"),
              )
            }
          }
          IconButton(
            onClick = { onMoveNoteToTrash(selectedNote) },
            modifier = Modifier.testTag("note_trash_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = stringResource(R.string.cd_note_delete),
              tint = theme.textMuted,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box {
          OutlinedButton(
            onClick = { showFileMenu = true },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, theme.surfaceVariant),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp).testTag("note_link_file_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Link,
              contentDescription = stringResource(R.string.cd_link_file),
              tint = theme.accent,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text =
                uiState.linkedFileForSelectedNote?.name
                  ?: stringResource(R.string.notes_no_linked_file),
              style = MaterialTheme.typography.labelLarge,
              color = theme.text,
            )
          }

          DropdownMenu(
            expanded = showFileMenu,
            onDismissRequest = { showFileMenu = false },
            containerColor = theme.surface,
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  text = stringResource(R.string.notes_no_linked_file),
                  color = theme.textMuted,
                )
              },
              onClick = {
                showFileMenu = false
                onSelectLinkedFile(null)
              },
            )
            uiState.linkedFiles.forEach { file ->
              DropdownMenuItem(
                text = {
                  Text(
                    text = file.name,
                    color = if (file.id == uiState.linkedFileIdDraft) theme.primary else theme.text,
                    fontWeight =
                      if (file.id == uiState.linkedFileIdDraft) FontWeight.SemiBold else FontWeight.Normal,
                  )
                },
                onClick = {
                  showFileMenu = false
                  onSelectLinkedFile(file.id)
                },
              )
            }
          }
        }

        val linked = uiState.linkedFileForSelectedNote
        if (linked != null) {
          TextButton(
            onClick = { onOpenLinkedFileInEditor(linked) },
            modifier = Modifier.heightIn(min = 42.dp).testTag("note_open_linked_file"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.notes_open_linked_file),
              color = theme.primary,
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      HorizontalDivider(color = theme.surfaceVariant, modifier = Modifier.padding(vertical = 8.dp))

      if (uiState.isEditMode) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = uiState.titleDraft,
            onValueChange = onTitleChange,
            singleLine = true,
            label = { Text(stringResource(R.string.notes_title_hint)) },
            colors = themedTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("note_title_input"),
          )

          OutlinedTextField(
            value = uiState.tagsDraft,
            onValueChange = onTagsChange,
            singleLine = true,
            label = { Text(stringResource(R.string.notes_tags_hint)) },
            colors = themedTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("note_tags_input"),
          )

          OutlinedTextField(
            value = uiState.markdownDraft,
            onValueChange = onMarkdownChange,
            placeholder = {
              Text(
                text = stringResource(R.string.notes_markdown_hint),
                color = theme.textMuted,
              )
            },
            textStyle =
              TextStyle(
                fontFamily = CodeFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = theme.text,
              ),
            colors = themedTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).testTag("note_markdown_input"),
          )
        }
      } else {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = uiState.titleDraft.ifBlank { selectedNote.title },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = theme.text,
          )

          val tags =
            remember(uiState.tagsDraft) {
              uiState.tagsDraft
                .split(',')
                .map { it.trim().removePrefix("#").lowercase() }
                .filter { it.isNotEmpty() }
                .distinct()
            }
          if (tags.isNotEmpty()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              tags.forEach { tag ->
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = theme.primary.copy(alpha = 0.14f),
                ) {
                  Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }

          MarkdownDocumentView(
            markdown = uiState.markdownDraft,
            onRunCodeBlock = { lang, code ->
              onRunCodeBlock(uiState.titleDraft.ifBlank { selectedNote.title }, lang, code)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyNoteSelectionState() {
  val theme = LocalAppTheme.current
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = theme.surface,
    border = BorderStroke(1.dp, theme.surfaceVariant),
    modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
        text = stringResource(R.string.notes_select_hint),
        style = MaterialTheme.typography.bodyLarge,
        color = theme.textMuted,
        modifier = Modifier.padding(24.dp),
      )
    }
  }
}

@Composable
private fun CheatSheetsPane(
  selectedFilter: CodeLanguage?,
  items: List<CheatSheetItem>,
  onSelectFilter: (CodeLanguage?) -> Unit,
  onRunCodeBlock: (String, CodeLanguage, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current

  Column(modifier = modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = selectedFilter == null,
        onClick = { onSelectFilter(null) },
        label = { Text(stringResource(R.string.notes_cheatsheet_all)) },
        colors = themedFilterChipColors(),
        modifier = Modifier.testTag("cs_filter_all"),
      )
      FilterChip(
        selected = selectedFilter == CodeLanguage.PYTHON,
        onClick = { onSelectFilter(CodeLanguage.PYTHON) },
        label = { Text(stringResource(R.string.themes_lang_python)) },
        colors = themedFilterChipColors(),
        modifier = Modifier.testTag("cs_filter_python"),
      )
      FilterChip(
        selected = selectedFilter == CodeLanguage.C,
        onClick = { onSelectFilter(CodeLanguage.C) },
        label = { Text(stringResource(R.string.themes_lang_c)) },
        colors = themedFilterChipColors(),
        modifier = Modifier.testTag("cs_filter_c"),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(bottom = 20.dp),
    ) {
      items(items, key = { it.id }) { item ->
        val title = stringResource(item.titleRes)
        val summary = stringResource(item.summaryRes)
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = theme.surface,
          border = BorderStroke(1.dp, theme.surfaceVariant),
          modifier = Modifier.fillMaxWidth().testTag("cheatsheet_card_${item.id}"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = theme.text,
            )
            Text(
              text = summary,
              style = MaterialTheme.typography.bodyMedium,
              color = theme.textMuted,
            )
            ExecutableCodeBlockCard(
              languageLabel = item.language.extension,
              codeLanguage = item.language,
              code = item.code,
              onRunClick = { onRunCodeBlock(title, item.language, item.code) },
              runButtonTextRes = R.string.notes_cheatsheet_run,
              testTagSuffix = item.id,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun themedTextFieldColors() =
  LocalAppTheme.current.let { theme ->
    OutlinedTextFieldDefaults.colors(
      focusedTextColor = theme.text,
      unfocusedTextColor = theme.text,
      focusedBorderColor = theme.primary,
      unfocusedBorderColor = theme.surfaceVariant,
      focusedContainerColor = theme.surface,
      unfocusedContainerColor = theme.surface,
      focusedLabelColor = theme.primary,
      unfocusedLabelColor = theme.textMuted,
      cursorColor = theme.primary,
    )
  }

@Composable
private fun themedFilterChipColors() =
  LocalAppTheme.current.let { theme ->
    FilterChipDefaults.filterChipColors(
      selectedContainerColor = theme.primary,
      selectedLabelColor = theme.background,
      selectedLeadingIconColor = theme.background,
      containerColor = theme.surface,
      labelColor = theme.text,
      iconColor = theme.textMuted,
    )
  }
