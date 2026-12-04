package com.example

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.export.ExportManager
import com.example.storage.AppDatabase
import com.example.storage.CodeLanguage
import com.example.storage.NotesRepository
import com.example.storage.WorkspaceRepository
import com.example.trash.TrashViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExportTrashAndFoldersTest {
  private lateinit var context: Context
  private lateinit var db: AppDatabase
  private lateinit var workspaceRepo: WorkspaceRepository
  private lateinit var notesRepo: NotesRepository
  private lateinit var exportManager: ExportManager

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    workspaceRepo = WorkspaceRepository(context, db.workspaceDao())
    notesRepo = NotesRepository(db.noteDao(), db.workspaceDao())
    exportManager = ExportManager(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  private fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
      if (predicate()) return
      Thread.sleep(10)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS)
    assertTrue("Timed out waiting for condition", predicate())
  }

  @Test
  fun exportManagerCreatesCodeMarkdownAndPdfFilesWithFileProviderUri() {
    val pyFile = exportManager.createCodeExportFile("mon_algo", "print(42)\n", CodeLanguage.PYTHON)
    assertTrue(pyFile.exists())
    assertEquals("mon_algo.py", pyFile.name)
    assertEquals("print(42)\n", pyFile.readText(Charsets.UTF_8))

    val cFile = exportManager.createCodeExportFile("calcul.c", "int main(void) { return 0; }\n", CodeLanguage.C)
    assertTrue(cFile.exists())
    assertEquals("calcul.c", cFile.name)

    val mdFile =
      exportManager.createMarkdownExportFile(
        title = "Fiche Pointeurs",
        tags = listOf("c", "pointeurs"),
        markdownContent = "# Pointeurs\n\n- `*p` lit la valeur",
      )
    assertTrue(mdFile.exists())
    assertEquals("Fiche_Pointeurs.md", mdFile.name)
    val mdText = mdFile.readText(Charsets.UTF_8)
    assertTrue(mdText.contains("#c, #pointeurs"))
    assertTrue(mdText.contains("# Pointeurs"))

    val longMarkdown =
      buildString {
        append("# Révision Complète\n\n")
        repeat(45) { idx ->
          append("Paragraphe $idx : explication détaillée pour tester la pagination A4 du document PDF.\n\n")
        }
        append("```c\nint main(void) {\n    return 0;\n}\n```\n")
      }
    val pdfFile =
      exportManager.createNotePdfExportFile(
        title = "Révision Complète",
        tags = listOf("c", "exam"),
        linkedFileName = "calcul.c",
        markdownContent = longMarkdown,
      )
    assertTrue(pdfFile.exists())
    assertTrue(pdfFile.length() > 100L)
    val header = pdfFile.readBytes().take(5).toByteArray().toString(Charsets.US_ASCII)
    assertEquals("%PDF-", header)

    val uri = exportManager.getUriForFile(pdfFile)
    assertEquals("content", uri.scheme)
    assertTrue(uri.toString().contains("exports"))
  }

  @Test
  fun folderRenameTrashRestorePreservesFilesAndSupportsTrashViewModel() = runBlocking {
    val folderId = workspaceRepo.createFolder("TP 1")
    val file = workspaceRepo.createFile(folderId, "tri", CodeLanguage.PYTHON, "print('ok')\n")
    val note = notesRepo.createNote("Note TP", "# TP 1", "python", file.id)

    workspaceRepo.renameFolder(folderId, "TP Algorithmique")
    val activeFolders = workspaceRepo.activeFolders.first()
    assertEquals("TP Algorithmique", activeFolders.first { it.id == folderId }.name)

    workspaceRepo.moveFolderToTrash(folderId)
    assertTrue(workspaceRepo.activeFolders.first().none { it.id == folderId })
    assertTrue(workspaceRepo.trashedFolders.first().any { it.id == folderId })
    // Detaching preserves code file at root
    val activeFileAfterFolderTrash = workspaceRepo.activeFiles.first().first { it.id == file.id }
    assertEquals(null, activeFileAfterFolderTrash.folderId)

    workspaceRepo.moveToTrash(file.id)
    notesRepo.moveToTrash(note.id)

    val vm = TrashViewModel(workspaceRepo, notesRepo)
    awaitCondition { vm.uiState.value.totalCount == 3 }

    vm.restoreFolder(folderId)
    awaitCondition { vm.uiState.value.trashedFolders.isEmpty() && vm.uiState.value.totalCount == 2 }
    assertTrue(workspaceRepo.activeFolders.first().any { it.id == folderId })

    vm.restoreNote(note.id)
    awaitCondition { vm.uiState.value.trashedNotes.isEmpty() && vm.uiState.value.totalCount == 1 }

    // Empty remaining trashed file permanently and verify disk deletion
    val diskFile = File(File(context.filesDir, "workspace"), file.relativePath)
    assertTrue(diskFile.exists())
    vm.requestEmptyTrash()
    assertTrue(vm.uiState.value.showConfirmEmptyDialog)
    vm.confirmEmptyTrash()
    awaitCondition { vm.uiState.value.totalCount == 0 && !vm.uiState.value.showConfirmEmptyDialog }
    assertFalse(diskFile.exists())
  }
}
