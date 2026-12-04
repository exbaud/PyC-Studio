package com.example

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.notes.CheatSheetsCatalog
import com.example.notes.MarkdownBlock
import com.example.notes.MarkdownParser
import com.example.notes.NotesSubTab
import com.example.notes.NotesViewModel
import com.example.runner.ExecutionStatus
import com.example.runner.PythonRuntimeCallbacks
import com.example.runner.RunnerConfig
import com.example.runner.c.EmbeddedCRunner
import com.example.storage.AppDatabase
import com.example.storage.CodeLanguage
import com.example.storage.NotesRepository
import com.example.storage.WorkspaceRepository
import com.example.theme.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotesAndMarkdownTest {
  private lateinit var db: AppDatabase
  private lateinit var workspaceRepo: WorkspaceRepository
  private lateinit var notesRepo: NotesRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db =
      Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    workspaceRepo = WorkspaceRepository(context, db.workspaceDao())
    notesRepo = NotesRepository(db.noteDao(), db.workspaceDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  private fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idleFor(50, java.util.concurrent.TimeUnit.MILLISECONDS)
      if (predicate()) return
      Thread.sleep(10)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(50, java.util.concurrent.TimeUnit.MILLISECONDS)
    assertTrue("Timed out waiting for condition", predicate())
  }

  @Test
  fun markdownParserParsesBlocksAndExecutableCodeFences() {
    val md =
      """
      # Titre principal
      ## Sous-titre
      Texte avec **gras**, *italique*, `code()` et [lien](https://example.org).

      - Puce un
      1. Numéro un
      > Citation utile
      ---

      ```python
      print(2 + 2)
      ```

      ```c
      int main(void) { return 0; }
      ```
      """.trimIndent()

    val blocks = MarkdownParser.parseBlocks(md)
    assertTrue(blocks[0] is MarkdownBlock.Heading && (blocks[0] as MarkdownBlock.Heading).level == 1)
    assertTrue(blocks[1] is MarkdownBlock.Heading && (blocks[1] as MarkdownBlock.Heading).level == 2)
    assertTrue(blocks[2] is MarkdownBlock.Paragraph)
    assertTrue(blocks[3] is MarkdownBlock.BulletItem)
    assertTrue(blocks[4] is MarkdownBlock.NumberedItem)
    assertTrue(blocks[5] is MarkdownBlock.BlockQuote)
    assertTrue(blocks[6] is MarkdownBlock.Divider)

    val fences = blocks.filterIsInstance<MarkdownBlock.CodeFence>()
    assertEquals(2, fences.size)
    assertEquals(CodeLanguage.PYTHON, fences[0].codeLanguage)
    assertEquals("print(2 + 2)", fences[0].code)
    assertEquals(CodeLanguage.C, fences[1].codeLanguage)

    val styled = MarkdownParser.formatInline("Texte **gras** `x`", AppTheme.DefaultDark)
    assertEquals("Texte gras x", styled.text)
    assertTrue(styled.spanStyles.size >= 2)
  }

  @Test
  fun notesRepositoryPersistsStarterNotesTagsAndTrash() = runBlocking {
    workspaceRepo.ensureStarterWorkspace()
    notesRepo.ensureStarterNotes()

    val notes = notesRepo.activeNotes.first()
    assertEquals(2, notes.size)
    assertTrue(notes.any { it.linkedFileId == 1L && "python" in it.tags })
    assertTrue(notes.any { it.linkedFileId == 2L && "c" in it.tags })

    val created =
      notesRepo.createNote(
        title = "Révision Tris",
        markdownContent = "# Tri fusion",
        tagsCsv = " #Algo, Python, algo ",
        linkedFileId = 1L,
      )
    assertEquals(listOf("algo", "python"), created.tags)
    assertEquals(3, notesRepo.activeNotes.first().size)

    notesRepo.moveToTrash(created.id)
    assertEquals(2, notesRepo.activeNotes.first().size)
    assertEquals(1, notesRepo.trashedNotes.first().size)

    notesRepo.restoreFromTrash(created.id)
    assertEquals(3, notesRepo.activeNotes.first().size)
  }

  @Test
  fun notesViewModelSupportsSearchTagFilteringCreateAndEdit() {
    val vm = NotesViewModel(notesRepo, workspaceRepo)
    awaitCondition { !vm.uiState.value.isLoading && vm.uiState.value.notes.size == 2 }

    // Search by linked file name
    vm.setSearchQuery("bonjour.py")
    assertEquals(1, vm.uiState.value.filteredNotes.size)
    assertEquals("Bases Python & Boucles", vm.uiState.value.filteredNotes.first().title)

    // Clear search and filter by tag
    vm.setSearchQuery("")
    vm.selectTag("pointeurs")
    assertEquals(1, vm.uiState.value.filteredNotes.size)
    assertEquals("Pointeurs & Fonctions en C", vm.uiState.value.filteredNotes.first().title)

    // Create and update note
    vm.selectTag(null)
    vm.createNewNote("Mémo Listes")
    awaitCondition { vm.uiState.value.notes.size == 3 && vm.uiState.value.selectedNote?.title == "Mémo Listes" }
    assertTrue(vm.uiState.value.isEditMode)

    vm.updateTagsDraft("python, listes")
    vm.updateMarkdownDraft("# Listes\n```python\nprint([1, 2])\n```")
    awaitCondition(timeoutMs = 3000L) { !vm.uiState.value.isDirty && !vm.uiState.value.isSaving }

    val updated = vm.uiState.value.selectedNote
    assertNotNull(updated)
    assertEquals(listOf("python", "listes"), updated!!.tags)

    // Cheat sheets filter
    vm.setSubTab(NotesSubTab.CHEAT_SHEETS)
    vm.setCheatSheetLanguageFilter(CodeLanguage.C)
    assertEquals(4, vm.uiState.value.cheatSheets.size)
    assertTrue(vm.uiState.value.cheatSheets.all { it.language == CodeLanguage.C })
  }

  @Test
  fun allCCheatSheetsExecuteCleanlyInEmbeddedRunner() = runBlocking {
    val cSheets = CheatSheetsCatalog.filter(CodeLanguage.C)
    assertEquals(4, cSheets.size)
    val runner = EmbeddedCRunner()

    cSheets.forEach { sheet ->
      val stdout = StringBuilder()
      val stderr = StringBuilder()
      val res =
        runner.execute(
          fileName = "${sheet.id}.c",
          code = sheet.code,
          config = RunnerConfig(),
          callbacks =
            object : PythonRuntimeCallbacks {
              override fun onStdout(chunk: String) {
                stdout.append(chunk)
              }

              override fun onStderr(chunk: String) {
                stderr.append(chunk)
              }

              override fun awaitInputLine(): String? = null

              override fun isCancelled(): Boolean = false

              override fun onThreadStarted(pythonThreadId: Long) = Unit
            },
        )
      assertEquals("Cheat sheet ${sheet.id} failed: ${stderr}", ExecutionStatus.SUCCESS, res.status)
      assertFalse("Cheat sheet ${sheet.id} produced empty stdout", stdout.toString().isBlank())
    }
  }
}
