package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.editor.EditorViewModel
import com.example.notes.NotesViewModel
import com.example.runner.RunnerViewModel
import com.example.splash.AnimatedSplashScreen
import com.example.storage.NotesRepository
import com.example.theme.LocalAppTheme
import com.example.theme.PyCStudioTheme
import com.example.trash.TrashViewModel
import com.example.ui.CatalogUiState
import com.example.ui.MainViewModel
import com.example.ui.PyCStudioRootScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val container = (application as PyCStudioApp).container

    setContent {
      val mainViewModel: MainViewModel =
        viewModel(
          factory =
            MainViewModel.Factory(
              languageRepository = container.languageRepository,
              splashAssetsRepository = container.splashAssetsRepository,
              themeRepository = container.themeRepository,
            ),
        )
      val editorViewModel: EditorViewModel =
        viewModel(
          factory =
            EditorViewModel.Factory(
              workspaceRepository = container.workspaceRepository,
              shortcutsRepository = container.editorShortcutsRepository,
            ),
        )
      val runnerViewModel: RunnerViewModel =
        viewModel(
          factory =
            RunnerViewModel.Factory(
              pythonRunner = container.pythonRunnerEngine,
              cRunner = container.cRunnerEngine,
              preferencesRepository = container.runnerPreferencesRepository,
              workspaceRootDir = container.workspaceRootDir,
            ),
        )
      val notesViewModel: NotesViewModel =
        viewModel(
          factory =
            NotesViewModel.Factory(
              notesRepository = container.notesRepository,
              workspaceRepository = container.workspaceRepository,
            ),
        )
      val trashViewModel: TrashViewModel =
        viewModel(
          factory =
            TrashViewModel.Factory(
              workspaceRepository = container.workspaceRepository,
              notesRepository = container.notesRepository,
            ),
        )
      val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
      val editorUiState by editorViewModel.uiState.collectAsStateWithLifecycle()
      val runnerUiState by runnerViewModel.uiState.collectAsStateWithLifecycle()
      val notesUiState by notesViewModel.uiState.collectAsStateWithLifecycle()
      val trashUiState by trashViewModel.uiState.collectAsStateWithLifecycle()

      val baseContext = LocalContext.current
      val localizedContext =
        remember(baseContext, uiState.language) {
          container.languageRepository.createLocalizedContext(baseContext, uiState.language)
        }
      val coroutineScope = rememberCoroutineScope()

      LaunchedEffect(uiState.language) {
        mainViewModel.reloadCatalog(localizedContext)
      }

      LaunchedEffect(editorUiState.activeFile?.id, editorUiState.textFieldValue.text) {
        val active = editorUiState.activeFile
        if (active != null) {
          runnerViewModel.syncActiveTarget(
            fileName = active.name,
            language = active.codeLanguage,
            code = editorUiState.textFieldValue.text,
          )
        }
      }

      CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
      ) {
        PyCStudioTheme(appTheme = uiState.activeTheme) {
          val theme = LocalAppTheme.current
          Box(modifier = Modifier.fillMaxSize().background(theme.background)) {
            PyCStudioRootScreen(
              uiState = uiState,
              editorUiState = editorUiState,
              runnerUiState = runnerUiState,
              notesUiState = notesUiState,
              trashUiState = trashUiState,
              bitmapCache = container.assetBitmapCache,
              onSearchQueryChange = mainViewModel::onSearchQueryChange,
              onRetryCatalog = { mainViewModel.reloadCatalog(localizedContext) },
              onSelectLanguage = mainViewModel::setLanguage,
              onThemeCardClick = mainViewModel::onThemeCardClick,
              onRandomThemeClick = mainViewModel::onRandomThemeClick,
              onApplyThemePreview = mainViewModel::onApplyPreview,
              onDismissThemePreview = mainViewModel::onDismissPreview,
              onEditorCodeChange = editorViewModel::onCodeChange,
              onEditorShortcutClick = editorViewModel::onShortcutClick,
              onEditorSuggestionClick = editorViewModel::onSuggestionClick,
              onOpenExplorer = { editorViewModel.setExplorerVisible(true) },
              onCloseExplorer = { editorViewModel.setExplorerVisible(false) },
              onOpenSnippets = { editorViewModel.setSnippetsVisible(true) },
              onCloseSnippets = { editorViewModel.setSnippetsVisible(false) },
              onOpenShortcutsDialog = { editorViewModel.setShortcutsDialogVisible(true) },
              onCloseShortcutsDialog = { editorViewModel.setShortcutsDialogVisible(false) },
              onAddCustomShortcut = editorViewModel::addCustomShortcut,
              onRemoveShortcut = editorViewModel::removeShortcut,
              onMoveShortcut = editorViewModel::moveShortcut,
              onResetShortcuts = editorViewModel::resetShortcuts,
              onSelectFile = editorViewModel::selectFile,
              onCreateFile = editorViewModel::createFile,
              onCreateFolder = editorViewModel::createFolder,
              onRenameFolder = editorViewModel::renameFolder,
              onMoveFolderToTrash = { folder -> editorViewModel.moveFolderToTrash(folder.id) },
              onMoveFileToTrash = editorViewModel::moveFileToTrash,
              onExportActiveFile = {
                editorViewModel.prepareForExport { file, content ->
                  coroutineScope.launch {
                    val exported =
                      withContext(Dispatchers.IO) {
                        container.exportManager.createCodeExportFile(file.name, content, file.codeLanguage)
                      }
                    val ok =
                      container.exportManager.shareFile(
                        launcherContext = this@MainActivity,
                        file = exported,
                        mimeType = "text/plain",
                        chooserTitle = localizedContext.getString(R.string.export_code_chooser),
                      )
                    if (!ok) {
                      Toast.makeText(localizedContext, R.string.export_error_toast, Toast.LENGTH_SHORT).show()
                    }
                  }
                }
              },
              onExportExplorerFile = { targetFile ->
                editorViewModel.prepareForExport(targetFile) { file, content ->
                  coroutineScope.launch {
                    val exported =
                      withContext(Dispatchers.IO) {
                        container.exportManager.createCodeExportFile(file.name, content, file.codeLanguage)
                      }
                    val ok =
                      container.exportManager.shareFile(
                        launcherContext = this@MainActivity,
                        file = exported,
                        mimeType = "text/plain",
                        chooserTitle = localizedContext.getString(R.string.export_code_chooser),
                      )
                    if (!ok) {
                      Toast.makeText(localizedContext, R.string.export_error_toast, Toast.LENGTH_SHORT).show()
                    }
                  }
                }
              },
              onInsertSnippet = editorViewModel::onInsertSnippet,
              onRunEditorCode = { navigateToTerminal ->
                editorViewModel.prepareForRun { file, code ->
                  runnerViewModel.runCode(file.name, file.codeLanguage, code)
                  navigateToTerminal()
                }
              },
              onTerminalRunActive = {
                val active = editorUiState.activeFile
                if (active != null) {
                  editorViewModel.prepareForRun { file, code ->
                    runnerViewModel.runCode(file.name, file.codeLanguage, code)
                  }
                } else if (runnerUiState.activeFileName.isNotBlank()) {
                  runnerViewModel.runCode(
                    runnerUiState.activeFileName,
                    runnerUiState.activeLanguage,
                    runnerUiState.activeCode,
                  )
                }
              },
              onTerminalStop = runnerViewModel::stopExecution,
              onTerminalClear = runnerViewModel::clearTerminal,
              onTerminalStdinChange = runnerViewModel::onStdinDraftChange,
              onTerminalSubmitStdin = runnerViewModel::submitStdinLine,
              onTerminalSendEof = runnerViewModel::sendEof,
              onSelectTimeoutSeconds = runnerViewModel::setTimeoutSeconds,
              onSelectMemoryLimitMb = runnerViewModel::setMemoryLimitMb,
              onNotesSelectSubTab = notesViewModel::setSubTab,
              onNotesSearchQueryChange = notesViewModel::setSearchQuery,
              onNotesSelectTag = notesViewModel::selectTag,
              onNotesSelectNote = notesViewModel::selectNote,
              onNotesCloseDetail = notesViewModel::closeDetailPane,
              onNotesCreateNew = notesViewModel::createNewNote,
              onNotesSetEditMode = notesViewModel::setEditMode,
              onNotesTitleChange = notesViewModel::updateTitleDraft,
              onNotesTagsChange = notesViewModel::updateTagsDraft,
              onNotesMarkdownChange = notesViewModel::updateMarkdownDraft,
              onNotesSelectLinkedFile = notesViewModel::updateLinkedFile,
              onNotesMoveToTrash = notesViewModel::moveNoteToTrash,
              onNotesExportMarkdown = { title, tagsCsv, markdown ->
                coroutineScope.launch {
                  notesViewModel.flushPendingSave()
                  val tags = NotesRepository.normalizeTagsCsv(tagsCsv).split(',').filter { it.isNotEmpty() }
                  val exported =
                    withContext(Dispatchers.IO) {
                      container.exportManager.createMarkdownExportFile(title, tags, markdown)
                    }
                  val ok =
                    container.exportManager.shareFile(
                      launcherContext = this@MainActivity,
                      file = exported,
                      mimeType = "text/markdown",
                      chooserTitle = localizedContext.getString(R.string.export_note_chooser),
                    )
                  if (!ok) {
                    Toast.makeText(localizedContext, R.string.export_error_toast, Toast.LENGTH_SHORT).show()
                  }
                }
              },
              onNotesExportPdf = { title, tagsCsv, linkedFileName, markdown ->
                coroutineScope.launch {
                  notesViewModel.flushPendingSave()
                  val tags = NotesRepository.normalizeTagsCsv(tagsCsv).split(',').filter { it.isNotEmpty() }
                  val exported =
                    withContext(Dispatchers.IO) {
                      container.exportManager.createNotePdfExportFile(
                        title = title,
                        tags = tags,
                        linkedFileName = linkedFileName,
                        markdownContent = markdown,
                      )
                    }
                  val ok =
                    container.exportManager.shareFile(
                      launcherContext = this@MainActivity,
                      file = exported,
                      mimeType = "application/pdf",
                      chooserTitle = localizedContext.getString(R.string.export_note_chooser),
                    )
                  if (!ok) {
                    Toast.makeText(localizedContext, R.string.export_error_toast, Toast.LENGTH_SHORT).show()
                  }
                }
              },
              onNotesSelectCheatSheetFilter = notesViewModel::setCheatSheetLanguageFilter,
              onNotesOpenLinkedFile = { file, navigateToEditor ->
                editorViewModel.selectFile(file)
                navigateToEditor()
              },
              onNotesRunCodeBlock = { label, language, code, navigateToTerminal ->
                runnerViewModel.runCode(label, language, code)
                navigateToTerminal()
              },
              onOpenTrash = trashViewModel::openTrash,
              onCloseTrash = trashViewModel::closeTrash,
              onRestoreFolder = trashViewModel::restoreFolder,
              onDeleteFolderPermanently = trashViewModel::deleteFolderPermanently,
              onRestoreFile = trashViewModel::restoreFile,
              onDeleteFilePermanently = trashViewModel::deleteFilePermanently,
              onRestoreNote = trashViewModel::restoreNote,
              onDeleteNotePermanently = trashViewModel::deleteNotePermanently,
              onRequestEmptyTrash = trashViewModel::requestEmptyTrash,
              onCancelEmptyTrash = trashViewModel::cancelEmptyTrash,
              onConfirmEmptyTrash = trashViewModel::confirmEmptyTrash,
            )

            if (uiState.showSplash) {
              val splashImages =
                when (val catalog = uiState.catalogState) {
                  is CatalogUiState.Success -> catalog.catalog.allSplashImages
                  else -> emptyList()
                }
              AnimatedSplashScreen(
                splashImages = splashImages,
                bitmapCache = container.assetBitmapCache,
                onSplashFinished = mainViewModel::onSplashFinished,
              )
            }
          }
        }
      }
    }
  }
}
