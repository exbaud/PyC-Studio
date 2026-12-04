package com.example.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.notes.MarkdownBlock
import com.example.notes.MarkdownParser
import com.example.storage.CodeLanguage
import java.io.File
import java.io.FileOutputStream

class ExportManager(private val appContext: Context) {

  private fun exportsDir(): File = File(appContext.cacheDir, "exports").apply { mkdirs() }

  fun sanitizeBaseName(raw: String, fallback: String): String {
    val cleaned =
      raw.trim()
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    return cleaned.ifEmpty { fallback }
  }

  fun createCodeExportFile(
    fileName: String,
    content: String,
    language: CodeLanguage,
  ): File {
    val cleanBase = sanitizeBaseName(fileName, "script")
    val normalizedName =
      if (cleanBase.endsWith(".${language.extension}", ignoreCase = true)) {
        cleanBase
      } else {
        "$cleanBase.${language.extension}"
      }
    val outFile = File(exportsDir(), normalizedName)
    outFile.writeText(content, Charsets.UTF_8)
    return outFile
  }

  fun createMarkdownExportFile(
    title: String,
    tags: List<String>,
    markdownContent: String,
  ): File {
    val cleanBase = sanitizeBaseName(title.removeSuffix(".md"), "note")
    val outFile = File(exportsDir(), "$cleanBase.md")
    val header =
      buildString {
        if (tags.isNotEmpty()) {
          append("<!-- tags: ")
          append(tags.joinToString(", ") { "#$it" })
          append(" -->\n\n")
        }
        append(markdownContent)
        if (!markdownContent.endsWith("\n")) append("\n")
      }
    outFile.writeText(header, Charsets.UTF_8)
    return outFile
  }

