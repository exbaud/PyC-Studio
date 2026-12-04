package com.example.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.storage.CodeLanguage
import com.example.theme.AppTheme

object CodeSyntaxHighlighter {
  private val pythonKeywords =
    setOf(
      "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class",
      "continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global",
      "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise",
      "return", "try", "while", "with", "yield", "match", "case",
    )

  private val pythonBuiltins =
    setOf(
      "abs", "all", "any", "bin", "bool", "chr", "dict", "enumerate", "filter", "float",
      "format", "hex", "input", "int", "isinstance", "len", "list", "map", "max", "min",
      "open", "ord", "pow", "print", "range", "repr", "reversed", "round", "set", "sorted",
      "str", "sum", "tuple", "type", "zip",
    )

  private val cKeywords =
    setOf(
      "auto", "break", "case", "char", "const", "continue", "default", "do", "double",
      "else", "enum", "extern", "float", "for", "goto", "if", "inline", "int", "long",
      "register", "restrict", "return", "short", "signed", "sizeof", "static", "struct",
      "switch", "typedef", "union", "unsigned", "void", "volatile", "while", "bool",
      "true", "false", "NULL", "size_t",
    )

  private val cBuiltins =
    setOf(
      "printf", "scanf", "fprintf", "fscanf", "sprintf", "snprintf", "fgets", "fputs",
      "puts", "putchar", "getchar", "malloc", "calloc", "realloc", "free", "strlen",
      "strcpy", "strncpy", "strcmp", "strncmp", "strcat", "memcpy", "memset", "abs",
      "sqrt", "pow", "exit", "atoi", "atof", "fopen", "fclose",
    )

  fun highlight(text: String, language: CodeLanguage, theme: AppTheme): AnnotatedString =
    when (language) {
      CodeLanguage.PYTHON -> highlightPython(text, theme)
      CodeLanguage.C -> highlightC(text, theme)
    }

  private fun highlightPython(text: String, theme: AppTheme): AnnotatedString {
    val n = text.length
    val defaultColor = theme.text
    val commentStyle = SpanStyle(color = theme.syntax.comment, fontStyle = FontStyle.Italic)
    val stringStyle = SpanStyle(color = theme.syntax.string)
    val numberStyle = SpanStyle(color = theme.syntax.number)
    val keywordStyle = SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)
    val functionStyle = SpanStyle(color = theme.syntax.function)
    val decoratorStyle = SpanStyle(color = theme.accent, fontWeight = FontWeight.Medium)

