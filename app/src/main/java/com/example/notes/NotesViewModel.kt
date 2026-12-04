package com.example.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.NoteEntity
import com.example.storage.NotesRepository
import com.example.storage.WorkspaceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NotesSubTab {
  MY_NOTES,
  CHEAT_SHEETS,
}

data class NotesUiState(
  val subTab: NotesSubTab = NotesSubTab.MY_NOTES,
  val notes: List<NoteEntity> = emptyList(),
  val filteredNotes: List<NoteEntity> = emptyList(),
  val availableTags: List<String> = emptyList(),
  val selectedTag: String? = null,
  val searchQuery: String = "",
  val linkedFiles: List<CodeFileEntity> = emptyList(),
  val selectedNote: NoteEntity? = null,
  val showDetailPane: Boolean = false,
  val isEditMode: Boolean = false,
  val titleDraft: String = "",
  val tagsDraft: String = "",
  val markdownDraft: String = "",
  val linkedFileIdDraft: Long? = null,
  val cheatSheetFilter: CodeLanguage? = null,
  val cheatSheets: List<CheatSheetItem> = CheatSheetsCatalog.items,
  val isSaving: Boolean = false,
  val isDirty: Boolean = false,
  val isLoading: Boolean = true,
) {
  val linkedFileForSelectedNote: CodeFileEntity?
    get() = linkedFileIdDraft?.let { id -> linkedFiles.firstOrNull { it.id == id } }
}

