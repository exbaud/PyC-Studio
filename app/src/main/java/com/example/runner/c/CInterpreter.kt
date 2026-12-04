package com.example.runner.c

import com.example.runner.ExecutionStatus
import com.example.runner.PythonRuntimeCallbacks
import com.example.runner.RunnerConfig
import com.example.runner.RunnerExecutionResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class ReturnSignal(val value: CVal) : RuntimeException()
private class BreakSignal : RuntimeException()
private class ContinueSignal : RuntimeException()

private class CScope(val parent: CScope? = null) {
  val vars = linkedMapOf<String, SlotRef>()

  fun lookup(name: String): SlotRef? = vars[name] ?: parent?.lookup(name)
}

class CInterpreter(
  private val program: CProgram,
  private val config: RunnerConfig,
  private val callbacks: PythonRuntimeCallbacks,
) {
  private val space =
    CAddressSpace(
      structs = program.structs,
      maxBytes = config.memoryLimitMb.toLong() * 1024L * 1024L,
    )
  private val stdLib = CStdLib(space, callbacks)
  private val globalScope = CScope()
  private val stringPool = linkedMapOf<String, Int>()
  private val deadlineMs = System.currentTimeMillis() + config.timeoutSeconds * 1000L
  private var stepCount = 0
  private var callDepth = 0

  val peakMemoryBytes: Long
    get() = space.peakUsedBytes

  fun execute(): Int {
    for (globalDecl in program.globals) {
      executeVarDecl(globalDecl, globalScope)
    }
    val mainFn = program.functions["main"]
      ?: throw CExecutionException("C_MISSING_MAIN", "No main() function found", 1)

    val ret = invokeFunction(mainFn, emptyList(), mainFn.line)
    return if (ret is CVal.VoidVal) 0 else ret.asLong(mainFn.line).toInt()
  }

  private fun checkBudget(line: Int) {
    stepCount++
    if (callbacks.isCancelled()) {
      throw CExecutionException("STOPPED", "Execution stopped", line)
    }
    if ((stepCount and 63) == 0 && System.currentTimeMillis() >= deadlineMs) {
      throw CExecutionException("TIMEOUT", "Execution exceeded ${config.timeoutSeconds}s timeout", line)
    }
  }

  private fun invokeFunction(fn: CFunctionDef, args: List<CVal>, callLine: Int): CVal {
    if (callDepth >= MAX_CALL_DEPTH) {
      throw CExecutionException("C_STACK_OVERFLOW", "Maximum recursion depth exceeded", callLine)
    }
    callDepth++
    val fnScope = CScope(globalScope)
    fn.params.forEachIndexed { idx, param ->
      val raw = args.getOrNull(idx) ?: space.defaultValue(param.type)
      val coerced = space.coerce(raw, param.type, fn.line)
      val addr = space.allocSlot(param.type, initValueForSlot(param.type, coerced, fn.line), line = fn.line)
      fnScope.vars[param.name] = SlotRef(addr, param.type)
    }
    return try {
      executeBlock(fn.body, fnScope, createNewScope = false)
      space.defaultValue(fn.returnType)
    } catch (ret: ReturnSignal) {
      space.coerce(ret.value, fn.returnType, fn.line)
    } finally {
      callDepth--
    }
  }

  private fun executeBlock(block: CStmt.Block, parentScope: CScope, createNewScope: Boolean = true) {
    val scope = if (createNewScope) CScope(parentScope) else parentScope
    for (stmt in block.statements) {
      executeStmt(stmt, scope)
    }
  }

  private fun executeStmt(stmt: CStmt, scope: CScope) {
    checkBudget(stmt.line)
    when (stmt) {
      is CStmt.Block -> executeBlock(stmt, scope)
      is CStmt.VarDecl -> executeVarDecl(stmt, scope)
      is CStmt.ExprStmt -> stmt.expr?.let { evalExpr(it, scope) }
      is CStmt.IfStmt -> {
        if (evalExpr(stmt.condition, scope).asBoolean(stmt.line)) {
          executeStmt(stmt.thenBranch, scope)
        } else {
          stmt.elseBranch?.let { executeStmt(it, scope) }
        }
      }
      is CStmt.WhileStmt -> {
        while (evalExpr(stmt.condition, scope).asBoolean(stmt.line)) {
          checkBudget(stmt.line)
          try {
            executeStmt(stmt.body, scope)
          } catch (_: ContinueSignal) {
            continue
          } catch (_: BreakSignal) {
            break
          }
        }
      }
      is CStmt.DoWhileStmt -> {
        do {
          checkBudget(stmt.line)
          try {
            executeStmt(stmt.body, scope)
          } catch (_: ContinueSignal) {
            // evaluate condition next
          } catch (_: BreakSignal) {
            break
          }
        } while (evalExpr(stmt.condition, scope).asBoolean(stmt.line))
      }
      is CStmt.ForStmt -> {
        val forScope = CScope(scope)
        stmt.init?.let { executeStmt(it, forScope) }
        while (stmt.condition == null || evalExpr(stmt.condition, forScope).asBoolean(stmt.line)) {
          checkBudget(stmt.line)
          try {
            executeStmt(stmt.body, forScope)
          } catch (_: ContinueSignal) {
            // proceed to step
          } catch (_: BreakSignal) {
            break
          }
          stmt.step?.let { evalExpr(it, forScope) }
        }
      }
      is CStmt.SwitchStmt -> {
        val target = evalExpr(stmt.expr, scope).asLong(stmt.line)
        var matchedIdx = -1
        var defaultIdx = -1
        stmt.cases.forEachIndexed { idx, c ->
          if (c.valueExpr == null) {
            defaultIdx = idx
          } else if (matchedIdx == -1 && evalExpr(c.valueExpr, scope).asLong(c.line) == target) {
            matchedIdx = idx
          }
        }
        val startIdx = if (matchedIdx != -1) matchedIdx else defaultIdx
        if (startIdx != -1) {
          val switchScope = CScope(scope)
          try {
            for (i in startIdx until stmt.cases.size) {
              for (s in stmt.cases[i].statements) {
                executeStmt(s, switchScope)
              }
            }
          } catch (_: BreakSignal) {
            // exit switch cleanly
          }
        }
      }
      is CStmt.ReturnStmt -> {
        val v = stmt.expr?.let { evalExpr(it, scope) } ?: CVal.VoidVal
        throw ReturnSignal(v)
      }
      is CStmt.BreakStmt -> throw BreakSignal()
      is CStmt.ContinueStmt -> throw ContinueSignal()
    }
  }

  private fun executeVarDecl(decl: CStmt.VarDecl, scope: CScope) {
    for (item in decl.items) {
      val itemType = item.type
      if (itemType is CType.ArrayType) {
        val elemType = itemType.element
        val explicitLen = item.arraySizeExpr?.let { evalExpr(it, scope).asLong(decl.line).toInt() }
        val init = item.initializer
        if (init is CInit.Single && init.expr is CExpr.StringLit && elemType == CType.CharType) {
          val text = init.expr.value
          val len = (explicitLen ?: (text.length + 1)).coerceAtLeast(1)
          val baseAddr = space.allocArray(CType.CharType, len, zeroInit = true, line = decl.line)
          space.writeCString(baseAddr, text, maxChars = len - 1, line = decl.line)
          val ptrVal = CVal.PtrVal(baseAddr, CType.Pointer(CType.CharType))
          val slotAddr = space.allocSlot(CType.Pointer(CType.CharType), ptrVal, line = decl.line)
          scope.vars[item.name] = SlotRef(slotAddr, CType.ArrayType(elemType, len))
        } else if (init is CInit.BraceList) {
          val len = (explicitLen ?: init.items.size).coerceAtLeast(1)
          val baseAddr = space.allocArray(elemType, len, zeroInit = true, line = decl.line)
          init.items.forEachIndexed { idx, sub ->
            if (idx < len && sub is CInit.Single) {
              val v = evalExpr(sub.expr, scope)
              space.writeAt(baseAddr + idx, initValueForSlot(elemType, v, decl.line), decl.line)
            }
          }
          val ptrVal = CVal.PtrVal(baseAddr, CType.Pointer(elemType))
          val slotAddr = space.allocSlot(CType.Pointer(elemType), ptrVal, line = decl.line)
          scope.vars[item.name] = SlotRef(slotAddr, CType.ArrayType(elemType, len))
        } else {
          val len = (explicitLen ?: 1).coerceAtLeast(1)
          val baseAddr = space.allocArray(elemType, len, zeroInit = true, line = decl.line)
          val ptrVal = CVal.PtrVal(baseAddr, CType.Pointer(elemType))
          val slotAddr = space.allocSlot(CType.Pointer(elemType), ptrVal, line = decl.line)
          scope.vars[item.name] = SlotRef(slotAddr, CType.ArrayType(elemType, len))
        }
      } else if (itemType is CType.StructType) {
        val structVal = createAllocatedStruct(itemType.name, decl.line)
        val init = item.initializer
        if (init is CInit.BraceList) {
          val def = program.structs[itemType.name]
          def?.fields?.forEachIndexed { idx, field ->
            val sub = init.items.getOrNull(idx) as? CInit.Single
            if (sub != null) {
              val fieldSlotPtr = (structVal.fields[field.name] as CVal.PtrVal).address
              space.writeAt(fieldSlotPtr, evalExpr(sub.expr, scope), decl.line)
            }
          }
        } else if (init is CInit.Single) {
          val rhs = evalExpr(init.expr, scope)
          if (rhs is CVal.StructVal && rhs.typeName == itemType.name) {
            copyStructInto(rhs, structVal, decl.line)
          }
        }
        val slotAddr = space.allocSlot(itemType, structVal, line = decl.line)
        scope.vars[item.name] = SlotRef(slotAddr, itemType)
      } else {
        val initialVal =
          when (val init = item.initializer) {
            is CInit.Single -> space.coerce(evalExpr(init.expr, scope), itemType, decl.line)
            else -> space.defaultValue(itemType)
          }
        val slotAddr = space.allocSlot(itemType, initialVal, line = decl.line)
        scope.vars[item.name] = SlotRef(slotAddr, itemType)
      }
    }
  }

  private fun createAllocatedStruct(structName: String, line: Int): CVal.StructVal {
    val def = program.structs[structName]
      ?: throw CExecutionException("C_TYPE_ERROR", "Unknown struct '$structName'", line)
    val fieldSlots = linkedMapOf<String, CVal>()
    for (field in def.fields) {
      val slotAddr =
        if (field.type is CType.ArrayType) {
          val arrBase = space.allocArray(field.type.element, field.type.length, zeroInit = true, line = line)
          val ptr = CVal.PtrVal(arrBase, CType.Pointer(field.type.element))
          space.allocSlot(CType.Pointer(field.type.element), ptr, line = line)
        } else if (field.type is CType.StructType) {
          val nested = createAllocatedStruct(field.type.name, line)
          space.allocSlot(field.type, nested, line = line)
        } else {
          space.allocSlot(field.type, space.defaultValue(field.type), line = line)
        }
      fieldSlots[field.name] = CVal.PtrVal(slotAddr, CType.Pointer(field.type))
    }
    return CVal.StructVal(structName, fieldSlots)
  }

  private fun copyStructInto(src: CVal.StructVal, dst: CVal.StructVal, line: Int) {
    for ((name, dstPtrVal) in dst.fields) {
      val dstSlot = (dstPtrVal as CVal.PtrVal).address
      val srcSlot = (src.fields[name] as? CVal.PtrVal)?.address ?: continue
      space.writeAt(dstSlot, space.readAt(srcSlot, line).deepCopy(), line)
    }
  }

  private fun initValueForSlot(type: CType, value: CVal, line: Int): CVal {
    if (type is CType.StructType && value is CVal.StructVal) {
      val fresh = createAllocatedStruct(type.name, line)
      copyStructInto(value, fresh, line)
      return fresh
    }
    return space.coerce(value, type, line)
  }

  private fun resolveLValue(expr: CExpr, scope: CScope): Pair<Int, CType> {
    return when (expr) {
      is CExpr.Ident -> {
        val ref = scope.lookup(expr.name)
          ?: throw CExecutionException("C_UNDEFINED", "Undeclared identifier '${expr.name}'", expr.line)
        ref.address to ref.slotType
      }
      is CExpr.Unary -> {
        if (expr.op != CTokenType.STAR) {
          throw CExecutionException("C_TYPE_ERROR", "Expression is not assignable", expr.line)
        }
        val ptr = evalExpr(expr.operand, scope) as? CVal.PtrVal
          ?: throw CExecutionException("C_TYPE_ERROR", "Cannot dereference non-pointer", expr.line)
        val elemType = (ptr.type as? CType.Pointer)?.target ?: CType.IntType
        ptr.address to elemType
      }
      is CExpr.Index -> {
        val base = evalExpr(expr.array, scope) as? CVal.PtrVal
          ?: throw CExecutionException("C_TYPE_ERROR", "Subscript requires pointer or array", expr.line)
        val idx = evalExpr(expr.index, scope).asLong(expr.line).toInt()
        val elemType = (base.type as? CType.Pointer)?.target ?: CType.IntType
        (base.address + idx) to elemType
      }
      is CExpr.Member -> {
        val structVal =
          if (expr.viaPointer) {
            val ptr = evalExpr(expr.target, scope) as? CVal.PtrVal
              ?: throw CExecutionException("C_TYPE_ERROR", "Operator '->' requires struct pointer", expr.line)
            space.readAt(ptr.address, expr.line) as? CVal.StructVal
              ?: throw CExecutionException("C_TYPE_ERROR", "Pointer does not point to struct", expr.line)
          } else {
            val (addr, _) = resolveLValue(expr.target, scope)
            space.readAt(addr, expr.line) as? CVal.StructVal
              ?: throw CExecutionException("C_TYPE_ERROR", "Operator '.' requires struct", expr.line)
          }
        val fieldPtr = (structVal.fields[expr.member] as? CVal.PtrVal)
          ?: throw CExecutionException("C_UNDEFINED", "Struct '${structVal.typeName}' has no field '${expr.member}'", expr.line)
        val fieldDef = program.structs[structVal.typeName]?.fields?.firstOrNull { it.name == expr.member }
        fieldPtr.address to (fieldDef?.type ?: CType.IntType)
      }
      else -> throw CExecutionException("C_TYPE_ERROR", "Expression is not assignable", expr.line)
    }
  }

  private fun evalExpr(expr: CExpr, scope: CScope): CVal {
    checkBudget(expr.line)
    return when (expr) {
      is CExpr.IntLit -> CVal.IntVal(expr.value, CType.IntType)
      is CExpr.FloatLit -> CVal.FloatVal(expr.value, CType.DoubleType)
      is CExpr.StringLit -> {
        val addr = stringPool.getOrPut(expr.value) { space.allocStringLiteral(expr.value) }
        CVal.PtrVal(addr, CType.Pointer(CType.CharType))
      }
      is CExpr.Ident -> {
        val ref = scope.lookup(expr.name)
          ?: throw CExecutionException("C_UNDEFINED", "Undeclared identifier '${expr.name}'", expr.line)
        space.readAt(ref.address, expr.line)
      }
      is CExpr.Index -> {
        val (addr, type) = resolveLValue(expr, scope)
        val v = space.readAt(addr, expr.line)
        if (v is CVal.PtrVal && type is CType.ArrayType) v else v
      }
      is CExpr.Member -> {
        val (addr, _) = resolveLValue(expr, scope)
        space.readAt(addr, expr.line)
      }
      is CExpr.SizeOfType -> CVal.IntVal(expr.type.byteSize(program.structs).toLong(), CType.LongType)
      is CExpr.SizeOfExpr -> {
        val size =
          when (val inner = expr.expr) {
            is CExpr.Ident -> scope.lookup(inner.name)?.slotType?.byteSize(program.structs)
              ?: evalExpr(inner, scope).type.byteSize(program.structs)
            is CExpr.StringLit -> inner.value.length + 1
            else -> evalExpr(inner, scope).type.byteSize(program.structs)
          }
        CVal.IntVal(size.toLong(), CType.LongType)
      }
      is CExpr.Cast -> space.coerce(evalExpr(expr.expr, scope), expr.targetType, expr.line)
      is CExpr.Unary -> evalUnary(expr, scope)
      is CExpr.Binary -> evalBinary(expr, scope)
      is CExpr.Assign -> evalAssign(expr, scope)
      is CExpr.Ternary ->
        if (evalExpr(expr.cond, scope).asBoolean(expr.line)) {
          evalExpr(expr.thenExpr, scope)
        } else {
          evalExpr(expr.elseExpr, scope)
        }
      is CExpr.Call -> {
        val evaluatedArgs = expr.args.map { evalExpr(it, scope) }
        when {
          stdLib.isBuiltin(expr.name) -> stdLib.call(expr.name, evaluatedArgs, expr.line)
          program.functions.containsKey(expr.name) ->
            invokeFunction(program.functions.getValue(expr.name), evaluatedArgs, expr.line)
          else -> throw CExecutionException("C_UNDEFINED", "Undeclared function '${expr.name}'", expr.line)
        }
      }
    }
  }

  private fun evalUnary(expr: CExpr.Unary, scope: CScope): CVal {
    return when (expr.op) {
      CTokenType.AMP -> {
        val (addr, slotType) = resolveLValue(expr.operand, scope)
        if (slotType is CType.ArrayType) {
          val basePtr = space.readAt(addr, expr.line) as CVal.PtrVal
          CVal.PtrVal(basePtr.address, CType.Pointer(slotType.element))
        } else {
          CVal.PtrVal(addr, CType.Pointer(slotType))
        }
      }
      CTokenType.STAR -> {
        val (addr, _) = resolveLValue(expr, scope)
        space.readAt(addr, expr.line)
      }
      CTokenType.PLUS -> evalExpr(expr.operand, scope)
      CTokenType.MINUS -> {
        val v = evalExpr(expr.operand, scope)
        if (v is CVal.FloatVal) CVal.FloatVal(-v.value, v.type)
        else CVal.IntVal(-v.asLong(expr.line), CType.IntType)
      }
      CTokenType.BANG -> {
        val b = evalExpr(expr.operand, scope).asBoolean(expr.line)
        CVal.IntVal(if (b) 0L else 1L, CType.IntType)
      }
      CTokenType.TILDE -> CVal.IntVal(evalExpr(expr.operand, scope).asLong(expr.line).inv(), CType.IntType)
      CTokenType.PLUS_PLUS, CTokenType.MINUS_MINUS -> {
        val delta = if (expr.op == CTokenType.PLUS_PLUS) 1L else -1L
        val (addr, slotType) = resolveLValue(expr.operand, scope)
        val oldVal = space.readAt(addr, expr.line)
        val newVal =
          when (oldVal) {
            is CVal.PtrVal -> CVal.PtrVal(oldVal.address + delta.toInt(), oldVal.type)
            is CVal.FloatVal -> CVal.FloatVal(oldVal.value + delta, oldVal.type)
            else -> CVal.IntVal(oldVal.asLong(expr.line) + delta, slotType)
          }
        space.writeAt(addr, newVal, expr.line)
        if (expr.isPostfix) oldVal else space.readAt(addr, expr.line)
      }
      else -> throw CExecutionException("C_SYNTAX", "Unsupported unary operator", expr.line)
    }
  }

  private fun evalBinary(expr: CExpr.Binary, scope: CScope): CVal {
    if (expr.op == CTokenType.AND_AND) {
      val l = evalExpr(expr.left, scope).asBoolean(expr.line)
      return CVal.IntVal(if (l && evalExpr(expr.right, scope).asBoolean(expr.line)) 1L else 0L, CType.IntType)
    }
    if (expr.op == CTokenType.OR_OR) {
      val l = evalExpr(expr.left, scope).asBoolean(expr.line)
      return CVal.IntVal(if (l || evalExpr(expr.right, scope).asBoolean(expr.line)) 1L else 0L, CType.IntType)
    }

    val l = evalExpr(expr.left, scope)
    val r = evalExpr(expr.right, scope)

    // Pointer arithmetic: ptr + int, ptr - int, ptr - ptr
    if (l is CVal.PtrVal && expr.op == CTokenType.PLUS && r is CVal.IntVal) {
      return CVal.PtrVal(l.address + r.value.toInt(), l.type)
    }
    if (l is CVal.PtrVal && expr.op == CTokenType.MINUS && r is CVal.IntVal) {
      return CVal.PtrVal(l.address - r.value.toInt(), l.type)
    }
    if (l is CVal.PtrVal && r is CVal.PtrVal) {
      return when (expr.op) {
        CTokenType.MINUS -> CVal.IntVal((l.address - r.address).toLong(), CType.LongType)
        CTokenType.EQ_EQ -> CVal.IntVal(if (l.address == r.address) 1L else 0L, CType.IntType)
        CTokenType.BANG_EQ -> CVal.IntVal(if (l.address != r.address) 1L else 0L, CType.IntType)
        else -> CVal.IntVal(0L, CType.IntType)
      }
    }

    val isFloat = l is CVal.FloatVal || r is CVal.FloatVal
    if (isFloat) {
      val a = l.asDouble(expr.line)
      val b = r.asDouble(expr.line)
      return when (expr.op) {
        CTokenType.PLUS -> CVal.FloatVal(a + b)
        CTokenType.MINUS -> CVal.FloatVal(a - b)
        CTokenType.STAR -> CVal.FloatVal(a * b)
        CTokenType.SLASH -> {
          if (b == 0.0) throw CExecutionException("C_DIV_ZERO", "Division by zero", expr.line)
          CVal.FloatVal(a / b)
        }
        CTokenType.EQ_EQ -> CVal.IntVal(if (a == b) 1L else 0L)
        CTokenType.BANG_EQ -> CVal.IntVal(if (a != b) 1L else 0L)
        CTokenType.LT -> CVal.IntVal(if (a < b) 1L else 0L)
        CTokenType.LT_EQ -> CVal.IntVal(if (a <= b) 1L else 0L)
        CTokenType.GT -> CVal.IntVal(if (a > b) 1L else 0L)
        CTokenType.GT_EQ -> CVal.IntVal(if (a >= b) 1L else 0L)
        else -> throw CExecutionException("C_TYPE_ERROR", "Invalid float operator", expr.line)
      }
    }

    val a = l.asLong(expr.line)
    val b = r.asLong(expr.line)
    val res =
      when (expr.op) {
        CTokenType.PLUS -> a + b
        CTokenType.MINUS -> a - b
        CTokenType.STAR -> a * b
        CTokenType.SLASH -> {
          if (b == 0L) throw CExecutionException("C_DIV_ZERO", "Division by zero", expr.line)
          a / b
        }
        CTokenType.PERCENT -> {
          if (b == 0L) throw CExecutionException("C_DIV_ZERO", "Modulo by zero", expr.line)
          a % b
        }
        CTokenType.EQ_EQ -> if (a == b) 1L else 0L
        CTokenType.BANG_EQ -> if (a != b) 1L else 0L
        CTokenType.LT -> if (a < b) 1L else 0L
        CTokenType.LT_EQ -> if (a <= b) 1L else 0L
        CTokenType.GT -> if (a > b) 1L else 0L
        CTokenType.GT_EQ -> if (a >= b) 1L else 0L
        CTokenType.AMP -> a and b
        CTokenType.PIPE -> a or b
        CTokenType.CARET -> a xor b
        CTokenType.SHL -> a shl b.toInt()
        CTokenType.SHR -> a shr b.toInt()
        else -> throw CExecutionException("C_SYNTAX", "Unsupported binary operator", expr.line)
      }
    return CVal.IntVal(res, CType.IntType)
  }

  private fun evalAssign(expr: CExpr.Assign, scope: CScope): CVal {
    val (addr, slotType) = resolveLValue(expr.target, scope)
    val rhs = evalExpr(expr.value, scope)
    val nextVal =
      if (expr.op == CTokenType.EQ) {
        if (slotType is CType.StructType && rhs is CVal.StructVal) {
          val dst = space.readAt(addr, expr.line) as CVal.StructVal
          copyStructInto(rhs, dst, expr.line)
          dst
        } else {
          space.coerce(rhs, slotType, expr.line)
        }
      } else {
        val op =
          when (expr.op) {
            CTokenType.PLUS_EQ -> CTokenType.PLUS
            CTokenType.MINUS_EQ -> CTokenType.MINUS
            CTokenType.STAR_EQ -> CTokenType.STAR
            CTokenType.SLASH_EQ -> CTokenType.SLASH
            CTokenType.PERCENT_EQ -> CTokenType.PERCENT
            else -> CTokenType.PLUS
          }
        val current = space.readAt(addr, expr.line)
        val combined = evalBinaryValue(op, current, rhs, expr.line)
        space.coerce(combined, slotType, expr.line)
      }
    space.writeAt(addr, nextVal, expr.line)
    return space.readAt(addr, expr.line)
  }

  private fun evalBinaryValue(op: CTokenType, l: CVal, r: CVal, line: Int): CVal {
    return if (l is CVal.PtrVal && (op == CTokenType.PLUS || op == CTokenType.MINUS)) {
      val delta = r.asLong(line).toInt()
      CVal.PtrVal(if (op == CTokenType.PLUS) l.address + delta else l.address - delta, l.type)
    } else if (l is CVal.FloatVal || r is CVal.FloatVal) {
      val a = l.asDouble(line)
      val b = r.asDouble(line)
      when (op) {
        CTokenType.PLUS -> CVal.FloatVal(a + b)
        CTokenType.MINUS -> CVal.FloatVal(a - b)
        CTokenType.STAR -> CVal.FloatVal(a * b)
        CTokenType.SLASH -> {
          if (b == 0.0) throw CExecutionException("C_DIV_ZERO", "Division by zero", line)
          CVal.FloatVal(a / b)
        }
        else -> throw CExecutionException("C_TYPE_ERROR", "Invalid compound float op", line)
      }
    } else {
      val a = l.asLong(line)
      val b = r.asLong(line)
      val res =
        when (op) {
          CTokenType.PLUS -> a + b
          CTokenType.MINUS -> a - b
          CTokenType.STAR -> a * b
          CTokenType.SLASH -> {
            if (b == 0L) throw CExecutionException("C_DIV_ZERO", "Division by zero", line)
            a / b
          }
          CTokenType.PERCENT -> {
            if (b == 0L) throw CExecutionException("C_DIV_ZERO", "Modulo by zero", line)
            a % b
          }
          else -> a
        }
      CVal.IntVal(res, CType.IntType)
    }
  }

  companion object {
    const val MAX_CALL_DEPTH = 256
  }
}

