package com.example.runner.c

class CParser(private val tokens: List<CToken>) {
  private var pos = 0
  private val structs = linkedMapOf<String, CStructDef>()
  private val typedefs = linkedMapOf<String, CType>()

  init {
    typedefs["size_t"] = CType.LongType
    typedefs["bool"] = CType.BoolType
    typedefs["_Bool"] = CType.BoolType
  }

  private fun peek(offset: Int = 0): CToken =
    tokens.getOrElse(pos + offset) { tokens.last() }

  private fun advance(): CToken =
    peek().also { if (pos < tokens.lastIndex) pos++ }

  private fun match(type: CTokenType): Boolean {
    if (peek().type == type) {
      advance()
      return true
    }
    return false
  }

  private fun expect(type: CTokenType, msg: String): CToken {
    val cur = peek()
    if (cur.type != type) {
      throw CExecutionException("C_SYNTAX", "$msg (found '${cur.lexeme.ifEmpty { "EOF" }}')", cur.line)
    }
    return advance()
  }

  fun parseProgram(): CProgram {
    val globals = mutableListOf<CStmt.VarDecl>()
    val functions = linkedMapOf<String, CFunctionDef>()

    while (peek().type != CTokenType.EOF) {
      val line = peek().line
      when {
        peek().lexeme == "typedef" -> parseTypedef()
        peek().lexeme == "struct" && isStandaloneStructDef() -> parseStructDecl()
        else -> {
          val baseType = parseTypeSpecifier()
          val declPtrType = parsePointerStars(baseType)
          val nameTok = expect(CTokenType.IDENT, "Expected identifier")
          if (peek().type == CTokenType.LPAREN) {
            // Function prototype or definition
            advance() // '('
            val params = parseParamList()
            expect(CTokenType.RPAREN, "Expected ')' after parameters")
            if (match(CTokenType.SEMICOLON)) {
              // Prototype only: ignore cleanly
            } else {
              val body = parseBlock()
              functions[nameTok.lexeme] = CFunctionDef(nameTok.lexeme, declPtrType, params, body, line)
            }
          } else {
            val items = mutableListOf<CVarDeclItem>()
            items.add(finishVarDeclItem(nameTok.lexeme, declPtrType))
            while (match(CTokenType.COMMA)) {
              val itemType = parsePointerStars(baseType)
              val nextName = expect(CTokenType.IDENT, "Expected variable name")
              items.add(finishVarDeclItem(nextName.lexeme, itemType))
            }
            expect(CTokenType.SEMICOLON, "Expected ';' after global declaration")
            globals.add(CStmt.VarDecl(items, line))
          }
        }
      }
    }

    return CProgram(structs = structs, globals = globals, functions = functions)
  }

  private fun isStandaloneStructDef(): Boolean {
    if (peek().lexeme != "struct") return false
    if (peek(1).type == CTokenType.LBRACE) return true
    if (peek(1).type == CTokenType.IDENT && peek(2).type == CTokenType.LBRACE) {
      // Check if closing '}' is followed directly by ';'
      var depth = 0
      var i = pos + 2
      while (i < tokens.size) {
        when (tokens[i].type) {
          CTokenType.LBRACE -> depth++
          CTokenType.RBRACE -> {
            depth--
            if (depth == 0) {
              return tokens.getOrNull(i + 1)?.type == CTokenType.SEMICOLON
            }
          }
          else -> Unit
        }
        i++
      }
    }
    return false
  }