    return buildAnnotatedString {
      append(text)
      var i = 0
      while (i < n) {
        val ch = text[i]
        when {
          ch == '#' -> {
            val start = i
            while (i < n && text[i] != '\n') i++
            addStyle(commentStyle, start, i)
          }

          isPythonStringStart(text, i) -> {
            val start = i
            val prefixLen = if (ch == '\'' || ch == '"') 0 else 1
            val quoteChar = text[i + prefixLen]
            val isTriple =
              i + prefixLen + 2 < n &&
                text[i + prefixLen + 1] == quoteChar &&
                text[i + prefixLen + 2] == quoteChar
            i += prefixLen + if (isTriple) 3 else 1
            while (i < n) {
              if (!isTriple && text[i] == '\\' && i + 1 < n) {
                i += 2
                continue
              }
              if (isTriple) {
                if (i + 2 < n && text[i] == quoteChar && text[i + 1] == quoteChar && text[i + 2] == quoteChar) {
                  i += 3
                  break
                }
                i++
              } else {
                if (text[i] == quoteChar || text[i] == '\n') {
                  if (text[i] == quoteChar) i++
                  break
                }
                i++
              }
            }
            addStyle(stringStyle, start, i)
          }

          ch == '@' && (i == 0 || text[i - 1] == '\n' || text[i - 1].isWhitespace()) -> {
            val start = i
            i++
            while (i < n && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '.')) i++
            addStyle(decoratorStyle, start, i)
          }

          ch.isDigit() || (ch == '.' && i + 1 < n && text[i + 1].isDigit()) -> {
            val start = i
            i = scanNumberEnd(text, i)
            addStyle(numberStyle, start, i)
          }

          isIdentStart(ch) -> {
            val start = i
            i++
            while (i < n && isIdentPart(text[i])) i++
            val word = text.substring(start, i)
            when {
              word in pythonKeywords -> addStyle(keywordStyle, start, i)
              word in pythonBuiltins -> addStyle(functionStyle, start, i)
              isFollowedByCallParen(text, i) -> addStyle(functionStyle, start, i)
              else -> addStyle(SpanStyle(color = defaultColor), start, i)
            }
          }

          else -> i++
        }
      }
    }
  }

  private fun highlightC(text: String, theme: AppTheme): AnnotatedString {
    val n = text.length
    val defaultColor = theme.text
    val commentStyle = SpanStyle(color = theme.syntax.comment, fontStyle = FontStyle.Italic)
    val stringStyle = SpanStyle(color = theme.syntax.string)
    val numberStyle = SpanStyle(color = theme.syntax.number)
    val keywordStyle = SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)
    val functionStyle = SpanStyle(color = theme.syntax.function)
    val directiveStyle = SpanStyle(color = theme.accent, fontWeight = FontWeight.SemiBold)

    return buildAnnotatedString {
      append(text)
      var i = 0
      while (i < n) {
        val ch = text[i]
        when {
          ch == '/' && i + 1 < n && text[i + 1] == '/' -> {
            val start = i
            while (i < n && text[i] != '\n') i++
            addStyle(commentStyle, start, i)
          }

          ch == '/' && i + 1 < n && text[i + 1] == '*' -> {
            val start = i
            i += 2
            while (i + 1 < n && !(text[i] == '*' && text[i + 1] == '/')) i++
            i = if (i + 1 < n) i + 2 else n
            addStyle(commentStyle, start, i)
          }

          ch == '#' && isLineStartWhitespace(text, i) -> {
            val start = i
            i++
            while (i < n && text[i].isWhitespace() && text[i] != '\n') i++
            while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
            addStyle(directiveStyle, start, i)
            while (i < n && text[i] != '\n') {
              if (text[i] == '<') {
                val incStart = i
                while (i < n && text[i] != '>' && text[i] != '\n') i++
                if (i < n && text[i] == '>') i++
                addStyle(stringStyle, incStart, i)
              } else if (text[i] == '"') {
                val strStart = i
                i = scanQuotedEnd(text, i, '"')
                addStyle(stringStyle, strStart, i)
              } else {
                i++
              }
            }
          }

          ch == '"' || ch == '\'' -> {
            val start = i
            i = scanQuotedEnd(text, i, ch)
            addStyle(stringStyle, start, i)
          }

          ch.isDigit() || (ch == '.' && i + 1 < n && text[i + 1].isDigit()) -> {
            val start = i
            i = scanNumberEnd(text, i)
            addStyle(numberStyle, start, i)
          }

          isIdentStart(ch) -> {
            val start = i
            i++
            while (i < n && isIdentPart(text[i])) i++
            val word = text.substring(start, i)
            when {
              word in cKeywords -> addStyle(keywordStyle, start, i)
              word in cBuiltins -> addStyle(functionStyle, start, i)
              isFollowedByCallParen(text, i) -> addStyle(functionStyle, start, i)
              else -> addStyle(SpanStyle(color = defaultColor), start, i)
            }
          }

          else -> i++
        }
      }
    }
  }

  private fun isPythonStringStart(text: String, i: Int): Boolean {
    val ch = text[i]
    if (ch == '"' || ch == '\'') return true
    if ((ch == 'f' || ch == 'F' || ch == 'r' || ch == 'R' || ch == 'b' || ch == 'B' || ch == 'u' || ch == 'U') &&
      i + 1 < text.length &&
      (text[i + 1] == '"' || text[i + 1] == '\'') &&
      (i == 0 || !isIdentPart(text[i - 1]))
    ) {
      return true
    }
    return false
  }

  private fun scanQuotedEnd(text: String, start: Int, quote: Char): Int {
    var i = start + 1
    while (i < text.length) {
      if (text[i] == '\\' && i + 1 < text.length) {
        i += 2
        continue
      }
      if (text[i] == quote || text[i] == '\n') {
        if (text[i] == quote) i++
        break
      }
      i++
    }
    return i
  }

  private fun scanNumberEnd(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
      val c = text[i]
      if (c.isLetterOrDigit() || c == '.' || c == '_') {
        i++
      } else {
        break
      }
    }
    return i
  }

  private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_'

  private fun isIdentPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

  private fun isFollowedByCallParen(text: String, indexAfterWord: Int): Boolean {
    var j = indexAfterWord
    while (j < text.length && (text[j] == ' ' || text[j] == '\t')) j++
    return j < text.length && text[j] == '('
  }

  private fun isLineStartWhitespace(text: String, idx: Int): Boolean {
    var p = idx - 1
    while (p >= 0 && text[p] != '\n') {
      if (!text[p].isWhitespace()) return false
      p--
    }
    return true
  }
}

class CodeSyntaxVisualTransformation(
  private val language: CodeLanguage,
  private val theme: AppTheme,
) : VisualTransformation {
  private var lastText: String? = null
  private var lastAnnotated: AnnotatedString? = null

  override fun filter(text: AnnotatedString): TransformedText {
    val raw = text.text
    val cached =
      if (lastText == raw && lastAnnotated != null) {
        lastAnnotated!!
      } else {
        CodeSyntaxHighlighter.highlight(raw, language, theme).also {
          lastText = raw
          lastAnnotated = it
        }
      }
    return TransformedText(cached, OffsetMapping.Identity)
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is CodeSyntaxVisualTransformation) return false
    return language == other.language && theme == other.theme
  }

  override fun hashCode(): Int = 31 * language.hashCode() + theme.hashCode()
}
