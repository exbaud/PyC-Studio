package com.example.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.storage.CodeLanguage

object CodeEditorSmartBehavior {
  private val openToClose =
    mapOf(
      '(' to ')',
      '[' to ']',
      '{' to '}',
      '"' to '"',
      '\'' to '\'',
    )

  private val closingChars = setOf(')', ']', '}', '"', '\'')

  private val pythonSuggestions =
    listOf(
      "def", "return", "print", "for", "while", "if", "elif", "else", "import", "from",
      "range", "len", "input", "int", "float", "str", "list", "dict", "set", "tuple",
      "try", "except", "finally", "with", "class", "True", "False", "None",
      "enumerate", "sorted", "append", "lambda", "break", "continue",
    )

  private val cSuggestions =
    listOf(
      "printf", "scanf", "return", "int", "char", "float", "double", "void", "struct",
      "for", "while", "if", "else", "switch", "case", "break", "continue", "sizeof",
      "malloc", "calloc", "free", "strlen", "strcmp", "strcpy", "typedef", "const",
      "NULL", "true", "false", "include", "define", "main",
    )

  fun onValueChange(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
    language: CodeLanguage,
  ): TextFieldValue {
    val oldText = oldValue.text
    val newText = newValue.text
    if (oldText == newText) return newValue

    // Only apply smart rules for collapsed selection edits
    if (oldValue.selection.collapsed && newValue.selection.collapsed) {
      val delta = newText.length - oldText.length
      if (delta == 1) {
        val insertedIdx = newValue.selection.start - 1
        if (insertedIdx in newText.indices) {
          val inserted = newText[insertedIdx]
          val nextOldChar = oldText.getOrNull(insertedIdx)

          // Skip over already-present closing delimiter
          if (inserted in closingChars && nextOldChar == inserted) {
            return oldValue.copy(selection = TextRange(insertedIdx + 1))
          }

          // Smart newline & auto-indentation
          if (inserted == '\n') {
            return handleAutoIndent(oldText, insertedIdx, language)
          }

          // Auto-close pairs
          val matchingClose = openToClose[inserted]
          if (matchingClose != null) {
            val shouldAutoClose =
              if (inserted == '"' || inserted == '\'') {
                nextOldChar == null || nextOldChar.isWhitespace() || nextOldChar in setOf(')', ']', '}', ',', ':', ';')
              } else {
                true
              }
            if (shouldAutoClose) {
              val updated =
                buildString(newText.length + 1) {
                  append(newText, 0, insertedIdx + 1)
                  append(matchingClose)
                  append(newText, insertedIdx + 1, newText.length)
                }
              return TextFieldValue(text = updated, selection = TextRange(insertedIdx + 1))
            }
          }
        }
      } else if (delta == -1) {
        // Backspace on empty pair deletes the closing counterpart
        val deletedIdx = newValue.selection.start
        val deletedChar = oldText.getOrNull(deletedIdx)
        val expectedClose = deletedChar?.let { openToClose[it] }
        if (expectedClose != null && oldText.getOrNull(deletedIdx + 1) == expectedClose) {
          val updated =
            buildString(oldText.length - 2) {
              append(oldText, 0, deletedIdx)
              append(oldText, deletedIdx + 2, oldText.length)
            }
          return TextFieldValue(text = updated, selection = TextRange(deletedIdx))
        }
      }
    }

    return newValue
  }

  private fun handleAutoIndent(
    oldText: String,
    cursorBeforeNewline: Int,
    language: CodeLanguage,
  ): TextFieldValue {
    val lineStart = oldText.lastIndexOf('\n', startIndex = (cursorBeforeNewline - 1).coerceAtLeast(0))
      .let { if (it < 0 || cursorBeforeNewline == 0) 0 else it + 1 }
    val currentLineBeforeCursor = oldText.substring(lineStart, cursorBeforeNewline)
    val baseIndent = currentLineBeforeCursor.takeWhile { it == ' ' || it == '\t' }
    val trimmedBeforeCursor = currentLineBeforeCursor.trimEnd()
    val charAfterCursor = oldText.getOrNull(cursorBeforeNewline)

    // Special C case: splitting "{|}" across lines
    if (language == CodeLanguage.C && trimmedBeforeCursor.endsWith("{") && charAfterCursor == '}') {
      val innerIndent = "$baseIndent    "
      val insertion = "\n$innerIndent\n$baseIndent"
      val updated =
        buildString(oldText.length + insertion.length) {
          append(oldText, 0, cursorBeforeNewline)
          append(insertion)
          append(oldText, cursorBeforeNewline, oldText.length)
        }
      val newCursor = cursorBeforeNewline + 1 + innerIndent.length
      return TextFieldValue(text = updated, selection = TextRange(newCursor))
    }

    val shouldIncreaseIndent =
      when (language) {
        CodeLanguage.PYTHON -> trimmedBeforeCursor.endsWith(":")
        CodeLanguage.C -> trimmedBeforeCursor.endsWith("{")
      }
    val nextIndent = if (shouldIncreaseIndent) "$baseIndent    " else baseIndent
    val insertion = "\n$nextIndent"
    val updated =
      buildString(oldText.length + insertion.length) {
        append(oldText, 0, cursorBeforeNewline)
        append(insertion)
        append(oldText, cursorBeforeNewline, oldText.length)
      }
    return TextFieldValue(
      text = updated,
      selection = TextRange(cursorBeforeNewline + insertion.length),
    )
  }

