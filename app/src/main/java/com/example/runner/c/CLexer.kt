package com.example.runner.c

enum class CTokenType {
  EOF,
  IDENT,
  INT_LIT,
  FLOAT_LIT,
  CHAR_LIT,
  STRING_LIT,
  // Punctuation
  LPAREN, RPAREN, LBRACE, RBRACE, LBRACKET, RBRACKET,
  SEMICOLON, COMMA, DOT, ARROW, QUESTION, COLON,
  // Operators
  PLUS, MINUS, STAR, SLASH, PERCENT,
  PLUS_PLUS, MINUS_MINUS,
  EQ, PLUS_EQ, MINUS_EQ, STAR_EQ, SLASH_EQ, PERCENT_EQ,
  EQ_EQ, BANG_EQ, LT, LT_EQ, GT, GT_EQ,
  AND_AND, OR_OR, BANG,
  AMP, PIPE, CARET, TILDE, SHL, SHR,
}

data class CToken(
  val type: CTokenType,
  val lexeme: String,
  val line: Int,
  val intVal: Long = 0L,
  val doubleVal: Double = 0.0,
)

class CExecutionException(
  val codeKey: String,
  override val message: String,
  val line: Int? = null,
) : RuntimeException(message)

object CLexer {
  fun preprocessAndTokenize(source: String): List<CToken> {
    val defines = linkedMapOf<String, String>()
    val cleanedBuilder = StringBuilder(source.length)
    val lines = source.split('\n')

    var inBlockComment = false
    for (lineIdx in lines.indices) {
      val lineNo = lineIdx + 1
      val rawLine = lines[lineIdx]
      val stripped = stripCommentsFromLine(rawLine, inBlockComment)
      inBlockComment = stripped.second
      val codePart = stripped.first
      val trimmed = codePart.trimStart()

      if (trimmed.startsWith("#")) {
        handlePreprocessorDirective(trimmed, lineNo, defines)
        cleanedBuilder.append('\n')
      } else {
        cleanedBuilder.append(codePart).append('\n')
      }
    }

    val rawTokens = tokenizeRaw(cleanedBuilder.toString())
    if (defines.isEmpty()) return rawTokens

    // Expand simple object-like #define macros
    val expanded = ArrayList<CToken>(rawTokens.size)
    for (tok in rawTokens) {
      if (tok.type == CTokenType.IDENT && defines.containsKey(tok.lexeme)) {
        val macroBody = defines[tok.lexeme].orEmpty()
        val macroTokens = tokenizeRaw(macroBody, fixedLine = tok.line).dropLast(1) // drop EOF
        expanded.addAll(macroTokens)
      } else {
        expanded.add(tok)
      }
    }
    return expanded
  }

  private fun stripCommentsFromLine(line: String, startInBlock: Boolean): Pair<String, Boolean> {
    val out = StringBuilder(line.length)
    var i = 0
    var inBlock = startInBlock
    var inString = false
    var inChar = false

    while (i < line.length) {
      val c = line[i]
      if (inBlock) {
        if (c == '*' && i + 1 < line.length && line[i + 1] == '/') {
          inBlock = false
          out.append("  ")
          i += 2
        } else {
          out.append(' ')
          i++
        }
      } else if (inString) {
        out.append(c)
        if (c == '\\' && i + 1 < line.length) {
          out.append(line[i + 1])
          i += 2
        } else {
          if (c == '"') inString = false
          i++
        }
      } else if (inChar) {
        out.append(c)
        if (c == '\\' && i + 1 < line.length) {
          out.append(line[i + 1])
          i += 2
        } else {
          if (c == '\'') inChar = false
          i++
        }
      } else {
        if (c == '/' && i + 1 < line.length && line[i + 1] == '/') {
          break
        } else if (c == '/' && i + 1 < line.length && line[i + 1] == '*') {
          inBlock = true
          out.append("  ")
          i += 2
        } else {
          if (c == '"') inString = true else if (c == '\'') inChar = true
          out.append(c)
          i++
        }
      }
    }
    return out.toString() to inBlock
  }

