package com.example.runner.c

import kotlin.math.max

sealed interface CVal {
  val type: CType

  data class IntVal(val value: Long, override val type: CType = CType.IntType) : CVal

  data class FloatVal(val value: Double, override val type: CType = CType.DoubleType) : CVal

  data class PtrVal(val address: Int, override val type: CType) : CVal

  data class StructVal(val typeName: String, val fields: MutableMap<String, CVal>) : CVal {
    override val type: CType = CType.StructType(typeName)
  }

  data object VoidVal : CVal {
    override val type: CType = CType.Void
  }

  fun asLong(line: Int): Long =
    when (this) {
      is IntVal -> value
      is FloatVal -> value.toLong()
      is PtrVal -> address.toLong()
      else -> throw CExecutionException("C_TYPE_ERROR", "Expected numeric value", line)
    }

  fun asDouble(line: Int): Double =
    when (this) {
      is FloatVal -> value
      is IntVal -> value.toDouble()
      else -> throw CExecutionException("C_TYPE_ERROR", "Expected floating-point or integer value", line)
    }

  fun asBoolean(line: Int): Boolean =
    when (this) {
      is IntVal -> value != 0L
      is FloatVal -> value != 0.0
      is PtrVal -> address != 0
      else -> throw CExecutionException("C_TYPE_ERROR", "Condition must be scalar", line)
    }

  fun deepCopy(): CVal =
    when (this) {
      is StructVal ->
        StructVal(
          typeName,
          fields.mapValuesTo(linkedMapOf()) { it.value.deepCopy() },
        )
      else -> this
    }
}

sealed interface LValue {
  fun read(space: CAddressSpace, line: Int): CVal

  fun write(space: CAddressSpace, value: CVal, line: Int)

  fun addressOf(space: CAddressSpace, line: Int): CVal.PtrVal
}

data class SlotRef(val address: Int, val slotType: CType)

private class HeapBlock(
  val startAddress: Int,
  val elements: MutableList<CVal>,
  var elementType: CType,
  val isHeapAllocated: Boolean,
  var freed: Boolean = false,
) {
  val endAddressExclusive: Int
    get() = startAddress + elements.size
}

