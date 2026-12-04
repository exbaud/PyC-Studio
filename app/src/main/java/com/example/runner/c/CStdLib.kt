package com.example.runner.c

import com.example.runner.PythonRuntimeCallbacks
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

class CExitException(val exitCode: Int) : RuntimeException()

class CStdLib(
  private val space: CAddressSpace,
  private val callbacks: PythonRuntimeCallbacks,
) {
  private var stdinBuffer: String = ""
  private var stdinPos: Int = 0
  private var stdinEof: Boolean = false
  private var random = Random(42)

  fun isBuiltin(name: String): Boolean = name in builtinNames

  fun call(name: String, args: List<CVal>, line: Int): CVal {
    return when (name) {
      "printf" -> {
        if (args.isEmpty()) throw CExecutionException("C_TYPE_ERROR", "printf() requires a format string", line)
        val fmtPtr = (args[0] as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "printf() first argument must be char*", line)
        val formatted = formatPrintf(space.readCString(fmtPtr, line), args.drop(1), line)
        callbacks.onStdout(formatted)
        CVal.IntVal(formatted.length.toLong(), CType.IntType)
      }
      "fprintf" -> {
        if (args.size < 2) throw CExecutionException("C_TYPE_ERROR", "fprintf() requires stream and format", line)
        val fmtPtr = (args[1] as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "fprintf() format must be char*", line)
        val formatted = formatPrintf(space.readCString(fmtPtr, line), args.drop(2), line)
        callbacks.onStdout(formatted)
        CVal.IntVal(formatted.length.toLong(), CType.IntType)
      }
      "puts" -> {
        val ptr = (args.firstOrNull() as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "puts() expects char*", line)
        val str = space.readCString(ptr, line)
        callbacks.onStdout("$str\n")
        CVal.IntVal(1L, CType.IntType)
      }
      "putchar" -> {
        val ch = (args.firstOrNull()?.asLong(line)?.toInt() ?: 0).toChar()
        callbacks.onStdout(ch.toString())
        CVal.IntVal(ch.code.toLong(), CType.IntType)
      }
      "getchar" -> {
        val ch = readChar()
        CVal.IntVal(ch.toLong(), CType.IntType)
      }
      "fgets" -> {
        if (args.size < 2) throw CExecutionException("C_TYPE_ERROR", "fgets() expects (buf, size, ...)", line)
        val bufPtr = (args[0] as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "fgets() buffer must be char*", line)
        val maxLen = args[1].asLong(line).toInt()
        val lineStr = readLineForFgets(maxLen) ?: return CVal.PtrVal(0, CType.Pointer(CType.CharType))
        space.writeCString(bufPtr, lineStr, maxChars = (maxLen - 1).coerceAtLeast(0), line = line)
        CVal.PtrVal(bufPtr, CType.Pointer(CType.CharType))
      }
      "scanf" -> executeScanf(args, line)

      // stdlib.h
      "malloc" -> {
        val size = args.firstOrNull()?.asLong(line)?.toInt() ?: 0
        val addr = space.allocRawBytes(size, zeroInit = false, line = line)
        CVal.PtrVal(addr, CType.Pointer(CType.Void))
      }
      "calloc" -> {
        val count = args.getOrNull(0)?.asLong(line)?.toInt() ?: 0
        val elemSize = args.getOrNull(1)?.asLong(line)?.toInt() ?: 1
        val addr = space.allocRawBytes((count * elemSize).coerceAtLeast(1), zeroInit = true, line = line)
        CVal.PtrVal(addr, CType.Pointer(CType.Void))
      }
      "realloc" -> {
        val oldPtr = (args.getOrNull(0) as? CVal.PtrVal)?.address ?: 0
        val newSize = args.getOrNull(1)?.asLong(line)?.toInt() ?: 1
        val newAddr = space.allocRawBytes(newSize, zeroInit = true, line = line)
        if (oldPtr != 0) {
          val copyCount = min(space.blockSizeFrom(oldPtr, line), newSize)
          for (i in 0 until copyCount) {
            space.writeAt(newAddr + i, space.readAt(oldPtr + i, line), line)
          }
          runCatching { space.freeAddress(oldPtr, line) }
        }
        CVal.PtrVal(newAddr, CType.Pointer(CType.Void))
      }
      "free" -> {
        val ptr = (args.firstOrNull() as? CVal.PtrVal)?.address ?: 0
        space.freeAddress(ptr, line)
        CVal.VoidVal
      }
      "abs" -> CVal.IntVal(abs(args.firstOrNull()?.asLong(line) ?: 0L), CType.IntType)
      "atoi" -> {
        val s = readStrArg(args, 0, line).trim()
        val parsed = Regex("^[+-]?\\d+").find(s)?.value?.toLongOrNull() ?: 0L
        CVal.IntVal(parsed, CType.IntType)
      }
      "atof" -> {
        val s = readStrArg(args, 0, line).trim()
        val parsed = s.toDoubleOrNull() ?: 0.0
        CVal.FloatVal(parsed, CType.DoubleType)
      }
      "rand" -> CVal.IntVal(random.nextInt(0, Int.MAX_VALUE).toLong(), CType.IntType)
      "srand" -> {
        random = Random(args.firstOrNull()?.asLong(line) ?: 1L)
        CVal.VoidVal
      }
      "exit" -> {
        val code = args.firstOrNull()?.asLong(line)?.toInt() ?: 0
        throw CExitException(code)
      }

      // string.h
      "strlen" -> CVal.IntVal(readStrArg(args, 0, line).length.toLong(), CType.LongType)
      "strcpy" -> {
        val dst = (args.getOrNull(0) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "strcpy() expects char* dst", line)
        val srcStr = readStrArg(args, 1, line)
        space.writeCString(dst, srcStr, line = line)
        CVal.PtrVal(dst, CType.Pointer(CType.CharType))
      }
      "strncpy" -> {
        val dst = (args.getOrNull(0) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "strncpy() expects char* dst", line)
        val srcStr = readStrArg(args, 1, line)
        val n = args.getOrNull(2)?.asLong(line)?.toInt() ?: 0
        space.writeCString(dst, srcStr, maxChars = n.coerceAtLeast(0), line = line)
        CVal.PtrVal(dst, CType.Pointer(CType.CharType))
      }
      "strcat" -> {
        val dst = (args.getOrNull(0) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "strcat() expects char* dst", line)
        val existing = space.readCString(dst, line)
        val srcStr = readStrArg(args, 1, line)
        space.writeCString(dst, existing + srcStr, line = line)
        CVal.PtrVal(dst, CType.Pointer(CType.CharType))
      }
      "strcmp" -> {
        val a = readStrArg(args, 0, line)
        val b = readStrArg(args, 1, line)
        CVal.IntVal(a.compareTo(b).toLong(), CType.IntType)
      }
      "strncmp" -> {
        val n = args.getOrNull(2)?.asLong(line)?.toInt() ?: 0
        val a = readStrArg(args, 0, line).take(n.coerceAtLeast(0))
        val b = readStrArg(args, 1, line).take(n.coerceAtLeast(0))
        CVal.IntVal(a.compareTo(b).toLong(), CType.IntType)
      }
      "memset" -> {
        val dst = (args.getOrNull(0) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "memset() expects pointer", line)
        val value = args.getOrNull(1)?.asLong(line) ?: 0L
        val count = args.getOrNull(2)?.asLong(line)?.toInt() ?: 0
        val safeCount = min(count, space.blockSizeFrom(dst, line))
        for (i in 0 until safeCount) {
          space.writeAt(dst + i, CVal.IntVal(value, CType.IntType), line)
        }
        CVal.PtrVal(dst, CType.Pointer(CType.Void))
      }
      "memcpy" -> {
        val dst = (args.getOrNull(0) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "memcpy() expects dst pointer", line)
        val src = (args.getOrNull(1) as? CVal.PtrVal)?.address
          ?: throw CExecutionException("C_TYPE_ERROR", "memcpy() expects src pointer", line)
        val count = args.getOrNull(2)?.asLong(line)?.toInt() ?: 0
        val safeCount = min(count, min(space.blockSizeFrom(dst, line), space.blockSizeFrom(src, line)))
        for (i in 0 until safeCount) {
          space.writeAt(dst + i, space.readAt(src + i, line), line)
        }
        CVal.PtrVal(dst, CType.Pointer(CType.Void))
      }

      // math.h
      "sqrt" -> CVal.FloatVal(sqrt(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "pow" -> {
        val b = args.getOrNull(0)?.asDouble(line) ?: 0.0
        val e = args.getOrNull(1)?.asDouble(line) ?: 0.0
        CVal.FloatVal(b.pow(e), CType.DoubleType)
      }
      "fabs" -> CVal.FloatVal(abs(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "floor" -> CVal.FloatVal(floor(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "ceil" -> CVal.FloatVal(ceil(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "round" -> CVal.FloatVal(round(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "sin" -> CVal.FloatVal(sin(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "cos" -> CVal.FloatVal(cos(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "tan" -> CVal.FloatVal(tan(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "log" -> CVal.FloatVal(ln(args.firstOrNull()?.asDouble(line) ?: 1.0), CType.DoubleType)
      "exp" -> CVal.FloatVal(exp(args.firstOrNull()?.asDouble(line) ?: 0.0), CType.DoubleType)
      "fmin" -> {
        val a = args.getOrNull(0)?.asDouble(line) ?: 0.0
        val b = args.getOrNull(1)?.asDouble(line) ?: 0.0
        CVal.FloatVal(min(a, b), CType.DoubleType)
      }
      "fmax" -> {
        val a = args.getOrNull(0)?.asDouble(line) ?: 0.0
        val b = args.getOrNull(1)?.asDouble(line) ?: 0.0
        CVal.FloatVal(max(a, b), CType.DoubleType)
      }

      // ctype.h
      "isalpha" -> ctypeBool { it.isLetter() }(args, line)
      "isdigit" -> ctypeBool { it.isDigit() }(args, line)
      "isalnum" -> ctypeBool { it.isLetterOrDigit() }(args, line)
      "isspace" -> ctypeBool { it.isWhitespace() }(args, line)
      "toupper" -> CVal.IntVal((args.firstOrNull()?.asLong(line)?.toInt() ?: 0).toChar().uppercaseChar().code.toLong(), CType.IntType)
      "tolower" -> CVal.IntVal((args.firstOrNull()?.asLong(line)?.toInt() ?: 0).toChar().lowercaseChar().code.toLong(), CType.IntType)

      else -> throw CExecutionException("C_UNDEFINED", "Unknown standard function '$name'", line)
    }
  }

  private fun ctypeBool(pred: (Char) -> Boolean): (List<CVal>, Int) -> CVal = { args, line ->
    val ch = (args.firstOrNull()?.asLong(line)?.toInt() ?: 0).toChar()
    CVal.IntVal(if (pred(ch)) 1L else 0L, CType.IntType)
  }

  private fun readStrArg(args: List<CVal>, idx: Int, line: Int): String {
    val ptr = (args.getOrNull(idx) as? CVal.PtrVal)?.address
      ?: throw CExecutionException("C_TYPE_ERROR", "Expected char* argument", line)
    return space.readCString(ptr, line)
  }

  private fun formatPrintf(format: String, args: List<CVal>, line: Int): String {
    val out = StringBuilder()
    var i = 0
    var argIdx = 0
    while (i < format.length) {
      val c = format[i]
      if (c != '%') {
        out.append(c)
        i++
        continue
      }
      if (i + 1 < format.length && format[i + 1] == '%') {
        out.append('%')
        i += 2
        continue
      }
      val specStart = i
      i++
      while (i < format.length && format[i] in "-+ #0") i++
      while (i < format.length && format[i].isDigit()) i++
      if (i < format.length && format[i] == '.') {
        i++
        while (i < format.length && format[i].isDigit()) i++
      }
      if (i < format.length && (format[i] == 'l' || format[i] == 'h' || format[i] == 'z')) {
        i++
        if (i < format.length && format[i] == 'l') i++
      }
      if (i >= format.length) break
      val conv = format[i++]
      val spec = format.substring(specStart, i).replace("ll", "").replace("l", "").replace("h", "")
      val v = args.getOrNull(argIdx++) ?: CVal.IntVal(0L, CType.IntType)
      when (conv) {
        'd', 'i', 'u' -> {
          val num = v.asLong(line)
          val javaFmt = spec.dropLast(1) + "d"
          out.append(runCatching { String.format(Locale.US, javaFmt, num) }.getOrElse { num.toString() })
        }
        'x', 'X' -> {
          val num = v.asLong(line)
          val javaFmt = spec.dropLast(1) + conv
          out.append(runCatching { String.format(Locale.US, javaFmt, num) }.getOrElse { num.toString(16) })
        }
        'f', 'F', 'e', 'E', 'g', 'G' -> {
          val d = v.asDouble(line)
          val javaFmt = spec.dropLast(1) + conv
          out.append(runCatching { String.format(Locale.US, javaFmt, d) }.getOrElse { d.toString() })
        }
        'c' -> out.append((v.asLong(line).toInt() and 0xFF).toChar())
        's' -> {
          val addr = (v as? CVal.PtrVal)?.address ?: 0
          val str = if (addr == 0) "(null)" else space.readCString(addr, line)
          out.append(str)
        }
        'p' -> {
          val addr = (v as? CVal.PtrVal)?.address ?: v.asLong(line).toInt()
          out.append("0x${addr.toString(16)}")
        }
        else -> out.append(conv)
      }
    }
    return out.toString()
  }

  private fun ensureStdinLine(): Boolean {
    if (stdinPos < stdinBuffer.length) return true
    if (stdinEof) return false
    val next = callbacks.awaitInputLine()
    if (next == null) {
      if (callbacks.isCancelled()) {
        throw CExecutionException("STOPPED", "Execution stopped")
      }
      stdinEof = true
      return false
    }
    stdinBuffer = next
    stdinPos = 0
    return true
  }

  private fun readChar(): Int {
    if (!ensureStdinLine()) return -1
    return stdinBuffer[stdinPos++].code
  }

  private fun readLineForFgets(maxLen: Int): String? {
    if (maxLen <= 1 || !ensureStdinLine()) return null
    val take = min(maxLen - 1, stdinBuffer.length - stdinPos)
    val sub = stdinBuffer.substring(stdinPos, stdinPos + take)
    stdinPos += take
    return sub
  }

  private fun readNextToken(): String? {
    while (true) {
      if (!ensureStdinLine()) return null
      while (stdinPos < stdinBuffer.length && stdinBuffer[stdinPos].isWhitespace()) {
        stdinPos++
      }
      if (stdinPos < stdinBuffer.length) break
    }
    val start = stdinPos
    while (stdinPos < stdinBuffer.length && !stdinBuffer[stdinPos].isWhitespace()) {
      stdinPos++
    }
    return stdinBuffer.substring(start, stdinPos)
  }

  private fun executeScanf(args: List<CVal>, line: Int): CVal {
    if (args.isEmpty()) throw CExecutionException("C_TYPE_ERROR", "scanf() requires format string", line)
    val fmtPtr = (args[0] as? CVal.PtrVal)?.address
      ?: throw CExecutionException("C_TYPE_ERROR", "scanf() format must be char*", line)
    val format = space.readCString(fmtPtr, line)

    var matched = 0
    var argIdx = 1
    var i = 0
    while (i < format.length) {
      val c = format[i]
      if (c.isWhitespace()) {
        i++
        continue
      }
      if (c != '%') {
        i++
        continue
      }
      i++
      if (i < format.length && (format[i] == 'l' || format[i] == 'h')) i++
      if (i >= format.length) break
      val conv = format[i++]
      val targetPtr = (args.getOrNull(argIdx++) as? CVal.PtrVal)?.address
        ?: throw CExecutionException("C_TYPE_ERROR", "scanf() expects pointer argument", line)

      when (conv) {
        'd', 'i' -> {
          val tok = readNextToken() ?: return CVal.IntVal(if (matched == 0) -1L else matched.toLong(), CType.IntType)
          val v = tok.toLongOrNull() ?: break
          space.writeAt(targetPtr, CVal.IntVal(v, CType.IntType), line)
          matched++
        }
        'f' -> {
          val tok = readNextToken() ?: return CVal.IntVal(if (matched == 0) -1L else matched.toLong(), CType.IntType)
          val d = tok.toDoubleOrNull() ?: break
          val targetType = space.elementTypeAt(targetPtr, line)
          space.writeAt(targetPtr, CVal.FloatVal(d, targetType), line)
          matched++
        }
        's' -> {
          val tok = readNextToken() ?: return CVal.IntVal(if (matched == 0) -1L else matched.toLong(), CType.IntType)
          space.writeCString(targetPtr, tok, line = line)
          matched++
        }
        'c' -> {
          val ch = readChar()
          if (ch == -1) return CVal.IntVal(if (matched == 0) -1L else matched.toLong(), CType.IntType)
          space.writeAt(targetPtr, CVal.IntVal(ch.toLong(), CType.CharType), line)
          matched++
        }
      }
    }
    return CVal.IntVal(matched.toLong(), CType.IntType)
  }

  companion object {
    private val builtinNames =
      setOf(
        "printf", "fprintf", "puts", "putchar", "getchar", "fgets", "scanf",
        "malloc", "calloc", "realloc", "free", "abs", "atoi", "atof", "rand", "srand", "exit",
        "strlen", "strcpy", "strncpy", "strcat", "strcmp", "strncmp", "memset", "memcpy",
        "sqrt", "pow", "fabs", "floor", "ceil", "round", "sin", "cos", "tan", "log", "exp", "fmin", "fmax",
        "isalpha", "isdigit", "isalnum", "isspace", "toupper", "tolower",
      )
  }
}