  private fun parseTypedef() {
    val line = advance().line // typedef
    if (peek().lexeme == "struct") {
      advance()
      val structName =
        if (peek().type == CTokenType.IDENT && peek(1).type == CTokenType.LBRACE) {
          advance().lexeme
        } else {
          "__anon_struct_$line"
        }
      if (peek().type == CTokenType.LBRACE) {
        val fields = parseStructFields()
        structs[structName] = CStructDef(structName, fields)
      } else {
        val existingName = expect(CTokenType.IDENT, "Expected struct name").lexeme
        val alias = parsePointerStars(CType.StructType(existingName))
        val aliasTok = expect(CTokenType.IDENT, "Expected typedef alias")
        typedefs[aliasTok.lexeme] = alias
        expect(CTokenType.SEMICOLON, "Expected ';'")
        return
      }
      val aliasBase = CType.StructType(structName)
      val aliasType = parsePointerStars(aliasBase)
      val aliasTok = expect(CTokenType.IDENT, "Expected typedef alias")
      typedefs[aliasTok.lexeme] = aliasType
      expect(CTokenType.SEMICOLON, "Expected ';' after typedef")
    } else {
      val base = parseTypeSpecifier()
      val full = parsePointerStars(base)
      val aliasTok = expect(CTokenType.IDENT, "Expected typedef name")
      typedefs[aliasTok.lexeme] = full
      expect(CTokenType.SEMICOLON, "Expected ';'")
    }
  }

  private fun parseStructDecl() {
    advance() // struct
    val nameTok = expect(CTokenType.IDENT, "Expected struct name")
    val fields = parseStructFields()
    structs[nameTok.lexeme] = CStructDef(nameTok.lexeme, fields)
    expect(CTokenType.SEMICOLON, "Expected ';' after struct definition")
  }

  private fun parseStructFields(): List<CFieldDef> {
    expect(CTokenType.LBRACE, "Expected '{'")
    val fields = mutableListOf<CFieldDef>()
    while (peek().type != CTokenType.RBRACE && peek().type != CTokenType.EOF) {
      val base = parseTypeSpecifier()
      do {
        val itemType = parsePointerStars(base)
        val fieldTok = expect(CTokenType.IDENT, "Expected field name")
        var finalType = itemType
        if (match(CTokenType.LBRACKET)) {
          val lenExpr = parseAssignExpr()
          expect(CTokenType.RBRACKET, "Expected ']'")
          val len = (lenExpr as? CExpr.IntLit)?.value?.toInt() ?: 32
          finalType = CType.ArrayType(itemType, len)
        }
        fields.add(CFieldDef(fieldTok.lexeme, finalType))
      } while (match(CTokenType.COMMA))
      expect(CTokenType.SEMICOLON, "Expected ';' after field")
    }
    expect(CTokenType.RBRACE, "Expected '}'")
    return fields
  }

  private fun isTypeStart(offset: Int = 0): Boolean {
    val tok = peek(offset)
    if (tok.type != CTokenType.IDENT) return false
    return tok.lexeme in setOf(
      "void", "char", "short", "int", "long", "float", "double",
      "signed", "unsigned", "const", "static", "struct",
    ) || typedefs.containsKey(tok.lexeme)
  }

  private fun parseTypeSpecifier(): CType {
    var seenUnsigned = false
    var seenSigned = false
    var seenLong = false
    var seenShort = false
    var resolved: CType? = null

    while (peek().type == CTokenType.IDENT) {
      val w = peek().lexeme
      when (w) {
        "const", "static", "volatile", "inline" -> advance()
        "unsigned" -> {
          seenUnsigned = true
          advance()
        }
        "signed" -> {
          seenSigned = true
          advance()
        }
        "long" -> {
          seenLong = true
          advance()
        }
        "short" -> {
          seenShort = true
          advance()
        }
        "void" -> {
          advance()
          resolved = CType.Void
          break
        }
        "char" -> {
          advance()
          resolved = CType.CharType
          break
        }
        "int" -> {
          advance()
          resolved = if (seenLong) CType.LongType else CType.IntType
          break
        }
        "float" -> {
          advance()
          resolved = CType.FloatType
          break
        }
        "double" -> {
          advance()
          resolved = CType.DoubleType
          break
        }
        "struct" -> {
          advance()
          val name = expect(CTokenType.IDENT, "Expected struct name").lexeme
          if (peek().type == CTokenType.LBRACE) {
            val fields = parseStructFields()
            structs[name] = CStructDef(name, fields)
          }
          resolved = CType.StructType(name)
          break
        }
        else -> {
          val td = typedefs[w]
          if (td != null) {
            advance()
            resolved = td
          }
          break
        }
      }
    }

    return resolved ?: when {
      seenLong -> CType.LongType
      seenShort || seenUnsigned || seenSigned -> CType.IntType
      else -> throw CExecutionException("C_SYNTAX", "Expected type specifier", peek().line)
    }
  }

