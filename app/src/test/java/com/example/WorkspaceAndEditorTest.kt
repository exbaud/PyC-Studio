package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.editor.CodeEditorSmartBehavior
import com.example.editor.CodeSyntaxHighlighter
import com.example.editor.EditorShortcutsRepository
import com.example.editor.SnippetsCatalog
import com.example.storage.AppDatabase
import com.example.storage.CodeLanguage
import com.example.storage.WorkspaceRepository
import com.example.theme.AppTheme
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceAndEditorTest {
  private lateinit var db: AppDatabase
  private lateinit var repo: WorkspaceRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db =
      Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repo = WorkspaceRepository(context, db.workspaceDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun starterWorkspaceCreatesPythonAndCFilesWithDiskPersistence() = runBlocking {
    repo.ensureStarterWorkspace()

    val folders = repo.activeFolders.first()
    val files = repo.activeFiles.first()
    assertEquals(2, folders.size)
    assertEquals(2, files.size)

    val pyFile = files.first { it.codeLanguage == CodeLanguage.PYTHON }
    val cFile = files.first { it.codeLanguage == CodeLanguage.C }
    assertTrue(repo.readContent(pyFile).contains("def saluer"))
    assertTrue(repo.readContent(cFile).contains("int main(void)"))

    val custom = repo.createFile(folders.first().id, "tp1", CodeLanguage.PYTHON, "x = 42\n")
    assertEquals("tp1.py", custom.name)
    assertEquals("x = 42\n", repo.readContent(custom))

    repo.saveContent(custom, "x = 99\n")
    assertEquals("x = 99\n", repo.readContent(custom))

    repo.moveToTrash(custom.id)
    assertEquals(2, repo.activeFiles.first().size)
    assertEquals(1, repo.trashedFiles.first().size)

    repo.restoreFromTrash(custom.id)
    assertEquals(3, repo.activeFiles.first().size)
  }

  @Test
  fun syntaxHighlighterAppliesThemeColorsToPythonAndC() {
    val theme = AppTheme.DefaultDark
    val pyCode =
      """
      # comment
      def hello():
          print("ok", 42)
      """.trimIndent()
    val pyAnnotated = CodeSyntaxHighlighter.highlight(pyCode, CodeLanguage.PYTHON, theme)
    assertEquals(pyCode, pyAnnotated.text)
    assertTrue(pyAnnotated.spanStyles.any { it.item.color == theme.syntax.comment })
    assertTrue(pyAnnotated.spanStyles.any { it.item.color == theme.syntax.keyword })
    assertTrue(pyAnnotated.spanStyles.any { it.item.color == theme.syntax.string })
    assertTrue(pyAnnotated.spanStyles.any { it.item.color == theme.syntax.number })
    assertTrue(pyAnnotated.spanStyles.any { it.item.color == theme.syntax.function })

    val cCode =
      """
      #include <stdio.h>
      /* block */
      int main(void) {
          printf("n=%d", 7);
          return 0;
      }
      """.trimIndent()
    val cAnnotated = CodeSyntaxHighlighter.highlight(cCode, CodeLanguage.C, theme)
    assertEquals(cCode, cAnnotated.text)
    assertTrue(cAnnotated.spanStyles.any { it.item.color == theme.syntax.comment })
    assertTrue(cAnnotated.spanStyles.any { it.item.color == theme.syntax.keyword })
    assertTrue(cAnnotated.spanStyles.any { it.item.color == theme.syntax.string })
    assertTrue(cAnnotated.spanStyles.any { it.item.color == theme.syntax.number })
    assertTrue(cAnnotated.spanStyles.any { it.item.color == theme.syntax.function })
  }

  @Test
  fun smartBehaviorHandlesPairsAutoIndentAndAutocomplete() {
    // Auto-close '('
    val beforeParen = TextFieldValue("print", TextRange(5))
    val typedParen = TextFieldValue("print(", TextRange(6))
    val afterParen = CodeEditorSmartBehavior.onValueChange(beforeParen, typedParen, CodeLanguage.PYTHON)
    assertEquals("print()", afterParen.text)
    assertEquals(TextRange(6), afterParen.selection)

    // Skip over closing ')'
    val typedClose = TextFieldValue("print())", TextRange(7))
    val afterSkip = CodeEditorSmartBehavior.onValueChange(afterParen, typedClose, CodeLanguage.PYTHON)
    assertEquals("print()", afterSkip.text)
    assertEquals(TextRange(7), afterSkip.selection)

    // Python auto-indent after ':'
    val pyBeforeNl = TextFieldValue("def f():", TextRange(8))
    val pyTypedNl = TextFieldValue("def f():\n", TextRange(9))
    val pyAfterNl = CodeEditorSmartBehavior.onValueChange(pyBeforeNl, pyTypedNl, CodeLanguage.PYTHON)
    assertEquals("def f():\n    ", pyAfterNl.text)
    assertEquals(TextRange(13), pyAfterNl.selection)

    // C split "{|}" auto-indent
    val cBeforeNl = TextFieldValue("int main() {}", TextRange(12))
    val cTypedNl = TextFieldValue("int main() {\n}", TextRange(13))
    val cAfterNl = CodeEditorSmartBehavior.onValueChange(cBeforeNl, cTypedNl, CodeLanguage.C)
    assertEquals("int main() {\n    \n}", cAfterNl.text)
    assertEquals(TextRange(17), cAfterNl.selection)

    // Symbol bar tab insertion
    val tabbed = CodeEditorSmartBehavior.insertSymbol(TextFieldValue("x", TextRange(0)), "tab")
    assertEquals("    x", tabbed.text)

    // Autocomplete suggestion & apply
    val suggestions = CodeEditorSmartBehavior.autocompleteSuggestions("pri", 3, CodeLanguage.PYTHON)
    assertTrue(suggestions.contains("print"))
    val completed = CodeEditorSmartBehavior.applySuggestion(TextFieldValue("pri", TextRange(3)), "print")
    assertEquals("print", completed.text)
    assertEquals(TextRange(5), completed.selection)

    // Snippets exist for both languages
    assertTrue(SnippetsCatalog.forLanguage(CodeLanguage.PYTHON).isNotEmpty())
    assertTrue(SnippetsCatalog.forLanguage(CodeLanguage.C).isNotEmpty())
  }

  @Test
  fun customShortcutsRepositoryAddsReordersRemovesAndResets() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val shortcutsRepo = EditorShortcutsRepository(context)
    shortcutsRepo.resetToDefaults()

    val initial = shortcutsRepo.shortcuts.first()
    assertEquals(EditorShortcutsRepository.DEFAULT_SHORTCUTS, initial)

    assertFalse(shortcutsRepo.addShortcut("", ""))
    assertFalse(shortcutsRepo.addShortcut("dup", ";"))
    assertTrue(shortcutsRepo.addShortcut("arrow", "->"))
    assertTrue(shortcutsRepo.addShortcut("", "print()"))

    val afterAdd = shortcutsRepo.shortcuts.first()
    val arrow = afterAdd.first { it.insertText == "->" }
    val printShortcut = afterAdd.first { it.insertText == "print()" }
    assertEquals("arrow", arrow.label)
    assertEquals("print()", printShortcut.label)
    assertTrue(arrow.isCustom)

    val printIndexBefore = afterAdd.indexOfFirst { it.id == printShortcut.id }
    shortcutsRepo.moveShortcut(printShortcut.id, -1)
    val afterMove = shortcutsRepo.shortcuts.first()
    assertEquals(printIndexBefore - 1, afterMove.indexOfFirst { it.id == printShortcut.id })

    shortcutsRepo.removeShortcut(arrow.id)
    val afterRemove = shortcutsRepo.shortcuts.first()
    assertFalse(afterRemove.any { it.id == arrow.id })

    shortcutsRepo.resetToDefaults()
    assertEquals(EditorShortcutsRepository.DEFAULT_SHORTCUTS, shortcutsRepo.shortcuts.first())
  }

  @Test
  fun smartBehaviorInsertsCustomShortcutsAndPlacesCursorInsideParentheses() {
    val arrowInserted = CodeEditorSmartBehavior.insertSymbol(TextFieldValue("ptr", TextRange(3)), "->")
    assertEquals("ptr->", arrowInserted.text)
    assertEquals(TextRange(5), arrowInserted.selection)

    val printEmpty = CodeEditorSmartBehavior.insertSymbol(TextFieldValue("", TextRange(0)), "print()")
    assertEquals("print()", printEmpty.text)
    assertEquals(TextRange(6), printEmpty.selection)

    val printWrapped =
      CodeEditorSmartBehavior.insertSymbol(
        TextFieldValue("total", TextRange(0, 5)),
        "print()",
      )
    assertEquals("print(total)", printWrapped.text)
    assertEquals(TextRange(12), printWrapped.selection)
  }
}
