package com.example.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SyntaxHighlightedCodePreview(
  previewTheme: AppTheme,
  isPython: Boolean,
  modifier: Modifier = Modifier,
) {
  val codeLines =
    if (isPython) {
      buildPythonPreviewLines(previewTheme)
    } else {
      buildCPreviewLines(previewTheme)
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(previewTheme.background)
        .border(1.dp, previewTheme.surfaceVariant, RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
  ) {
    codeLines.forEachIndexed { idx, annotatedLine ->
      Text(
        text =
          buildAnnotatedString {
            withStyle(SpanStyle(color = previewTheme.textMuted.copy(alpha = 0.65f))) {
              append("${idx + 1}  ")
            }
            append(annotatedLine)
          },
        style =
          TextStyle(
            fontFamily = CodeFontFamily,
            fontSize = 12.sp,
            lineHeight = 18.sp,
          ),
      )
    }
  }
}

private fun buildPythonPreviewLines(theme: AppTheme): List<AnnotatedString> =
  listOf(
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.syntax.comment)) { append("# Calcul rapide") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)) {
        append("def ")
      }
      withStyle(SpanStyle(color = theme.syntax.function)) { append("carre") }
      withStyle(SpanStyle(color = theme.text)) { append("(n):") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.text)) { append("    ") }
      withStyle(SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)) {
        append("return ")
      }
      withStyle(SpanStyle(color = theme.text)) { append("n * ") }
      withStyle(SpanStyle(color = theme.syntax.number)) { append("2") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.syntax.function)) { append("print") }
      withStyle(SpanStyle(color = theme.text)) { append("(") }
      withStyle(SpanStyle(color = theme.syntax.string)) { append("\"OK:\"") }
      withStyle(SpanStyle(color = theme.text)) { append(", ") }
      withStyle(SpanStyle(color = theme.syntax.function)) { append("carre") }
      withStyle(SpanStyle(color = theme.text)) { append("(") }
      withStyle(SpanStyle(color = theme.syntax.number)) { append("21") }
      withStyle(SpanStyle(color = theme.text)) { append("))") }
    },
  )

private fun buildCPreviewLines(theme: AppTheme): List<AnnotatedString> =
  listOf(
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.syntax.comment)) { append("// Calcul rapide") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)) {
        append("int ")
      }
      withStyle(SpanStyle(color = theme.syntax.function)) { append("main") }
      withStyle(SpanStyle(color = theme.text)) { append("(") }
      withStyle(SpanStyle(color = theme.syntax.keyword)) { append("void") }
      withStyle(SpanStyle(color = theme.text)) { append(") {") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.text)) { append("    ") }
      withStyle(SpanStyle(color = theme.syntax.function)) { append("printf") }
      withStyle(SpanStyle(color = theme.text)) { append("(") }
      withStyle(SpanStyle(color = theme.syntax.string)) { append("\"OK %d\"") }
      withStyle(SpanStyle(color = theme.text)) { append(", ") }
      withStyle(SpanStyle(color = theme.syntax.number)) { append("42") }
      withStyle(SpanStyle(color = theme.text)) { append(");") }
    },
    buildAnnotatedString {
      withStyle(SpanStyle(color = theme.text)) { append("    ") }
      withStyle(SpanStyle(color = theme.syntax.keyword, fontWeight = FontWeight.SemiBold)) {
        append("return ")
      }
      withStyle(SpanStyle(color = theme.syntax.number)) { append("0") }
      withStyle(SpanStyle(color = theme.text)) { append(";") }
    },
  )