  private fun parsePointerStars(base: CType): CType {
    var t = base
    while (match(CTokenType.STAR)) {
      t = CType.Pointer(t)
    }
    return t
  }

  private fun parseParamList(): List<CParamDef> {
    if (peek().type == CTokenType.RPAREN) return emptyList()
    if (peek().lexeme == "void" && peek(1).type == CTokenType.RPAREN) {
      advance()
      return emptyList()
    }
    val params = mutableListOf<CParamDef>()
    do {
      val base = parseTypeSpecifier()
      var pType = parsePointerStars(base)
      val name =
        if (peek().type == CTokenType.IDENT) advance().lexeme else "_arg${params.size}"
      if (match(CTokenType.LBRACKET)) {
        if (peek().type != CTokenType.RBRACKET) {
          parseAssignExpr()
        }
        expect(CTokenType.RBRACKET, "Expected ']'")
        pType = CType.Pointer(pType)
      }
      params.add(CParamDef(name, pType))
    } while (match(CTokenType.COMMA))
    return params
  }

  private fun finishVarDeclItem(name: String, baseType: CType): CVarDeclItem {
    var sizeExpr: CExpr? = null
    var isArray = false
    if (match(CTokenType.LBRACKET)) {
      isArray = true
      if (peek().type != CTokenType.RBRACKET) {
        sizeExpr = parseAssignExpr()
      }
      expect(CTokenType.RBRACKET, "Expected ']'")
    }
    val init = if (match(CTokenType.EQ)) parseInitializer() else null
    val finalType = if (isArray) CType.ArrayType(baseType, -1) else baseType
    return CVarDeclItem(name = name, type = finalType, arraySizeExpr = sizeExpr, initializer = init)
  }

  private fun parseInitializer(): CInit {
    return if (match(CTokenType.LBRACE)) {
      val items = mutableListOf<CInit>()
      while (peek().type != CTokenType.RBRACE && peek().type != CTokenType.EOF) {
        items.add(parseInitializer())
        if (!match(CTokenType.COMMA)) break
      }
      expect(CTokenType.RBRACE, "Expected '}'")
      CInit.BraceList(items)
    } else {
      CInit.Single(parseAssignExpr())
    }
  }

  private fun parseBlock(): CStmt.Block {
    val brace = expect(CTokenType.LBRACE, "Expected '{'")
    val stmts = mutableListOf<CStmt>()
    while (peek().type != CTokenType.RBRACE && peek().type != CTokenType.EOF) {
      stmts.add(parseStatement())
    }
    expect(CTokenType.RBRACE, "Expected '}'")
    return CStmt.Block(stmts, brace.line)
  }

  private fun parseStatement(): CStmt {
    val cur = peek()
    return when {
      cur.type == CTokenType.LBRACE -> parseBlock()
      cur.type == CTokenType.SEMICOLON -> {
        advance()
        CStmt.ExprStmt(null, cur.line)
      }
      cur.lexeme == "if" -> parseIf()
      cur.lexeme == "while" -> parseWhile()
      cur.lexeme == "do" -> parseDoWhile()
      cur.lexeme == "for" -> parseFor()
      cur.lexeme == "switch" -> parseSwitch()
      cur.lexeme == "return" -> {
        advance()
        val expr = if (peek().type != CTokenType.SEMICOLON) parseExpr() else null
        expect(CTokenType.SEMICOLON, "Expected ';' after return")
        CStmt.ReturnStmt(expr, cur.line)
      }
      cur.lexeme == "break" -> {
        advance()
        expect(CTokenType.SEMICOLON, "Expected ';' after break")
        CStmt.BreakStmt(cur.line)
      }
      cur.lexeme == "continue" -> {
        advance()
        expect(CTokenType.SEMICOLON, "Expected ';' after continue")
        CStmt.ContinueStmt(cur.line)
      }
      isTypeStart() -> parseVarDeclStmt()
      else -> {
        val expr = parseExpr()
        expect(CTokenType.SEMICOLON, "Expected ';' after statement")
        CStmt.ExprStmt(expr, cur.line)
      }
    }
  }

