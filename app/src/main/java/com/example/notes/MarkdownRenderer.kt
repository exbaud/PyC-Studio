package com.example.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.CodeSyntaxHighlighter
import com.example.storage.CodeLanguage
import com.example.theme.CodeFontFamily
import com.example.theme.LocalAppTheme

@Composable
fun MarkdownDocumentView(
  markdown: String,
  onRunCodeBlock: (CodeLanguage, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val blocks = remember(markdown) { MarkdownParser.parseBlocks(markdown) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    blocks.forEachIndexed { index, block ->
      when (block) {
        is MarkdownBlock.Heading -> {
          val style =
            when (block.level) {
              1 -> MaterialTheme.typography.headlineSmall
              2 -> MaterialTheme.typography.titleLarge
              else -> MaterialTheme.typography.titleMedium
            }
          Text(
            text = MarkdownParser.formatInline(block.text, theme),
            style = style,
            color = if (block.level == 1) theme.primary else theme.text,
          )
        }
        is MarkdownBlock.Paragraph -> {
          Text(
            text = MarkdownParser.formatInline(block.text, theme),
            style = MaterialTheme.typography.bodyLarge,
            color = theme.text,
          )
        }
        is MarkdownBlock.BulletItem -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "•",
              style = MaterialTheme.typography.bodyLarge,
              color = theme.primary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = MarkdownParser.formatInline(block.text, theme),
              style = MaterialTheme.typography.bodyLarge,
              color = theme.text,
              modifier = Modifier.weight(1f),
            )
          }
        }
        is MarkdownBlock.NumberedItem -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "${block.number}.",
              style = MaterialTheme.typography.bodyLarge,
              color = theme.accent,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = MarkdownParser.formatInline(block.text, theme),
              style = MaterialTheme.typography.bodyLarge,
              color = theme.text,
              modifier = Modifier.weight(1f),
            )
          }
        }
        is MarkdownBlock.BlockQuote -> {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = theme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, theme.accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = MarkdownParser.formatInline(block.text, theme),
              style = MaterialTheme.typography.bodyMedium,
              color = theme.text,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
        MarkdownBlock.Divider -> {
          HorizontalDivider(color = theme.surfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
        }
        is MarkdownBlock.CodeFence -> {
          ExecutableCodeBlockCard(
            languageLabel = block.languageLabel,
            codeLanguage = block.codeLanguage,
            code = block.code,
            onRunClick = {
              if (block.codeLanguage != null) {
                onRunCodeBlock(block.codeLanguage, block.code)
              }
            },
            testTagSuffix = index.toString(),
          )
        }
      }
    }
  }
}

@Composable
fun ExecutableCodeBlockCard(
  languageLabel: String,
  codeLanguage: CodeLanguage?,
  code: String,
  onRunClick: () -> Unit,
  runButtonTextRes: Int = R.string.notes_run_code_block,
  testTagSuffix: String = "0",
  modifier: Modifier = Modifier,
) {
  val theme = LocalAppTheme.current
  val highlighted =
    remember(code, codeLanguage, theme) {
      if (codeLanguage != null) {
        CodeSyntaxHighlighter.highlight(code, codeLanguage, theme)
      } else {
        null
      }
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = theme.background,
    border = BorderStroke(1.dp, theme.surfaceVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(theme.surfaceVariant.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        val badgeColor =
          when (codeLanguage) {
            CodeLanguage.PYTHON -> theme.primary
            CodeLanguage.C -> theme.accent
            null -> theme.textMuted
          }
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(badgeColor.copy(alpha = 0.18f))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = languageLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = badgeColor,
          )
        }

        if (codeLanguage != null) {
          Button(
            onClick = onRunClick,
            shape = RoundedCornerShape(10.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = theme.primary,
                contentColor = theme.background,
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier =
              Modifier
                .heightIn(min = 38.dp)
                .testTag("note_run_block_$testTagSuffix"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = stringResource(R.string.cd_run_code),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(runButtonTextRes),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(12.dp),
      ) {
        if (highlighted != null) {
          Text(
            text = highlighted,
            fontFamily = CodeFontFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp,
          )
        } else {
          Text(
            text = code,
            fontFamily = CodeFontFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = theme.text,
          )
        }
      }
    }
  }
}
