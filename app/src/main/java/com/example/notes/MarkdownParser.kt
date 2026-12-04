package com.example.notes

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.storage.CodeLanguage
import com.example.theme.AppTheme
import com.example.theme.CodeFontFamily

sealed interface MarkdownBlock {
  data class Heading(val level: Int, val text: String) : MarkdownBlock

  data class Paragraph(val text: String) : MarkdownBlock

  data class BulletItem(val text: String) : MarkdownBlock

  data class NumberedItem(val number: String, val text: String) : MarkdownBlock

  data class BlockQuote(val text: String) : MarkdownBlock

  data object Divider : MarkdownBlock

  data class CodeFence(
    val languageLabel: String,
    val codeLanguage: CodeLanguage?,
    val code: String,
  ) : MarkdownBlock
}

object MarkdownParser {
  private val numberedRegex = Regex("^(\\d+)\\.\\s+(.*)$")

  fun parseBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
      if (paragraphBuffer.isNotEmpty()) {
        blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
        paragraphBuffer.clear()
      }
    }

    var i = 0
    while (i < lines.size) {
      val line = lines[i]
      val trimmed = line.trim()

      if (trimmed.startsWith("```")) {
        flushParagraph()
        val langTag = trimmed.removePrefix("```").trim().lowercase()
        val codeLines = mutableListOf<String>()
        i++
        while (i < lines.size && !lines[i].trim().startsWith("```")) {
          codeLines.add(lines[i])
          i++
        }
        val codeLanguage =
          when (langTag) {
            "python", "py" -> CodeLanguage.PYTHON
            "c" -> CodeLanguage.C
            else -> null
          }
        blocks.add(
          MarkdownBlock.CodeFence(
            languageLabel = langTag.ifEmpty { "code" },
            codeLanguage = codeLanguage,
            code = codeLines.joinToString("\n"),
          ),
        )
        i++
        continue
      }

      when {
        trimmed.isEmpty() -> flushParagraph()
        trimmed == "---" || trimmed == "***" -> {
          flushParagraph()
          blocks.add(MarkdownBlock.Divider)
        }
        trimmed.startsWith("### ") -> {
          flushParagraph()
          blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
        }
        trimmed.startsWith("## ") -> {
          flushParagraph()
          blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
        }
        trimmed.startsWith("# ") -> {
          flushParagraph()
          blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
        }
        trimmed.startsWith("> ") -> {
          flushParagraph()
          blocks.add(MarkdownBlock.BlockQuote(trimmed.removePrefix("> ").trim()))
        }
        trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
          flushParagraph()
          blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
        }
        numberedRegex.matches(trimmed) -> {
          flushParagraph()
          val m = numberedRegex.matchEntire(trimmed)!!
          blocks.add(MarkdownBlock.NumberedItem(m.groupValues[1], m.groupValues[2].trim()))
        }
        else -> paragraphBuffer.add(line)
      }
      i++
    }
    flushParagraph()
    return blocks
  }

  fun formatInline(text: String, theme: AppTheme): AnnotatedString {
    return buildAnnotatedString {
      var i = 0
      val n = text.length
      while (i < n) {
        when {
          text.startsWith("**", i) -> {
            val end = text.indexOf("**", i + 2)
            if (end != -1) {
              val startSpan = length
              append(text.substring(i + 2, end))
              addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = theme.text), startSpan, length)
              i = end + 2
            } else {
              append(text[i++])
            }
          }
          text[i] == '*' && (i + 1 >= n || text[i + 1] != '*') -> {
            val end = text.indexOf('*', i + 1)
            if (end != -1) {
              val startSpan = length
              append(text.substring(i + 1, end))
              addStyle(SpanStyle(fontStyle = FontStyle.Italic, color = theme.text), startSpan, length)
              i = end + 1
            } else {
              append(text[i++])
            }
          }
          text[i] == '`' -> {
            val end = text.indexOf('`', i + 1)
            if (end != -1) {
              val startSpan = length
              append(text.substring(i + 1, end))
              addStyle(
                SpanStyle(
                  fontFamily = CodeFontFamily,
                  background = theme.surfaceVariant,
                  color = theme.accent,
                ),
                startSpan,
                length,
              )
              i = end + 1
            } else {
              append(text[i++])
            }
          }
          text[i] == '[' -> {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket != -1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
              val closeParen = text.indexOf(')', closeBracket + 2)
              if (closeParen != -1) {
                val startSpan = length
                append(text.substring(i + 1, closeBracket))
                addStyle(
                  SpanStyle(
                    color = theme.primary,
                    textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.Medium,
                  ),
                  startSpan,
                  length,
                )
                i = closeParen + 1
                continue
              }
            }
            append(text[i++])
          }
          else -> append(text[i++])
        }
      }
    }
  }
}