  private fun parseVarDeclStmt(): CStmt.VarDecl {
    val line = peek().line
    val base = parseTypeSpecifier()
    val items = mutableListOf<CVarDeclItem>()
    do {
      val itemType = parsePointerStars(base)
      val nameTok = expect(CTokenType.IDENT, "Expected variable name")
      items.add(finishVarDeclItem(nameTok.lexeme, itemType))
    } while (match(CTokenType.COMMA))
    expect(CTokenType.SEMICOLON, "Expected ';' after declaration")
    return CStmt.VarDecl(items, line)
  }

  private fun parseIf(): CStmt.IfStmt {
    val line = advance().line // if
    expect(CTokenType.LPAREN, "Expected '(' after if")
    val cond = parseExpr()
    expect(CTokenType.RPAREN, "Expected ')'")
    val thenBranch = parseStatement()
    val elseBranch = if (peek().lexeme == "else") {
      advance()
      parseStatement()
    } else {
      null
    }
    return CStmt.IfStmt(cond, thenBranch, elseBranch, line)
  }

  private fun parseWhile(): CStmt.WhileStmt {
    val line = advance().line
    expect(CTokenType.LPAREN, "Expected '(' after while")
    val cond = parseExpr()
    expect(CTokenType.RPAREN, "Expected ')'")
    val body = parseStatement()
    return CStmt.WhileStmt(cond, body, line)
  }

  private fun parseDoWhile(): CStmt.DoWhileStmt {
    val line = advance().line
    val body = parseStatement()
    if (peek().lexeme != "while") {
      throw CExecutionException("C_SYNTAX", "Expected 'while' after do block", peek().line)
    }
    advance()
    expect(CTokenType.LPAREN, "Expected '('")
    val cond = parseExpr()
    expect(CTokenType.RPAREN, "Expected ')'")
    expect(CTokenType.SEMICOLON, "Expected ';'")
    return CStmt.DoWhileStmt(body, cond, line)
  }

  private fun parseFor(): CStmt.ForStmt {
    val line = advance().line
    expect(CTokenType.LPAREN, "Expected '(' after for")
    val init: CStmt? =
      when {
        match(CTokenType.SEMICOLON) -> null
        isTypeStart() -> parseVarDeclStmt()
        else -> {
          val e = parseExpr()
          expect(CTokenType.SEMICOLON, "Expected ';' in for header")
          CStmt.ExprStmt(e, line)
        }
      }
    val cond = if (peek().type != CTokenType.SEMICOLON) parseExpr() else null
    expect(CTokenType.SEMICOLON, "Expected ';' after for condition")
    val step = if (peek().type != CTokenType.RPAREN) parseExpr() else null
    expect(CTokenType.RPAREN, "Expected ')' after for header")
    val body = parseStatement()
    return CStmt.ForStmt(init, cond, step, body, line)
  }