class CAddressSpace(
  private val structs: Map<String, CStructDef>,
  private val maxBytes: Long,
) {
  private val blocks = linkedMapOf<Int, HeapBlock>()
  private var nextAddress = 0x1000
  private var currentUsedBytes = 0L
  var peakUsedBytes = 0L
    private set

  private fun trackAlloc(bytes: Long, line: Int) {
    currentUsedBytes += bytes
    peakUsedBytes = max(peakUsedBytes, currentUsedBytes)
    if (maxBytes > 0L && currentUsedBytes > maxBytes) {
      throw CExecutionException("MEMORY_LIMIT", "Memory limit exceeded", line)
    }
  }

  fun allocSlot(type: CType, initial: CVal, isHeap: Boolean = false, line: Int = 0): Int {
    val start = nextAddress
    val elems = mutableListOf(coerce(initial, type, line))
    val block = HeapBlock(start, elems, type, isHeap)
    blocks[start] = block
    nextAddress += 1
    trackAlloc(type.byteSize(structs).toLong().coerceAtLeast(1L), line)
    return start
  }

  fun allocArray(elementType: CType, count: Int, isHeap: Boolean = false, zeroInit: Boolean = true, line: Int = 0): Int {
    if (count < 0 || count > 2_000_000) {
      throw CExecutionException("C_MEMORY_ERROR", "Invalid allocation size ($count)", line)
    }
    val safeCount = count.coerceAtLeast(1)
    val start = nextAddress
    val elems = MutableList(safeCount) { if (zeroInit) defaultValue(elementType) else CVal.IntVal(0L, elementType) }
    val block = HeapBlock(start, elems, elementType, isHeap)
    blocks[start] = block
    nextAddress += safeCount
    trackAlloc(safeCount.toLong() * elementType.byteSize(structs).toLong().coerceAtLeast(1L), line)
    return start
  }

  fun allocRawBytes(byteCount: Int, zeroInit: Boolean, line: Int): Int {
    if (byteCount < 0 || byteCount > 4_000_000) {
      throw CExecutionException("C_MEMORY_ERROR", "Invalid malloc size ($byteCount)", line)
    }
    val count = byteCount.coerceAtLeast(1)
    return allocArray(CType.CharType, count, isHeap = true, zeroInit = zeroInit, line = line)
  }

  fun allocStringLiteral(text: String): Int {
    val start = nextAddress
    val chars = MutableList<CVal>(text.length + 1) { idx ->
      val code = if (idx < text.length) text[idx].code.toLong() else 0L
      CVal.IntVal(code, CType.CharType)
    }
    blocks[start] = HeapBlock(start, chars, CType.CharType, isHeapAllocated = false)
    nextAddress += chars.size
    return start
  }

  fun freeAddress(address: Int, line: Int) {
    if (address == 0) return
    val block = blocks[address]
      ?: throw CExecutionException("C_MEMORY_ERROR", "Invalid pointer passed to free()", line)
    if (!block.isHeapAllocated) {
      throw CExecutionException("C_MEMORY_ERROR", "Cannot free stack or static memory", line)
    }
    if (block.freed) {
      throw CExecutionException("C_MEMORY_ERROR", "Double free detected", line)
    }
    block.freed = true
    val freedBytes = block.elements.size.toLong() * block.elementType.byteSize(structs).toLong().coerceAtLeast(1L)
    currentUsedBytes = (currentUsedBytes - freedBytes).coerceAtLeast(0L)
  }

  private fun findBlock(address: Int, line: Int): Pair<HeapBlock, Int> {
    if (address == 0) {
      throw CExecutionException("C_NULL_PTR", "NULL pointer dereference", line)
    }
    for (block in blocks.values) {
      if (address >= block.startAddress && address < block.endAddressExclusive) {
        if (block.freed) {
          throw CExecutionException("C_MEMORY_ERROR", "Use after free detected", line)
        }
        return block to (address - block.startAddress)
      }
    }
    throw CExecutionException("C_MEMORY_ERROR", "Out-of-bounds memory access", line)
  }

  fun readAt(address: Int, line: Int): CVal {
    val (block, offset) = findBlock(address, line)
    return block.elements[offset]
  }

  fun writeAt(address: Int, value: CVal, line: Int) {
    val (block, offset) = findBlock(address, line)
    block.elements[offset] = coerce(value, block.elementType, line)
  }

  fun elementTypeAt(address: Int, line: Int): CType = findBlock(address, line).first.elementType

  fun readCString(address: Int, line: Int): String {
    if (address == 0) throw CExecutionException("C_NULL_PTR", "NULL string pointer", line)
    val (block, startOffset) = findBlock(address, line)
    val sb = StringBuilder()
    var idx = startOffset
    while (idx < block.elements.size) {
      val ch = block.elements[idx].asLong(line).toInt()
      if (ch == 0) break
      sb.append((ch and 0xFF).toChar())
      idx++
    }
    return sb.toString()
  }

  fun writeCString(address: Int, value: String, maxChars: Int = Int.MAX_VALUE, line: Int) {
    val (block, startOffset) = findBlock(address, line)
    var i = 0
    while (i < value.length && i < maxChars && startOffset + i < block.elements.size - 1) {
      block.elements[startOffset + i] = CVal.IntVal(value[i].code.toLong(), CType.CharType)
      i++
    }
    if (startOffset + i < block.elements.size) {
      block.elements[startOffset + i] = CVal.IntVal(0L, CType.CharType)
    }
  }

  fun blockSizeFrom(address: Int, line: Int): Int {
    val (block, offset) = findBlock(address, line)
    return (block.elements.size - offset).coerceAtLeast(0)
  }

  fun defaultValue(type: CType): CVal =
    when (type) {
      CType.Void -> CVal.VoidVal
      CType.CharType, CType.IntType, CType.LongType, CType.BoolType -> CVal.IntVal(0L, type)
      CType.FloatType, CType.DoubleType -> CVal.FloatVal(0.0, type)
      is CType.Pointer -> CVal.PtrVal(0, type)
      is CType.ArrayType -> {
        val addr = allocArray(type.element, type.length, isHeap = false, zeroInit = true)
        CVal.PtrVal(addr, CType.Pointer(type.element))
      }
      is CType.StructType -> {
        val def = structs[type.name]
        val fields = linkedMapOf<String, CVal>()
        def?.fields?.forEach { f -> fields[f.name] = defaultValue(f.type) }
        CVal.StructVal(type.name, fields)
      }
    }

  fun coerce(value: CVal, targetType: CType, line: Int): CVal {
    return when (targetType) {
      CType.Void -> CVal.VoidVal
      CType.CharType -> CVal.IntVal(value.asLong(line).toByte().toLong(), CType.CharType)
      CType.BoolType -> CVal.IntVal(if (value.asBoolean(line)) 1L else 0L, CType.BoolType)
      CType.IntType -> CVal.IntVal(value.asLong(line).toInt().toLong(), CType.IntType)
      CType.LongType -> CVal.IntVal(value.asLong(line), CType.LongType)
      CType.FloatType -> CVal.FloatVal(value.asDouble(line).toFloat().toDouble(), CType.FloatType)
      CType.DoubleType -> CVal.FloatVal(value.asDouble(line), CType.DoubleType)
      is CType.Pointer -> {
        when (value) {
          is CVal.PtrVal -> CVal.PtrVal(value.address, targetType)
          is CVal.IntVal -> CVal.PtrVal(value.value.toInt(), targetType)
          else -> throw CExecutionException("C_TYPE_ERROR", "Incompatible pointer conversion", line)
        }
      }
      is CType.StructType -> {
        if (value is CVal.StructVal && value.typeName == targetType.name) {
          value.deepCopy()
        } else {
          throw CExecutionException("C_TYPE_ERROR", "Incompatible struct assignment", line)
        }
      }
      is CType.ArrayType -> value
    }
  }
}
