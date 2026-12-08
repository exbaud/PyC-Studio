package com.example.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.ProjectFolderEntity
import com.example.storage.WorkspaceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
  val folders: List<ProjectFolderEntity> = emptyList(),
  val files: List<CodeFileEntity> = emptyList(),
  val activeFile: CodeFileEntity? = null,
  val textFieldValue: TextFieldValue = TextFieldValue(""),
  val cursorLine: Int = 1,
  val cursorColumn: Int = 1,
  val suggestions: List<String> = emptyList(),
  val shortcuts: List<EditorShortcut> = EditorShortcutsRepository.DEFAULT_SHORTCUTS,
  val isSaving: Boolean = false,
  val isDirty: Boolean = false,
  val isLoading: Boolean = true,
  val showExplorerDialog: Boolean = false,
  val showSnippetsDialog: Boolean = false,
  val showShortcutsDialog: Boolean = false,
)

class EditorViewModel(
  private val workspaceRepository: WorkspaceRepository,
  private val shortcutsRepository: EditorShortcutsRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private var autoSaveJob: Job? = null

  init {
    shortcutsRepository?.let { repo ->
      viewModelScope.launch {
        repo.shortcuts.collect { items ->
          _uiState.update { it.copy(shortcuts = items) }
        }
      }
    }

    viewModelScope.launch {
      workspaceRepository.ensureStarterWorkspace()
      combine(
        workspaceRepository.activeFolders,
        workspaceRepository.activeFiles,
      ) { folders, files -> folders to files }
        .collect { (folders, files) ->
          val currentActive = _uiState.value.activeFile
          val matchingActive = currentActive?.let { active -> files.firstOrNull { it.id == active.id } }

          _uiState.update { state ->
            state.copy(
              folders = folders,
              files = files,
              activeFile = matchingActive ?: state.activeFile?.takeIf { files.any { f -> f.id == it.id } },
              isLoading = false,
            )
          }

          if (matchingActive == null && files.isNotEmpty()) {
            loadFileIntoEditor(files.first())
          } else if (files.isEmpty()) {
            autoSaveJob?.cancel()
            _uiState.update {
              it.copy(
                activeFile = null,
                textFieldValue = TextFieldValue(""),
                cursorLine = 1,
                cursorColumn = 1,
                suggestions = emptyList(),
                isSaving = false,
                isDirty = false,
              )
            }
          }
        }
    }
  }

  private suspend fun loadFileIntoEditor(file: CodeFileEntity) {
    val content = workspaceRepository.readContent(file)
    val initialValue = TextFieldValue(text = content, selection = TextRange(0))
    _uiState.update {
      it.copy(
        activeFile = file,
        textFieldValue = initialValue,
        cursorLine = 1,
        cursorColumn = 1,
        suggestions = emptyList(),
        isSaving = false,
        isDirty = false,
        isLoading = false,
      )
    }
  }

  fun onCodeChange(newValue: TextFieldValue) {
    val current = _uiState.value
    val active = current.activeFile ?: return
    val smartValue =
      CodeEditorSmartBehavior.onValueChange(
        oldValue = current.textFieldValue,
        newValue = newValue,
        language = active.codeLanguage,
      )
    applyEditorValue(smartValue, active.codeLanguage, markDirty = smartValue.text != current.textFieldValue.text)
  }

  fun onSymbolClick(symbol: String) {
    val current = _uiState.value
    val active = current.activeFile ?: return
    val updated = CodeEditorSmartBehavior.insertSymbol(current.textFieldValue, symbol)
    applyEditorValue(updated, active.codeLanguage, markDirty = true)
  }

  fun onSuggestionClick(suggestion: String) {
    val current = _uiState.value
    val active = current.activeFile ?: return
    val updated = CodeEditorSmartBehavior.applySuggestion(current.textFieldValue, suggestion)
    applyEditorValue(updated, active.codeLanguage, markDirty = true)
  }

  fun onInsertSnippet(snippet: CodeSnippet) {
    val current = _uiState.value
    val active = current.activeFile ?: return
    val updated = CodeEditorSmartBehavior.insertSnippet(current.textFieldValue, snippet.code)
    applyEditorValue(updated, active.codeLanguage, markDirty = true)
    _uiState.update { it.copy(showSnippetsDialog = false) }
  }

  private fun applyEditorValue(
    newValue: TextFieldValue,
    language: CodeLanguage,
    markDirty: Boolean,
  ) {
    val (line, col) =
      CodeEditorSmartBehavior.computeCursorLineAndColumn(
        text = newValue.text,
        cursorOffset = newValue.selection.start,
      )
    val suggestions =
      if (newValue.selection.collapsed) {
        CodeEditorSmartBehavior.autocompleteSuggestions(
          text = newValue.text,
          cursorOffset = newValue.selection.start,
          language = language,
        )
      } else {
        emptyList()
      }

    _uiState.update {
      it.copy(
        textFieldValue = newValue,
        cursorLine = line,
        cursorColumn = col,
        suggestions = suggestions,
        isDirty = it.isDirty || markDirty,
        isSaving = if (markDirty) true else it.isSaving,
      )
    }

    if (markDirty) {
      scheduleDebouncedSave()
    }
  }

  private fun scheduleDebouncedSave() {
    autoSaveJob?.cancel()
    autoSaveJob =
      viewModelScope.launch {
        delay(450L)
        persistCurrentBuffer()
      }
  }

  suspend fun flushPendingSave() {
    autoSaveJob?.cancel()
    if (_uiState.value.isDirty) {
      persistCurrentBuffer()
    }
  }

  private suspend fun persistCurrentBuffer() {
    val file = _uiState.value.activeFile ?: return
    val textToSave = _uiState.value.textFieldValue.text
    _uiState.update { it.copy(isSaving = true) }
    val saved = workspaceRepository.saveContent(file, textToSave)
    _uiState.update { state ->
      val stillSame = state.activeFile?.id == saved.id
      val bufferChangedDuringWrite = stillSame && state.textFieldValue.text != textToSave
      state.copy(
        activeFile = if (stillSame) saved else state.activeFile,
        isSaving = bufferChangedDuringWrite,
        isDirty = bufferChangedDuringWrite,
      )
    }
  }

  fun selectFile(file: CodeFileEntity) {
    viewModelScope.launch {
      flushPendingSave()
      _uiState.update { it.copy(showExplorerDialog = false) }
      loadFileIntoEditor(file)
    }
  }

  fun createFile(folderId: Long?, name: String, language: CodeLanguage) {
    viewModelScope.launch {
      flushPendingSave()
      val created = workspaceRepository.createFile(folderId = folderId, rawName = name, language = language)
      _uiState.update { it.copy(showExplorerDialog = false) }
      loadFileIntoEditor(created)
    }
  }

  fun createFolder(name: String) {
    viewModelScope.launch {
      workspaceRepository.createFolder(name)
    }
  }

  fun renameFolder(folderId: Long, newName: String) {
    viewModelScope.launch {
      workspaceRepository.renameFolder(folderId, newName)
    }
  }

  fun moveFolderToTrash(folderId: Long) {
    viewModelScope.launch {
      workspaceRepository.moveFolderToTrash(folderId)
    }
  }

  fun moveFileToTrash(file: CodeFileEntity) {
    viewModelScope.launch {
      if (_uiState.value.activeFile?.id == file.id) {
        autoSaveJob?.cancel()
        _uiState.update { it.copy(isDirty = false, isSaving = false) }
      }
      workspaceRepository.moveToTrash(file.id)
    }
  }

  fun setExplorerVisible(visible: Boolean) {
    _uiState.update { it.copy(showExplorerDialog = visible) }
  }

  fun setSnippetsVisible(visible: Boolean) {
    _uiState.update { it.copy(showSnippetsDialog = visible) }
  }

  fun setShortcutsDialogVisible(visible: Boolean) {
    _uiState.update { it.copy(showShortcutsDialog = visible) }
  }

  fun onShortcutClick(shortcut: EditorShortcut) {
    onSymbolClick(shortcut.insertText)
  }

  fun addCustomShortcut(label: String, insertText: String) {
    val repo = shortcutsRepository ?: return
    viewModelScope.launch {
      repo.addShortcut(label = label, insertText = insertText)
    }
  }

  fun removeShortcut(id: String) {
    val repo = shortcutsRepository ?: return
    viewModelScope.launch {
      repo.removeShortcut(id)
    }
  }

  fun moveShortcut(id: String, delta: Int) {
    val repo = shortcutsRepository ?: return
    viewModelScope.launch {
      repo.moveShortcut(id, delta)
    }
  }

  fun resetShortcuts() {
    val repo = shortcutsRepository ?: return
    viewModelScope.launch {
      repo.resetToDefaults()
    }
  }

  fun prepareForRun(onReady: (CodeFileEntity, String) -> Unit) {
    val file = _uiState.value.activeFile ?: return
    val code = _uiState.value.textFieldValue.text
    viewModelScope.launch {
      flushPendingSave()
      onReady(file, code)
    }
  }

  fun prepareForExport(file: CodeFileEntity? = _uiState.value.activeFile, onReady: (CodeFileEntity, String) -> Unit) {
    val target = file ?: return
    viewModelScope.launch {
      flushPendingSave()
      val content =
        if (_uiState.value.activeFile?.id == target.id) {
          _uiState.value.textFieldValue.text
        } else {
          workspaceRepository.readContent(target)
        }
      onReady(target, content)
    }
  }

  class Factory(
    private val workspaceRepository: WorkspaceRepository,
    private val shortcutsRepository: EditorShortcutsRepository? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return EditorViewModel(workspaceRepository, shortcutsRepository) as T
    }
  }
}