  private fun parseSwitch(): CStmt.SwitchStmt {
    val line = advance().line
    expect(CTokenType.LPAREN, "Expected '(' after switch")
    val expr = parseExpr()
    expect(CTokenType.RPAREN, "Expected ')'")
    expect(CTokenType.LBRACE, "Expected '{'")
    val cases = mutableListOf<CStmt.SwitchCase>()
    while (peek().type != CTokenType.RBRACE && peek().type != CTokenType.EOF) {
      val caseLine = peek().line
      val valueExpr =
        when (peek().lexeme) {
          "case" -> {
            advance()
            parseAssignExpr().also { expect(CTokenType.COLON, "Expected ':' after case value") }
          }
          "default" -> {
            advance()
            expect(CTokenType.COLON, "Expected ':' after default")
            null
          }
          else -> throw CExecutionException("C_SYNTAX", "Expected 'case' or 'default'", caseLine)
        }
      val stmts = mutableListOf<CStmt>()
      while (
        peek().type != CTokenType.RBRACE &&
        peek().type != CTokenType.EOF &&
        peek().lexeme != "case" &&
        peek().lexeme != "default"
      ) {
        stmts.add(parseStatement())
      }
      cases.add(CStmt.SwitchCase(valueExpr, stmts, caseLine))
    }
    expect(CTokenType.RBRACE, "Expected '}'")
    return CStmt.SwitchStmt(expr, cases, line)
  }

  private fun parseExpr(): CExpr = parseAssignExpr()

  private fun parseAssignExpr(): CExpr {
    val left = parseTernaryExpr()
    val tok = peek()
    return if (
      tok.type in setOf(
        CTokenType.EQ, CTokenType.PLUS_EQ, CTokenType.MINUS_EQ,
        CTokenType.STAR_EQ, CTokenType.SLASH_EQ, CTokenType.PERCENT_EQ,
      )
    ) {
      advance()
      val right = parseAssignExpr()
      CExpr.Assign(tok.type, left, right, tok.line)
    } else {
      left
    }
  }

  private fun parseTernaryExpr(): CExpr {
    val cond = parseOrExpr()
    if (match(CTokenType.QUESTION)) {
      val line = cond.line
      val thenE = parseExpr()
      expect(CTokenType.COLON, "Expected ':' in ternary expression")
      val elseE = parseTernaryExpr()
      return CExpr.Ternary(cond, thenE, elseE, line)
    }
    return cond
  }

  private fun parseOrExpr(): CExpr = parseBinaryLeft(::parseAndExpr, CTokenType.OR_OR)
  private fun parseAndExpr(): CExpr = parseBinaryLeft(::parseBitOrExpr, CTokenType.AND_AND)
  private fun parseBitOrExpr(): CExpr = parseBinaryLeft(::parseBitXorExpr, CTokenType.PIPE)
  private fun parseBitXorExpr(): CExpr = parseBinaryLeft(::parseBitAndExpr, CTokenType.CARET)
  private fun parseBitAndExpr(): CExpr = parseBinaryLeft(::parseEqualityExpr, CTokenType.AMP)
  private fun parseEqualityExpr(): CExpr = parseBinaryLeft(::parseRelExpr, CTokenType.EQ_EQ, CTokenType.BANG_EQ)
  private fun parseRelExpr(): CExpr =
    parseBinaryLeft(::parseShiftExpr, CTokenType.LT, CTokenType.LT_EQ, CTokenType.GT, CTokenType.GT_EQ)
  private fun parseShiftExpr(): CExpr = parseBinaryLeft(::parseAddExpr, CTokenType.SHL, CTokenType.SHR)
  private fun parseAddExpr(): CExpr = parseBinaryLeft(::parseMulExpr, CTokenType.PLUS, CTokenType.MINUS)
  private fun parseMulExpr(): CExpr = parseBinaryLeft(::parseCastOrUnary, CTokenType.STAR, CTokenType.SLASH, CTokenType.PERCENT)

  private inline fun parseBinaryLeft(next: () -> CExpr, vararg ops: CTokenType): CExpr {
    var left = next()
    while (peek().type in ops) {
      val op = advance()
      val right = next()
      left = CExpr.Binary(op.type, left, right, op.line)
    }
    return left
  }

