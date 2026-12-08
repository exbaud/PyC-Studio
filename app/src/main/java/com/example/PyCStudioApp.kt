package com.example

import android.app.Application
import com.example.editor.EditorShortcutsRepository
import com.example.export.ExportManager
import com.example.i18n.LanguageRepository
import com.example.runner.ChaquopyPythonRunner
import com.example.runner.PythonRunnerEngine
import com.example.runner.RunnerPreferencesRepository
import com.example.runner.c.CRunnerEngine
import com.example.runner.c.EmbeddedCRunner
import com.example.storage.AppDatabase
import com.example.storage.AssetBitmapCache
import com.example.storage.NotesRepository
import com.example.storage.SplashAssetsRepository
import com.example.storage.WorkspaceRepository
import com.example.theme.ThemeGenerator
import com.example.theme.ThemeRepository
import java.io.File

class AppContainer(application: Application) {
  val database: AppDatabase = AppDatabase.getInstance(application)
  val languageRepository: LanguageRepository = LanguageRepository(application)
  val splashAssetsRepository: SplashAssetsRepository = SplashAssetsRepository(application)
  val assetBitmapCache: AssetBitmapCache = AssetBitmapCache(application)
  val themeGenerator: ThemeGenerator = ThemeGenerator(application)
  val themeRepository: ThemeRepository =
    ThemeRepository(
      context = application,
      themeCacheDao = database.themeCacheDao(),
      themeGenerator = themeGenerator,
    )
  val workspaceRepository: WorkspaceRepository =
    WorkspaceRepository(
      appContext = application,
      workspaceDao = database.workspaceDao(),
    )
  val editorShortcutsRepository: EditorShortcutsRepository =
    EditorShortcutsRepository(application)
  val notesRepository: NotesRepository =
    NotesRepository(
      noteDao = database.noteDao(),
      workspaceDao = database.workspaceDao(),
    )
  val exportManager: ExportManager = ExportManager(application)
  val runnerPreferencesRepository: RunnerPreferencesRepository =
    RunnerPreferencesRepository(application)
  val pythonRunnerEngine: PythonRunnerEngine = ChaquopyPythonRunner(application)
  val cRunnerEngine: CRunnerEngine = EmbeddedCRunner()
  val workspaceRootDir: File = File(application.filesDir, "workspace")
}

class PyCStudioApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