  private fun handlePreprocessorDirective(
    trimmed: String,
    lineNo: Int,
    defines: MutableMap<String, String>,
  ) {
    val body = trimmed.removePrefix("#").trim()
    when {
      body.startsWith("include") -> {
        val header =
          body.removePrefix("include").trim().trim('<', '>', '"')
        val supportedHeaders =
          setOf(
            "stdio.h", "stdlib.h", "string.h", "math.h",
            "ctype.h", "stdbool.h", "limits.h", "stdint.h",
          )
        if (header.isNotEmpty() && header !in supportedHeaders) {
          throw CExecutionException(
            codeKey = "C_HEADER",
            message = "Unsupported header <$header> (offline stdlib only)",
            line = lineNo,
          )
        }
      }
      body.startsWith("define") -> {
        val rest = body.removePrefix("define").trim()
        val spaceIdx = rest.indexOfFirst { it.isWhitespace() }
        if (spaceIdx > 0) {
          val name = rest.substring(0, spaceIdx)
          val value = rest.substring(spaceIdx + 1).trim()
          if (!name.contains('(')) {
            defines[name] = value
          }
        }
      }
    }
  }

  private fun tokenizeRaw(source: String, fixedLine: Int? = null): List<CToken> {
    val tokens = ArrayList<CToken>()
    var i = 0
    var line = fixedLine ?: 1
    val n = source.length

    while (i < n) {
      val c = source[i]
      when {
        c == '\n' -> {
          if (fixedLine == null) line++
          i++
        }
        c.isWhitespace() -> i++
        c.isLetter() || c == '_' -> {
          val start = i
          while (i < n && (source[i].isLetterOrDigit() || source[i] == '_')) i++
          tokens.add(CToken(CTokenType.IDENT, source.substring(start, i), line))
        }
        c.isDigit() || (c == '.' && i + 1 < n && source[i + 1].isDigit()) -> {
          val start = i
          var isFloat = c == '.'
          if (c == '0' && i + 1 < n && (source[i + 1] == 'x' || source[i + 1] == 'X')) {
            i += 2
            while (i < n && (source[i].isDigit() || source[i] in 'a'..'f' || source[i] in 'A'..'F')) i++
            val hexStr = source.substring(start + 2, i)
            while (i < n && (source[i] == 'u' || source[i] == 'U' || source[i] == 'l' || source[i] == 'L')) i++
            val parsed = hexStr.toLongOrNull(16) ?: 0L
            tokens.add(CToken(CTokenType.INT_LIT, source.substring(start, i), line, intVal = parsed))
          } else {
            while (i < n && source[i].isDigit()) i++
            if (i < n && source[i] == '.') {
              isFloat = true
              i++
              while (i < n && source[i].isDigit()) i++
            }
            if (i < n && (source[i] == 'e' || source[i] == 'E')) {
              isFloat = true
              i++
              if (i < n && (source[i] == '+' || source[i] == '-')) i++
              while (i < n && source[i].isDigit()) i++
            }
            val numBody = source.substring(start, i)
            if (i < n && (source[i] == 'f' || source[i] == 'F')) {
              isFloat = true
              i++
            } else {
              while (i < n && (source[i] == 'u' || source[i] == 'U' || source[i] == 'l' || source[i] == 'L')) i++
            }
            if (isFloat) {
              val d = numBody.toDoubleOrNull() ?: 0.0
              tokens.add(CToken(CTokenType.FLOAT_LIT, source.substring(start, i), line, doubleVal = d))
            } else {
              val l = numBody.toLongOrNull() ?: 0L
              tokens.add(CToken(CTokenType.INT_LIT, source.substring(start, i), line, intVal = l))
            }
          }
        }
        c == '"' -> {
          val startLine = line
          i++
          val sb = StringBuilder()
          while (i < n && source[i] != '"') {
            if (source[i] == '\n') {
              throw CExecutionException("C_SYNTAX", "Unterminated string literal", startLine)
            }
            if (source[i] == '\\' && i + 1 < n) {
              val (escaped, advance) = parseEscape(source, i + 1)
              sb.append(escaped)
              i += 1 + advance
            } else {
              sb.append(source[i])
              i++
            }
          }
          if (i >= n) throw CExecutionException("C_SYNTAX", "Unterminated string literal", startLine)
          i++
          tokens.add(CToken(CTokenType.STRING_LIT, sb.toString(), startLine))
        }
        c == '\'' -> {
          val startLine = line
          i++
          if (i >= n) throw CExecutionException("C_SYNTAX", "Unterminated char literal", startLine)
          val ch =
            if (source[i] == '\\' && i + 1 < n) {
              val (escaped, advance) = parseEscape(source, i + 1)
              i += 1 + advance
              escaped
            } else {
              source[i++]
            }
          if (i >= n || source[i] != '\'') {
            throw CExecutionException("C_SYNTAX", "Invalid character literal", startLine)
          }
          i++
          tokens.add(CToken(CTokenType.CHAR_LIT, ch.toString(), startLine, intVal = ch.code.toLong()))
        }
        else -> {
          val two = if (i + 1 < n) source.substring(i, i + 2) else ""
          val twoType =
            when (two) {
              "++" -> CTokenType.PLUS_PLUS
              "--" -> CTokenType.MINUS_MINUS
              "+=" -> CTokenType.PLUS_EQ
              "-=" -> CTokenType.MINUS_EQ
              "*=" -> CTokenType.STAR_EQ
              "/=" -> CTokenType.SLASH_EQ
              "%=" -> CTokenType.PERCENT_EQ
              "==" -> CTokenType.EQ_EQ
              "!=" -> CTokenType.BANG_EQ
              "<=" -> CTokenType.LT_EQ
              ">=" -> CTokenType.GT_EQ
              "&&" -> CTokenType.AND_AND
              "||" -> CTokenType.OR_OR
              "<<" -> CTokenType.SHL
              ">>" -> CTokenType.SHR
              "->" -> CTokenType.ARROW
              else -> null
            }
          if (twoType != null) {
            tokens.add(CToken(twoType, two, line))
            i += 2
          } else {
            val oneType =
              when (c) {
                '(' -> CTokenType.LPAREN
                ')' -> CTokenType.RPAREN
                '{' -> CTokenType.LBRACE
                '}' -> CTokenType.RBRACE
                '[' -> CTokenType.LBRACKET
                ']' -> CTokenType.RBRACKET
                ';' -> CTokenType.SEMICOLON
                ',' -> CTokenType.COMMA
                '.' -> CTokenType.DOT
                '?' -> CTokenType.QUESTION
                ':' -> CTokenType.COLON
                '+' -> CTokenType.PLUS
                '-' -> CTokenType.MINUS
                '*' -> CTokenType.STAR
                '/' -> CTokenType.SLASH
                '%' -> CTokenType.PERCENT
                '=' -> CTokenType.EQ
                '<' -> CTokenType.LT
                '>' -> CTokenType.GT
                '!' -> CTokenType.BANG
                '&' -> CTokenType.AMP
                '|' -> CTokenType.PIPE
                '^' -> CTokenType.CARET
                '~' -> CTokenType.TILDE
                else ->
                  throw CExecutionException("C_SYNTAX", "Unexpected character '$c'", line)
              }
            tokens.add(CToken(oneType, c.toString(), line))
            i++
          }
        }
      }
    }

    tokens.add(CToken(CTokenType.EOF, "", line))
    return tokens
  }

  private fun parseEscape(source: String, idx: Int): Pair<Char, Int> {
    val ch = source[idx]
    return when (ch) {
      'n' -> '\n' to 1
      't' -> '\t' to 1
      'r' -> '\r' to 1
      '0' -> '\u0000' to 1
      '\\' -> '\\' to 1
      '"' -> '"' to 1
      '\'' -> '\'' to 1
      else -> ch to 1
    }
  }
}