  private fun parseCastOrUnary(): CExpr {
    val cur = peek()
    if (cur.type == CTokenType.LPAREN && isTypeStart(1)) {
      advance() // '('
      val base = parseTypeSpecifier()
      val castType = parsePointerStars(base)
      expect(CTokenType.RPAREN, "Expected ')' after cast type")
      return CExpr.Cast(castType, parseCastOrUnary(), cur.line)
    }
    if (cur.lexeme == "sizeof") {
      advance()
      return if (peek().type == CTokenType.LPAREN && isTypeStart(1)) {
        advance()
        val base = parseTypeSpecifier()
        val full = parsePointerStars(base)
        expect(CTokenType.RPAREN, "Expected ')' after sizeof type")
        CExpr.SizeOfType(full, cur.line)
      } else {
        CExpr.SizeOfExpr(parseCastOrUnary(), cur.line)
      }
    }
    if (
      cur.type in setOf(
        CTokenType.PLUS, CTokenType.MINUS, CTokenType.BANG, CTokenType.TILDE,
        CTokenType.STAR, CTokenType.AMP, CTokenType.PLUS_PLUS, CTokenType.MINUS_MINUS,
      )
    ) {
      advance()
      return CExpr.Unary(cur.type, parseCastOrUnary(), isPostfix = false, line = cur.line)
    }
    return parsePostfixExpr()
  }

  private fun parsePostfixExpr(): CExpr {
    var expr = parsePrimaryExpr()
    while (true) {
      val cur = peek()
      expr =
        when (cur.type) {
          CTokenType.LPAREN -> {
            val ident = expr as? CExpr.Ident
              ?: throw CExecutionException("C_SYNTAX", "Invalid function call target", cur.line)
            advance()
            val args = mutableListOf<CExpr>()
            if (peek().type != CTokenType.RPAREN) {
              do {
                args.add(parseAssignExpr())
              } while (match(CTokenType.COMMA))
            }
            expect(CTokenType.RPAREN, "Expected ')' after arguments")
            CExpr.Call(ident.name, args, cur.line)
          }
          CTokenType.LBRACKET -> {
            advance()
            val idx = parseExpr()
            expect(CTokenType.RBRACKET, "Expected ']'")
            CExpr.Index(expr, idx, cur.line)
          }
          CTokenType.DOT -> {
            advance()
            val field = expect(CTokenType.IDENT, "Expected struct member name")
            CExpr.Member(expr, field.lexeme, viaPointer = false, line = cur.line)
          }
          CTokenType.ARROW -> {
            advance()
            val field = expect(CTokenType.IDENT, "Expected struct pointer member name")
            CExpr.Member(expr, field.lexeme, viaPointer = true, line = cur.line)
          }
          CTokenType.PLUS_PLUS, CTokenType.MINUS_MINUS -> {
            advance()
            CExpr.Unary(cur.type, expr, isPostfix = true, line = cur.line)
          }
          else -> return expr
        }
    }
  }

  private fun parsePrimaryExpr(): CExpr {
    val cur = peek()
    return when (cur.type) {
      CTokenType.INT_LIT, CTokenType.CHAR_LIT -> {
        advance()
        CExpr.IntLit(cur.intVal, cur.line)
      }
      CTokenType.FLOAT_LIT -> {
        advance()
        CExpr.FloatLit(cur.doubleVal, cur.line)
      }
      CTokenType.STRING_LIT -> {
        advance()
        val combined = StringBuilder(cur.lexeme)
        while (peek().type == CTokenType.STRING_LIT) {
          combined.append(advance().lexeme)
        }
        CExpr.StringLit(combined.toString(), cur.line)
      }
      CTokenType.IDENT -> {
        advance()
        when (cur.lexeme) {
          "true" -> CExpr.IntLit(1L, cur.line)
          "false", "NULL" -> CExpr.IntLit(0L, cur.line)
          else -> CExpr.Ident(cur.lexeme, cur.line)
        }
      }
      CTokenType.LPAREN -> {
        advance()
        val inner = parseExpr()
        expect(CTokenType.RPAREN, "Expected ')'")
        inner
      }
      else -> throw CExecutionException("C_SYNTAX", "Unexpected token '${cur.lexeme.ifEmpty { cur.type.name }}'", cur.line)
    }
  }
}
