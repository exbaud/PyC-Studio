package com.example.runner.c

sealed interface CType {
  data object Void : CType

  data object CharType : CType

  data object IntType : CType

  data object LongType : CType

  data object FloatType : CType

  data object DoubleType : CType

  data object BoolType : CType

  data class Pointer(val target: CType) : CType

  data class ArrayType(val element: CType, val length: Int) : CType

  data class StructType(val name: String) : CType

  fun isFloating(): Boolean = this == FloatType || this == DoubleType

  fun isInteger(): Boolean = this == CharType || this == IntType || this == LongType || this == BoolType

  fun byteSize(structs: Map<String, CStructDef>): Int =
    when (this) {
      Void -> 1
      CharType, BoolType -> 1
      IntType, FloatType -> 4
      LongType, DoubleType, is Pointer -> 8
      is ArrayType -> element.byteSize(structs) * length.coerceAtLeast(1)
      is StructType -> structs[name]?.fields?.sumOf { it.type.byteSize(structs) } ?: 8
    }
}

data class CFieldDef(
  val name: String,
  val type: CType,
)

data class CStructDef(
  val name: String,
  val fields: List<CFieldDef>,
)

data class CParamDef(
  val name: String,
  val type: CType,
)

data class CFunctionDef(
  val name: String,
  val returnType: CType,
  val params: List<CParamDef>,
  val body: CStmt.Block,
  val line: Int,
)

data class CVarDeclItem(
  val name: String,
  val type: CType,
  val arraySizeExpr: CExpr? = null,
  val initializer: CInit? = null,
)

sealed interface CInit {
  data class Single(val expr: CExpr) : CInit

  data class BraceList(val items: List<CInit>) : CInit
}

data class CProgram(
  val structs: Map<String, CStructDef>,
  val globals: List<CStmt.VarDecl>,
  val functions: Map<String, CFunctionDef>,
)

sealed interface CStmt {
  val line: Int

  data class Block(val statements: List<CStmt>, override val line: Int) : CStmt

  data class VarDecl(val items: List<CVarDeclItem>, override val line: Int) : CStmt

  data class ExprStmt(val expr: CExpr?, override val line: Int) : CStmt

  data class IfStmt(
    val condition: CExpr,
    val thenBranch: CStmt,
    val elseBranch: CStmt?,
    override val line: Int,
  ) : CStmt

  data class WhileStmt(val condition: CExpr, val body: CStmt, override val line: Int) : CStmt

  data class DoWhileStmt(val body: CStmt, val condition: CExpr, override val line: Int) : CStmt

  data class ForStmt(
    val init: CStmt?,
    val condition: CExpr?,
    val step: CExpr?,
    val body: CStmt,
    override val line: Int,
  ) : CStmt

  data class SwitchCase(val valueExpr: CExpr?, val statements: List<CStmt>, val line: Int)

  data class SwitchStmt(val expr: CExpr, val cases: List<SwitchCase>, override val line: Int) : CStmt

  data class ReturnStmt(val expr: CExpr?, override val line: Int) : CStmt

  data class BreakStmt(override val line: Int) : CStmt

  data class ContinueStmt(override val line: Int) : CStmt
}

sealed interface CExpr {
  val line: Int

  data class IntLit(val value: Long, override val line: Int) : CExpr

  data class FloatLit(val value: Double, override val line: Int) : CExpr

  data class StringLit(val value: String, override val line: Int) : CExpr

  data class Ident(val name: String, override val line: Int) : CExpr

  data class Unary(val op: CTokenType, val operand: CExpr, val isPostfix: Boolean = false, override val line: Int) : CExpr

  data class Binary(val op: CTokenType, val left: CExpr, val right: CExpr, override val line: Int) : CExpr

  data class Assign(val op: CTokenType, val target: CExpr, val value: CExpr, override val line: Int) : CExpr

  data class Ternary(val cond: CExpr, val thenExpr: CExpr, val elseExpr: CExpr, override val line: Int) : CExpr

  data class Call(val name: String, val args: List<CExpr>, override val line: Int) : CExpr

  data class Index(val array: CExpr, val index: CExpr, override val line: Int) : CExpr

  data class Member(val target: CExpr, val member: String, val viaPointer: Boolean, override val line: Int) : CExpr

  data class SizeOfType(val type: CType, override val line: Int) : CExpr

  data class SizeOfExpr(val expr: CExpr, override val line: Int) : CExpr

  data class Cast(val targetType: CType, val expr: CExpr, override val line: Int) : CExpr
}
