package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.text.input.TextFieldValue
import com.example.R
import com.example.editor.CodeEditorScreen
import com.example.editor.CodeSnippet
import com.example.editor.EditorShortcut
import com.example.editor.EditorUiState
import com.example.i18n.AppLanguage
import com.example.notes.NotesScreen
import com.example.notes.NotesSubTab
import com.example.notes.NotesUiState
import com.example.runner.RunnerUiState
import com.example.runner.TerminalScreen
import com.example.storage.AssetBitmapCache
import com.example.storage.CharacterAsset
import com.example.storage.CodeFileEntity
import com.example.storage.CodeLanguage
import com.example.storage.NoteEntity
import com.example.storage.ProjectFolderEntity
import com.example.theme.LocalAppTheme
import com.example.theme.ThemePickerScreen
import com.example.theme.ThemedTopHeader
import com.example.trash.TrashDialog
import com.example.trash.TrashUiState

private data class NavItem(
  val route: AppDestination,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

@Composable
fun PyCStudioRootScreen(
  uiState: MainUiState,
  editorUiState: EditorUiState,
  runnerUiState: RunnerUiState,
  notesUiState: NotesUiState,
  trashUiState: TrashUiState,
  bitmapCache: AssetBitmapCache,
  onSearchQueryChange: (String) -> Unit,
  onRetryCatalog: () -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onThemeCardClick: (CharacterAsset) -> Unit,
  onRandomThemeClick: () -> Unit,
  onApplyThemePreview: () -> Unit,
  onDismissThemePreview: () -> Unit,
  onEditorCodeChange: (TextFieldValue) -> Unit,
  onEditorShortcutClick: (EditorShortcut) -> Unit,
  onEditorSuggestionClick: (String) -> Unit,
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
  onInsertSnippet: (CodeSnippet) -> Unit,
  onRunEditorCode: (() -> Unit) -> Unit,
  onTerminalRunActive: () -> Unit,
  onTerminalStop: () -> Unit,
  onTerminalClear: () -> Unit,
  onTerminalStdinChange: (String) -> Unit,
  onTerminalSubmitStdin: () -> Unit,
  onTerminalSendEof: () -> Unit,
  onSelectTimeoutSeconds: (Int) -> Unit,
  onSelectMemoryLimitMb: (Int) -> Unit,
  onNotesSelectSubTab: (NotesSubTab) -> Unit,
  onNotesSearchQueryChange: (String) -> Unit,
  onNotesSelectTag: (String?) -> Unit,
  onNotesSelectNote: (NoteEntity) -> Unit,
  onNotesCloseDetail: () -> Unit,
  onNotesCreateNew: (String) -> Unit,
  onNotesSetEditMode: (Boolean) -> Unit,
  onNotesTitleChange: (String) -> Unit,
  onNotesTagsChange: (String) -> Unit,
  onNotesMarkdownChange: (String) -> Unit,
  onNotesSelectLinkedFile: (Long?) -> Unit,
  onNotesMoveToTrash: (NoteEntity) -> Unit,
  onNotesExportMarkdown: (title: String, tagsCsv: String, markdown: String) -> Unit,
  onNotesExportPdf: (title: String, tagsCsv: String, linkedFileName: String?, markdown: String) -> Unit,
  onNotesSelectCheatSheetFilter: (CodeLanguage?) -> Unit,
  onNotesOpenLinkedFile: (CodeFileEntity, () -> Unit) -> Unit,
  onNotesRunCodeBlock: (String, CodeLanguage, String, () -> Unit) -> Unit,
  onOpenTrash: () -> Unit,
  onCloseTrash: () -> Unit,
  onRestoreFolder: (Long) -> Unit,
  onDeleteFolderPermanently: (Long) -> Unit,
  onRestoreFile: (Long) -> Unit,
  onDeleteFilePermanently: (CodeFileEntity) -> Unit,
  onRestoreNote: (Long) -> Unit,
  onDeleteNotePermanently: (Long) -> Unit,
  onRequestEmptyTrash: () -> Unit,
  onCancelEmptyTrash: () -> Unit,
  onConfirmEmptyTrash: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  val navItems =
    listOf(
      NavItem(
        route = AppDestination.Themes,
        labelRes = R.string.nav_themes,
        selectedIcon = Icons.Rounded.Palette,
        unselectedIcon = Icons.Outlined.Palette,
        tag = "nav_themes",
      ),
      NavItem(
        route = AppDestination.Editor,
        labelRes = R.string.nav_editor,
        selectedIcon = Icons.Rounded.Code,
        unselectedIcon = Icons.Outlined.Code,
        tag = "nav_editor",
      ),
      NavItem(
        route = AppDestination.Terminal,
        labelRes = R.string.nav_terminal,
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        tag = "nav_terminal",
      ),
      NavItem(
        route = AppDestination.Notes,
        labelRes = R.string.nav_notes,
        selectedIcon = Icons.Rounded.EditNote,
        unselectedIcon = Icons.Outlined.EditNote,
        tag = "nav_notes",
      ),
      NavItem(
        route = AppDestination.Settings,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        tag = "nav_settings",
      ),
    )

  fun navigateTo(route: AppDestination) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize().background(theme.background)) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = theme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        ThemedTopHeader(
          bitmapCache = bitmapCache,
          onAvatarClick = { navigateTo(AppDestination.Themes) },
        )
      },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(containerColor = theme.surface) {
            navItems.forEach { item ->
              val selected = currentDestination?.hasRoute(item.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = stringResource(item.labelRes),
                  )
                },
                label = {
                  Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                  )
                },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = theme.primary,
                    selectedTextColor = theme.primary,
                    indicatorColor = theme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = theme.textMuted,
                    unselectedTextColor = theme.textMuted,
                  ),
                modifier = Modifier.testTag(item.tag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
      ) {
        if (useNavRail) {
          NavigationRail(
            containerColor = theme.surface,
            modifier = Modifier.fillMaxHeight(),
          ) {
            navItems.forEach { item ->
              val selected = currentDestination?.hasRoute(item.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = stringResource(item.labelRes),
                  )
                },
                label = {
                  Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = theme.primary,
                    selectedTextColor = theme.primary,
                    indicatorColor = theme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = theme.textMuted,
                    unselectedTextColor = theme.textMuted,
                  ),
                modifier = Modifier.testTag(item.tag),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = AppDestination.Themes,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
          composable<AppDestination.Themes> {
            ThemePickerScreen(
              catalogState = uiState.catalogState,
              activeThemeId = uiState.activeTheme.id,
              searchQuery = uiState.searchQuery,
              bitmapCache = bitmapCache,
              previewAsset = uiState.themePreview.previewAsset,
              previewTheme = uiState.themePreview.previewTheme,
              isGeneratingPreview = uiState.themePreview.isGenerating,
              onSearchQueryChange = onSearchQueryChange,
              onRetry = onRetryCatalog,
              onThemeCardClick = onThemeCardClick,
              onRandomClick = onRandomThemeClick,
              onApplyPreview = onApplyThemePreview,
              onDismissPreview = onDismissThemePreview,
            )
          }
          composable<AppDestination.Editor> {
            CodeEditorScreen(
              uiState = editorUiState,
              onCodeChange = onEditorCodeChange,
              onShortcutClick = onEditorShortcutClick,
              onSuggestionClick = onEditorSuggestionClick,
              onOpenExplorer = onOpenExplorer,
              onCloseExplorer = onCloseExplorer,
              onOpenSnippets = onOpenSnippets,
              onCloseSnippets = onCloseSnippets,
              onOpenShortcutsDialog = onOpenShortcutsDialog,
              onCloseShortcutsDialog = onCloseShortcutsDialog,
              onAddCustomShortcut = onAddCustomShortcut,
              onRemoveShortcut = onRemoveShortcut,
              onMoveShortcut = onMoveShortcut,
              onResetShortcuts = onResetShortcuts,
              onSelectFile = onSelectFile,
              onCreateFile = onCreateFile,
              onCreateFolder = onCreateFolder,
              onRenameFolder = onRenameFolder,
              onMoveFolderToTrash = onMoveFolderToTrash,
              onMoveFileToTrash = onMoveFileToTrash,
              onExportActiveFile = onExportActiveFile,
              onExportExplorerFile = onExportExplorerFile,
              onOpenTrash = onOpenTrash,
              onInsertSnippet = onInsertSnippet,
              onRunCode = { onRunEditorCode { navigateTo(AppDestination.Terminal) } },
            )
          }
          composable<AppDestination.Terminal> {
            TerminalScreen(
              uiState = runnerUiState,
              onRunActiveCode = onTerminalRunActive,
              onStopExecution = onTerminalStop,
              onClearTerminal = onTerminalClear,
              onStdinDraftChange = onTerminalStdinChange,
              onSubmitStdin = onTerminalSubmitStdin,
              onSendEof = onTerminalSendEof,
              onTimeoutChange = onSelectTimeoutSeconds,
              onMemoryLimitChange = onSelectMemoryLimitMb,
            )
          }
          composable<AppDestination.Notes> {
            NotesScreen(
              uiState = notesUiState,
              onSelectSubTab = onNotesSelectSubTab,
              onSearchQueryChange = onNotesSearchQueryChange,
              onSelectTag = onNotesSelectTag,
              onSelectNote = onNotesSelectNote,
              onCloseDetail = onNotesCloseDetail,
              onCreateNewNote = onNotesCreateNew,
              onSetEditMode = onNotesSetEditMode,
              onTitleChange = onNotesTitleChange,
              onTagsChange = onNotesTagsChange,
              onMarkdownChange = onNotesMarkdownChange,
              onSelectLinkedFile = onNotesSelectLinkedFile,
              onOpenLinkedFileInEditor = { file ->
                onNotesOpenLinkedFile(file) { navigateTo(AppDestination.Editor) }
              },
              onMoveNoteToTrash = onNotesMoveToTrash,
              onExportNoteMarkdown = onNotesExportMarkdown,
              onExportNotePdf = onNotesExportPdf,
              onSelectCheatSheetFilter = onNotesSelectCheatSheetFilter,
              onRunCodeBlock = { title, lang, code ->
                onNotesRunCodeBlock(title, lang, code) { navigateTo(AppDestination.Terminal) }
              },
            )
          }
          composable<AppDestination.Settings> {
            SettingsScreen(
              currentLanguage = uiState.language,
              runnerConfig = runnerUiState.config,
              trashedCount = trashUiState.totalCount,
              onSelectLanguage = onSelectLanguage,
              onSelectTimeoutSeconds = onSelectTimeoutSeconds,
              onSelectMemoryLimitMb = onSelectMemoryLimitMb,
              onOpenTrash = onOpenTrash,
            )
          }
        }
      }
    }

    if (trashUiState.showTrashDialog) {
      TrashDialog(
        uiState = trashUiState,
        onRestoreFolder = onRestoreFolder,
        onDeleteFolderPermanently = onDeleteFolderPermanently,
        onRestoreFile = onRestoreFile,
        onDeleteFilePermanently = onDeleteFilePermanently,
        onRestoreNote = onRestoreNote,
        onDeleteNotePermanently = onDeleteNotePermanently,
        onRequestEmptyTrash = onRequestEmptyTrash,
        onCancelEmptyTrash = onCancelEmptyTrash,
        onConfirmEmptyTrash = onConfirmEmptyTrash,
        onDismiss = onCloseTrash,
      )
    }
  }
}