  fun insertSymbol(value: TextFieldValue, symbol: String): TextFieldValue {
    val start = value.selection.min.coerceIn(0, value.text.length)
    val end = value.selection.max.coerceIn(0, value.text.length)

    if (symbol == "tab") {
      val updated = value.text.replaceRange(start, end, "    ")
      return TextFieldValue(text = updated, selection = TextRange(start + 4))
    }

    if (symbol.length == 1) {
      val ch = symbol[0]
      val close = openToClose[ch]
      if (close != null) {
        val selected = value.text.substring(start, end)
        val insertion = "$ch$selected$close"
        val updated = value.text.replaceRange(start, end, insertion)
        val newCursor = if (selected.isEmpty()) start + 1 else start + insertion.length
        return TextFieldValue(text = updated, selection = TextRange(newCursor))
      }
    }

    val emptyParenIdx = symbol.indexOf("()")
    if (emptyParenIdx != -1) {
      val selected = value.text.substring(start, end)
      val insertion =
        if (selected.isEmpty()) {
          symbol
        } else {
          buildString {
            append(symbol, 0, emptyParenIdx + 1)
            append(selected)
            append(symbol, emptyParenIdx + 1, symbol.length)
          }
        }
      val updated = value.text.replaceRange(start, end, insertion)
      val newCursor = if (selected.isEmpty()) start + emptyParenIdx + 1 else start + insertion.length
      return TextFieldValue(text = updated, selection = TextRange(newCursor))
    }

    val updated = value.text.replaceRange(start, end, symbol)
    return TextFieldValue(text = updated, selection = TextRange(start + symbol.length))
  }

  fun insertSnippet(value: TextFieldValue, snippetCode: String): TextFieldValue {
    val start = value.selection.min.coerceIn(0, value.text.length)
    val end = value.selection.max.coerceIn(0, value.text.length)
    val needsLeadingNewline = start > 0 && value.text[start - 1] != '\n'
    val toInsert = if (needsLeadingNewline) "\n$snippetCode" else snippetCode
    val updated = value.text.replaceRange(start, end, toInsert)
    return TextFieldValue(text = updated, selection = TextRange(start + toInsert.length))
  }

  fun autocompleteSuggestions(
    text: String,
    cursorOffset: Int,
    language: CodeLanguage,
  ): List<String> {
    val safeCursor = cursorOffset.coerceIn(0, text.length)
    var prefixStart = safeCursor
    while (prefixStart > 0 && (text[prefixStart - 1].isLetterOrDigit() || text[prefixStart - 1] == '_')) {
      prefixStart--
    }
    val prefix = text.substring(prefixStart, safeCursor)
    if (prefix.isEmpty()) return emptyList()

    val source = if (language == CodeLanguage.PYTHON) pythonSuggestions else cSuggestions
    val lowerPrefix = prefix.lowercase()
    return source
      .filter { it.lowercase().startsWith(lowerPrefix) && it != prefix }
      .take(6)
  }

  fun applySuggestion(value: TextFieldValue, suggestion: String): TextFieldValue {
    val safeCursor = value.selection.start.coerceIn(0, value.text.length)
    var prefixStart = safeCursor
    while (prefixStart > 0 && (value.text[prefixStart - 1].isLetterOrDigit() || value.text[prefixStart - 1] == '_')) {
      prefixStart--
    }
    val updated = value.text.replaceRange(prefixStart, safeCursor, suggestion)
    return TextFieldValue(
      text = updated,
      selection = TextRange(prefixStart + suggestion.length),
    )
  }

  fun computeCursorLineAndColumn(text: String, cursorOffset: Int): Pair<Int, Int> {
    val safeOffset = cursorOffset.coerceIn(0, text.length)
    var line = 1
    var lastNewline = -1
    for (i in 0 until safeOffset) {
      if (text[i] == '\n') {
        line++
        lastNewline = i
      }
    }
    val col = safeOffset - lastNewline
    return line to col
  }
}