class NotesViewModel(
  private val notesRepository: NotesRepository,
  private val workspaceRepository: WorkspaceRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(NotesUiState())
  val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

  private var autoSaveJob: Job? = null

  init {
    viewModelScope.launch {
      workspaceRepository.ensureStarterWorkspace()
      notesRepository.ensureStarterNotes()
      combine(
        notesRepository.activeNotes,
        workspaceRepository.activeFiles,
      ) { notes, files -> notes to files }
        .collect { (notes, files) ->
          _uiState.update { state ->
            val availableTags = notes.flatMap { it.tags }.distinct().sorted()
            val selectedTag = state.selectedTag?.takeIf { it in availableTags }
            val currentSelected = state.selectedNote
            val matchedSelected =
              currentSelected?.let { current -> notes.firstOrNull { it.id == current.id } }
                ?: if (currentSelected == null) notes.firstOrNull() else null

            val showDetail =
              if (matchedSelected == null) {
                false
              } else {
                state.showDetailPane
              }

            val shouldLoadDrafts =
              matchedSelected != null &&
                (state.selectedNote?.id != matchedSelected.id || !state.isDirty)

            val nextState =
              if (matchedSelected == null) {
                state.copy(
                  notes = notes,
                  linkedFiles = files,
                  availableTags = availableTags,
                  selectedTag = selectedTag,
                  selectedNote = null,
                  showDetailPane = showDetail,
                  titleDraft = "",
                  tagsDraft = "",
                  markdownDraft = "",
                  linkedFileIdDraft = null,
                  isLoading = false,
                )
              } else {
                state.copy(
                  notes = notes,
                  linkedFiles = files,
                  availableTags = availableTags,
                  selectedTag = selectedTag,
                  selectedNote = matchedSelected,
                  showDetailPane = showDetail,
                  titleDraft = if (shouldLoadDrafts) matchedSelected.title else state.titleDraft,
                  tagsDraft = if (shouldLoadDrafts) matchedSelected.tagsCsv else state.tagsDraft,
                  markdownDraft = if (shouldLoadDrafts) matchedSelected.markdownContent else state.markdownDraft,
                  linkedFileIdDraft =
                    if (shouldLoadDrafts) {
                      matchedSelected.linkedFileId?.takeIf { id -> files.any { f -> f.id == id } }
                    } else {
                      state.linkedFileIdDraft
                    },
                  isLoading = false,
                )
              }

            nextState.copy(
              filteredNotes =
                filterNotes(
                  notes = notes,
                  files = files,
                  query = nextState.searchQuery,
                  selectedTag = nextState.selectedTag,
                ),
            )
          }
        }
    }
  }

  fun setSubTab(tab: NotesSubTab) {
    _uiState.update { it.copy(subTab = tab) }
  }

  fun setCheatSheetLanguageFilter(language: CodeLanguage?) {
    _uiState.update {
      it.copy(
        cheatSheetFilter = language,
        cheatSheets = CheatSheetsCatalog.filter(language),
      )
    }
  }

  fun setSearchQuery(query: String) {
    _uiState.update { state ->
      state.copy(
        searchQuery = query,
        filteredNotes =
          filterNotes(
            notes = state.notes,
            files = state.linkedFiles,
            query = query,
            selectedTag = state.selectedTag,
          ),
      )
    }
  }

  fun selectTag(tag: String?) {
    _uiState.update { state ->
      val nextTag = if (state.selectedTag == tag) null else tag
      state.copy(
        selectedTag = nextTag,
        filteredNotes =
          filterNotes(
            notes = state.notes,
            files = state.linkedFiles,
            query = state.searchQuery,
            selectedTag = nextTag,
          ),
      )
    }
  }

  fun selectNote(note: NoteEntity) {
    viewModelScope.launch {
      flushPendingSave()
      _uiState.update { state ->
        state.copy(
          selectedNote = note,
          showDetailPane = true,
          isEditMode = false,
          titleDraft = note.title,
          tagsDraft = note.tagsCsv,
          markdownDraft = note.markdownContent,
          linkedFileIdDraft = note.linkedFileId?.takeIf { id -> state.linkedFiles.any { f -> f.id == id } },
          isDirty = false,
          isSaving = false,
        )
      }
    }
  }

  fun closeDetailPane() {
    viewModelScope.launch {
      flushPendingSave()
      _uiState.update { it.copy(showDetailPane = false) }
    }
  }

  fun setEditMode(editMode: Boolean) {
    if (!editMode) {
      viewModelScope.launch { flushPendingSave() }
    }
    _uiState.update { it.copy(isEditMode = editMode) }
  }

  fun createNewNote(defaultTitle: String) {
    viewModelScope.launch {
      flushPendingSave()
      val created =
        notesRepository.createNote(
          title = defaultTitle,
          markdownContent = "# $defaultTitle\n\n",
          tagsCsv = "",
          linkedFileId = null,
        )
      _uiState.update {
        it.copy(
          selectedNote = created,
          showDetailPane = true,
          isEditMode = true,
          titleDraft = created.title,
          tagsDraft = created.tagsCsv,
          markdownDraft = created.markdownContent,
          linkedFileIdDraft = created.linkedFileId,
          isDirty = false,
          isSaving = false,
        )
      }
    }
  }

  fun updateTitleDraft(title: String) {
    if (_uiState.value.selectedNote == null) return
    _uiState.update { it.copy(titleDraft = title, isDirty = true, isSaving = true) }
    scheduleDebouncedSave()
  }

  fun updateTagsDraft(tagsCsv: String) {
    if (_uiState.value.selectedNote == null) return
    _uiState.update { it.copy(tagsDraft = tagsCsv, isDirty = true, isSaving = true) }
    scheduleDebouncedSave()
  }

  fun updateMarkdownDraft(markdown: String) {
    if (_uiState.value.selectedNote == null) return
    _uiState.update { it.copy(markdownDraft = markdown, isDirty = true, isSaving = true) }
    scheduleDebouncedSave()
  }

  fun updateLinkedFile(fileId: Long?) {
    if (_uiState.value.selectedNote == null) return
    _uiState.update { it.copy(linkedFileIdDraft = fileId, isDirty = true, isSaving = true) }
    viewModelScope.launch {
      flushPendingSave()
    }
  }

  fun moveNoteToTrash(note: NoteEntity) {
    viewModelScope.launch {
      if (_uiState.value.selectedNote?.id == note.id) {
        autoSaveJob?.cancel()
        _uiState.update {
          it.copy(
            isDirty = false,
            isSaving = false,
            showDetailPane = false,
          )
        }
      }
      notesRepository.moveToTrash(note.id)
    }
  }

  private fun scheduleDebouncedSave() {
    autoSaveJob?.cancel()
    autoSaveJob =
      viewModelScope.launch {
        delay(450L)
        persistCurrentDraft()
      }
  }

  suspend fun flushPendingSave() {
    autoSaveJob?.cancel()
    if (_uiState.value.isDirty) {
      persistCurrentDraft()
    }
  }

  private suspend fun persistCurrentDraft() {
    val state = _uiState.value
    val selected = state.selectedNote ?: return
    val updatedTitle = state.titleDraft.trim().ifEmpty { selected.title }
    val updatedTags = NotesRepository.normalizeTagsCsv(state.tagsDraft)
    val updatedMarkdown = state.markdownDraft
    val updatedLinkedFileId = state.linkedFileIdDraft

    _uiState.update { it.copy(isSaving = true) }
    val saved =
      notesRepository.saveNote(
        selected.copy(
          title = updatedTitle,
          tagsCsv = updatedTags,
          markdownContent = updatedMarkdown,
          linkedFileId = updatedLinkedFileId,
        ),
      )

    _uiState.update { current ->
      val stillSame = current.selectedNote?.id == saved.id
      val changedDuringWrite =
        stillSame &&
          (current.titleDraft != state.titleDraft ||
            current.tagsDraft != state.tagsDraft ||
            current.markdownDraft != state.markdownDraft ||
            current.linkedFileIdDraft != state.linkedFileIdDraft)
      current.copy(
        selectedNote = if (stillSame) saved else current.selectedNote,
        isSaving = changedDuringWrite,
        isDirty = changedDuringWrite,
      )
    }
  }

  private fun filterNotes(
    notes: List<NoteEntity>,
    files: List<CodeFileEntity>,
    query: String,
    selectedTag: String?,
  ): List<NoteEntity> {
    val cleanQuery = query.trim().removePrefix("#").lowercase()
    val filesById = files.associateBy { it.id }

    return notes.filter { note ->
      val matchesTag = selectedTag == null || selectedTag in note.tags
      if (!matchesTag) return@filter false
      if (cleanQuery.isEmpty()) return@filter true

      val linkedFileName = note.linkedFileId?.let { filesById[it]?.name.orEmpty() }.orEmpty()
      note.title.lowercase().contains(cleanQuery) ||
        note.markdownContent.lowercase().contains(cleanQuery) ||
        note.tags.any { it.contains(cleanQuery) } ||
        linkedFileName.lowercase().contains(cleanQuery)
    }
  }

  class Factory(
    private val notesRepository: NotesRepository,
    private val workspaceRepository: WorkspaceRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return NotesViewModel(
        notesRepository = notesRepository,
        workspaceRepository = workspaceRepository,
      ) as T
    }
  }
}