  fun createNotePdfExportFile(
    title: String,
    tags: List<String>,
    linkedFileName: String?,
    markdownContent: String,
  ): File {
    val cleanBase = sanitizeBaseName(title.removeSuffix(".pdf"), "note")
    val outFile = File(exportsDir(), "$cleanBase.pdf")

    val pageWidth = 595
    val pageHeight = 842
    val marginX = 44f
    val marginTop = 48f
    val marginBottom = 48f
    val maxWidth = pageWidth - marginX * 2f

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 26, 36)
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val metaPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(92, 102, 120)
        textSize = 10.5f
        typeface = Typeface.DEFAULT
      }
    val h1Paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 34, 56)
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val h2Paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(34, 44, 66)
        textSize = 13.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val bodyPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(36, 40, 48)
        textSize = 11.5f
        typeface = Typeface.DEFAULT
      }
    val codePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(25, 32, 48)
        textSize = 10f
        typeface = Typeface.MONOSPACE
      }
    val codeBgPaint =
      Paint().apply {
        color = Color.rgb(240, 243, 248)
        style = Paint.Style.FILL
      }
    val dividerPaint =
      Paint().apply {
        color = Color.rgb(208, 214, 224)
        strokeWidth = 1f
      }

    val blocks = MarkdownParser.parseBlocks(markdownContent)
    try {
      val document = PdfDocument()
      try {
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var cursorY = marginTop

        fun ensureSpace(neededHeight: Float) {
          if (cursorY + neededHeight > pageHeight - marginBottom) {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            cursorY = marginTop
          }
        }

        fun drawWrappedText(
          text: String,
          paint: Paint,
          indentX: Float = 0f,
          lineSpacing: Float = 5f,
          maxLineWidth: Float = maxWidth - indentX,
        ) {
          val lineHeight = paint.fontSpacing + lineSpacing
          val paragraphs = text.split('\n')
          for (paragraph in paragraphs) {
            if (paragraph.isEmpty()) {
              ensureSpace(lineHeight)
              cursorY += lineHeight * 0.6f
              continue
            }
            var start = 0
            while (start < paragraph.length) {
              val count = paint.breakText(paragraph, start, paragraph.length, true, maxLineWidth, null).coerceAtLeast(1)
              val rawSlice = paragraph.substring(start, start + count)
              val endIndex =
                if (start + count < paragraph.length && rawSlice.contains(' ')) {
                  val lastSpace = rawSlice.lastIndexOf(' ')
                  if (lastSpace > 0) start + lastSpace + 1 else start + count
                } else {
                  start + count
                }
              val line = paragraph.substring(start, endIndex).trimEnd()
              ensureSpace(lineHeight)
              canvas.drawText(line, marginX + indentX, cursorY, paint)
              cursorY += lineHeight
              start = endIndex
            }
          }
        }

        drawWrappedText(title.ifBlank { "Note" }, titlePaint, lineSpacing = 6f)
        if (tags.isNotEmpty()) {
          val tagsLine = appContext.getString(R.string.export_pdf_tags_label, tags.joinToString(", ") { "#$it" })
          drawWrappedText(tagsLine, metaPaint, lineSpacing = 3f)
        }
        if (!linkedFileName.isNullOrBlank()) {
          val linkedLine = appContext.getString(R.string.export_pdf_linked_label, linkedFileName)
          drawWrappedText(linkedLine, metaPaint, lineSpacing = 3f)
        }
        cursorY += 4f
        ensureSpace(8f)
        canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, dividerPaint)
        cursorY += 16f

        for (block in blocks) {
          when (block) {
            is MarkdownBlock.Heading -> {
              cursorY += 4f
              val paint = if (block.level <= 1) h1Paint else h2Paint
              drawWrappedText(stripMarkdownMarkers(block.text), paint, lineSpacing = 5f)
              cursorY += 2f
            }
            is MarkdownBlock.Paragraph -> {
              drawWrappedText(stripMarkdownMarkers(block.text), bodyPaint, lineSpacing = 4f)
              cursorY += 4f
            }
            is MarkdownBlock.BulletItem -> {
              drawWrappedText("• ${stripMarkdownMarkers(block.text)}", bodyPaint, indentX = 12f, lineSpacing = 4f)
            }
            is MarkdownBlock.NumberedItem -> {
              drawWrappedText("${block.number}. ${stripMarkdownMarkers(block.text)}", bodyPaint, indentX = 12f, lineSpacing = 4f)
            }
            is MarkdownBlock.BlockQuote -> {
              drawWrappedText("“${stripMarkdownMarkers(block.text)}”", metaPaint, indentX = 14f, lineSpacing = 4f)
              cursorY += 4f
            }
            MarkdownBlock.Divider -> {
              ensureSpace(12f)
              canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, dividerPaint)
              cursorY += 12f
            }
            is MarkdownBlock.CodeFence -> {
              val langHeader = block.languageLabel.uppercase()
              drawWrappedText("[$langHeader]", metaPaint, lineSpacing = 2f)
              val codeLines = block.code.split('\n')
              val codeLineHeight = codePaint.fontSpacing + 3f
              val totalBlockHeight = (codeLines.size * codeLineHeight + 12f).coerceAtMost(pageHeight - marginTop - marginBottom)
              ensureSpace(totalBlockHeight.coerceAtMost(codeLineHeight * 3f))
              for (codeLine in codeLines) {
                ensureSpace(codeLineHeight + 4f)
                canvas.drawRect(
                  marginX,
                  cursorY - codePaint.fontSpacing + 2f,
                  pageWidth - marginX,
                  cursorY + 5f,
                  codeBgPaint,
                )
                val safeLine =
                  if (codePaint.measureText(codeLine) <= maxWidth - 12f) {
                    codeLine
                  } else {
                    val fit = codePaint.breakText(codeLine, true, maxWidth - 16f, null)
                    codeLine.take(fit)
                  }
                canvas.drawText(safeLine, marginX + 6f, cursorY, codePaint)
                cursorY += codeLineHeight
              }
              cursorY += 8f
            }
          }
        }

        document.finishPage(page)
        FileOutputStream(outFile).use { stream ->
          document.writeTo(stream)
        }
      } finally {
        runCatching { document.close() }
      }
    } catch (_: IllegalStateException) {
      writeFallbackPdf(outFile, title, tags, linkedFileName, blocks)
    } catch (_: UnsatisfiedLinkError) {
      writeFallbackPdf(outFile, title, tags, linkedFileName, blocks)
    }
    return outFile
  }

  private fun writeFallbackPdf(
    outFile: File,
    title: String,
    tags: List<String>,
    linkedFileName: String?,
    blocks: List<MarkdownBlock>,
  ) {
    val lines = mutableListOf<String>()
    lines.add(title.ifBlank { "Note" })
    if (tags.isNotEmpty()) lines.add(tags.joinToString(", ") { "#$it" })
    if (!linkedFileName.isNullOrBlank()) lines.add(linkedFileName)
    lines.add("")
    blocks.forEach { block ->
      when (block) {
        is MarkdownBlock.Heading -> lines.add(stripMarkdownMarkers(block.text))
        is MarkdownBlock.Paragraph -> lines.addAll(stripMarkdownMarkers(block.text).split('\n'))
        is MarkdownBlock.BulletItem -> lines.add("* ${stripMarkdownMarkers(block.text)}")
        is MarkdownBlock.NumberedItem -> lines.add("${block.number}. ${stripMarkdownMarkers(block.text)}")
        is MarkdownBlock.BlockQuote -> lines.add("> ${stripMarkdownMarkers(block.text)}")
        MarkdownBlock.Divider -> lines.add("---")
        is MarkdownBlock.CodeFence -> {
          lines.add("[${block.languageLabel.uppercase()}]")
          lines.addAll(block.code.split('\n'))
        }
      }
    }

    val contentStream =
      buildString {
        append("BT\n/F1 11 Tf\n44 790 Td\n15 TL\n")
        lines.take(48).forEachIndexed { index, raw ->
          val safe =
            raw
              .replace("\\", "\\\\")
              .replace("(", "\\(")
              .replace(")", "\\)")
              .replace(Regex("[^\\x20-\\x7E]"), "?")
          if (index == 0) {
            append("($safe) Tj\n")
          } else {
            append("T* ($safe) Tj\n")
          }
        }
        append("ET\n")
      }
    val streamBytes = contentStream.toByteArray(Charsets.US_ASCII)
    val objects =
      listOf(
        "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
        "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
        "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
        "4 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n${contentStream}endstream\nendobj\n",
        "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
      )

    val pdfBuilder = StringBuilder("%PDF-1.4\n")
    val offsets = mutableListOf<Int>()
    for (obj in objects) {
      offsets.add(pdfBuilder.length)
      pdfBuilder.append(obj)
    }
    val xrefOffset = pdfBuilder.length
    pdfBuilder.append("xref\n0 ${objects.size + 1}\n")
    pdfBuilder.append("0000000000 65535 f \n")
    for (offset in offsets) {
      pdfBuilder.append(String.format(java.util.Locale.US, "%010d 00000 n \n", offset))
    }
    pdfBuilder.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
    outFile.writeText(pdfBuilder.toString(), Charsets.US_ASCII)
  }

  fun getUriForFile(file: File): Uri =
    FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)

  fun shareFile(
    launcherContext: Context,
    file: File,
    mimeType: String,
    chooserTitle: String,
  ): Boolean {
    return try {
      val uri = getUriForFile(file)
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = mimeType
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, file.name)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser =
        Intent.createChooser(shareIntent, chooserTitle).apply {
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          if (launcherContext !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
      launcherContext.startActivity(chooser)
      true
    } catch (_: ActivityNotFoundException) {
      false
    } catch (_: IllegalArgumentException) {
      false
    }
  }

  private fun stripMarkdownMarkers(text: String): String =
    text
      .replace("**", "")
      .replace("`", "")
      .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
}
