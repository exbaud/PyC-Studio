package com.example.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.storage.CodeFileEntity
import com.example.storage.NoteEntity
import com.example.storage.NotesRepository
import com.example.storage.ProjectFolderEntity
import com.example.storage.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrashUiState(
  val trashedFolders: List<ProjectFolderEntity> = emptyList(),
  val trashedFiles: List<CodeFileEntity> = emptyList(),
  val trashedNotes: List<NoteEntity> = emptyList(),
  val showTrashDialog: Boolean = false,
  val showConfirmEmptyDialog: Boolean = false,
) {
  val totalCount: Int
    get() = trashedFolders.size + trashedFiles.size + trashedNotes.size
}

class TrashViewModel(
  private val workspaceRepository: WorkspaceRepository,
  private val notesRepository: NotesRepository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(TrashUiState())
  val uiState: StateFlow<TrashUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      combine(
        workspaceRepository.trashedFolders,
        workspaceRepository.trashedFiles,
        notesRepository.trashedNotes,
      ) { folders, files, notes ->
        Triple(folders, files, notes)
      }.collect { (folders, files, notes) ->
        _uiState.update {
          it.copy(
            trashedFolders = folders,
            trashedFiles = files,
            trashedNotes = notes,
          )
        }
      }
    }
  }

  fun openTrash() {
    _uiState.update { it.copy(showTrashDialog = true) }
  }

  fun closeTrash() {
    _uiState.update { it.copy(showTrashDialog = false, showConfirmEmptyDialog = false) }
  }

  fun restoreFolder(folderId: Long) {
    viewModelScope.launch { workspaceRepository.restoreFolderFromTrash(folderId) }
  }

  fun deleteFolderPermanently(folderId: Long) {
    viewModelScope.launch { workspaceRepository.deleteFolderPermanently(folderId) }
  }

  fun restoreFile(fileId: Long) {
    viewModelScope.launch { workspaceRepository.restoreFromTrash(fileId) }
  }

  fun deleteFilePermanently(file: CodeFileEntity) {
    viewModelScope.launch { workspaceRepository.deletePermanently(file) }
  }

  fun restoreNote(noteId: Long) {
    viewModelScope.launch { notesRepository.restoreFromTrash(noteId) }
  }

  fun deleteNotePermanently(noteId: Long) {
    viewModelScope.launch { notesRepository.deletePermanently(noteId) }
  }

  fun requestEmptyTrash() {
    if (_uiState.value.totalCount > 0) {
      _uiState.update { it.copy(showConfirmEmptyDialog = true) }
    }
  }

  fun cancelEmptyTrash() {
    _uiState.update { it.copy(showConfirmEmptyDialog = false) }
  }

  fun confirmEmptyTrash() {
    viewModelScope.launch {
      workspaceRepository.emptyTrash()
      notesRepository.emptyTrash()
      _uiState.update { it.copy(showConfirmEmptyDialog = false) }
    }
  }

  class Factory(
    private val workspaceRepository: WorkspaceRepository,
    private val notesRepository: NotesRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return TrashViewModel(
        workspaceRepository = workspaceRepository,
        notesRepository = notesRepository,
      ) as T
    }
  }
}