interface CRunnerEngine {
  suspend fun execute(
    fileName: String,
    code: String,
    config: RunnerConfig,
    callbacks: PythonRuntimeCallbacks,
  ): RunnerExecutionResult
}

class EmbeddedCRunner(
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CRunnerEngine {
  override suspend fun execute(
    fileName: String,
    code: String,
    config: RunnerConfig,
    callbacks: PythonRuntimeCallbacks,
  ): RunnerExecutionResult =
    withContext(ioDispatcher) {
      val startNs = System.nanoTime()
      var interpreter: CInterpreter? = null
      try {
        val tokens = CLexer.preprocessAndTokenize(code)
        val program = CParser(tokens).parseProgram()
        interpreter = CInterpreter(program, config, callbacks)
        val exitCode = interpreter.execute()
        val durationMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        if (exitCode != 0) {
          RunnerExecutionResult(
            status = ExecutionStatus.ERROR,
            errorType = "C_EXIT_CODE",
            errorMessage = "main() returned $exitCode",
            durationMs = durationMs,
            peakMemoryBytes = interpreter.peakMemoryBytes,
          )
        } else {
          RunnerExecutionResult(
            status = ExecutionStatus.SUCCESS,
            durationMs = durationMs,
            peakMemoryBytes = interpreter.peakMemoryBytes,
          )
        }
      } catch (exit: CExitException) {
        val durationMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        if (exit.exitCode == 0) {
          RunnerExecutionResult(
            status = ExecutionStatus.SUCCESS,
            durationMs = durationMs,
            peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
          )
        } else {
          RunnerExecutionResult(
            status = ExecutionStatus.ERROR,
            errorType = "C_EXIT_CODE",
            errorMessage = "exit(${exit.exitCode})",
            durationMs = durationMs,
            peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
          )
        }
      } catch (ce: CExecutionException) {
        val durationMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        when (ce.codeKey) {
          "STOPPED" ->
            RunnerExecutionResult(
              status = ExecutionStatus.STOPPED,
              errorType = ce.codeKey,
              errorMessage = ce.message,
              durationMs = durationMs,
              peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
            )
          "TIMEOUT" ->
            RunnerExecutionResult(
              status = ExecutionStatus.TIMEOUT,
              errorType = ce.codeKey,
              errorMessage = ce.message,
              durationMs = durationMs,
              peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
            )
          "MEMORY_LIMIT" ->
            RunnerExecutionResult(
              status = ExecutionStatus.MEMORY_LIMIT,
              errorType = ce.codeKey,
              errorMessage = ce.message,
              errorLine = ce.line,
              durationMs = durationMs,
              peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
            )
          else -> {
            val linePrefix = ce.line?.let { "$fileName:$it: " } ?: "$fileName: "
            callbacks.onStderr("${linePrefix}error: ${ce.message}\n")
            RunnerExecutionResult(
              status = ExecutionStatus.ERROR,
              errorType = ce.codeKey,
              errorMessage = ce.message,
              errorLine = ce.line,
              durationMs = durationMs,
              peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
            )
          }
        }
      } catch (t: Throwable) {
        val durationMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val msg = t.message ?: t::class.java.simpleName
        callbacks.onStderr("$fileName: error: $msg\n")
        RunnerExecutionResult(
          status = ExecutionStatus.ERROR,
          errorType = "C_RUNTIME",
          errorMessage = msg,
          durationMs = durationMs,
          peakMemoryBytes = interpreter?.peakMemoryBytes ?: 0L,
        )
      }
    }
}
