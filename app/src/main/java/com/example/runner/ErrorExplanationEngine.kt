package com.example.runner

import androidx.annotation.StringRes
import com.example.R

data class SimplifiedErrorExplanation(
  @param:StringRes val titleRes: Int,
  @param:StringRes val bodyRes: Int,
  @param:StringRes val tipRes: Int,
  val genericErrorName: String? = null,
  val line: Int? = null,
)

object ErrorExplanationEngine {
  fun explain(
    status: ExecutionStatus,
    errorType: String,
    errorLine: Int?,
  ): SimplifiedErrorExplanation? {
    return when (status) {
      ExecutionStatus.TIMEOUT ->
        SimplifiedErrorExplanation(
          titleRes = R.string.err_timeout_title,
          bodyRes = R.string.err_timeout_body,
          tipRes = R.string.err_timeout_tip,
          line = errorLine,
        )
      ExecutionStatus.MEMORY_LIMIT ->
        SimplifiedErrorExplanation(
          titleRes = R.string.err_memory_title,
          bodyRes = R.string.err_memory_body,
          tipRes = R.string.err_memory_tip,
          line = errorLine,
        )
      ExecutionStatus.ERROR -> mapErrorType(errorType, errorLine)
      else -> null
    }
  }

  private fun mapErrorType(errorType: String, errorLine: Int?): SimplifiedErrorExplanation {
    return when (errorType) {
      // Python errors
      "SyntaxError" ->
        SimplifiedErrorExplanation(R.string.err_py_syntax_title, R.string.err_py_syntax_body, R.string.err_py_syntax_tip, line = errorLine)
      "IndentationError", "TabError" ->
        SimplifiedErrorExplanation(R.string.err_py_indent_title, R.string.err_py_indent_body, R.string.err_py_indent_tip, line = errorLine)
      "NameError", "UnboundLocalError" ->
        SimplifiedErrorExplanation(R.string.err_py_name_title, R.string.err_py_name_body, R.string.err_py_name_tip, line = errorLine)
      "TypeError" ->
        SimplifiedErrorExplanation(R.string.err_py_type_title, R.string.err_py_type_body, R.string.err_py_type_tip, line = errorLine)
      "ValueError" ->
        SimplifiedErrorExplanation(R.string.err_py_value_title, R.string.err_py_value_body, R.string.err_py_value_tip, line = errorLine)
      "ZeroDivisionError" ->
        SimplifiedErrorExplanation(R.string.err_py_divzero_title, R.string.err_py_divzero_body, R.string.err_py_divzero_tip, line = errorLine)
      "IndexError", "KeyError" ->
        SimplifiedErrorExplanation(R.string.err_py_index_title, R.string.err_py_index_body, R.string.err_py_index_tip, line = errorLine)
      "AttributeError" ->
        SimplifiedErrorExplanation(R.string.err_py_attr_title, R.string.err_py_attr_body, R.string.err_py_attr_tip, line = errorLine)
      "RecursionError" ->
        SimplifiedErrorExplanation(R.string.err_py_recursion_title, R.string.err_py_recursion_body, R.string.err_py_recursion_tip, line = errorLine)
      "ModuleNotFoundError", "ImportError" ->
        SimplifiedErrorExplanation(R.string.err_py_import_title, R.string.err_py_import_body, R.string.err_py_import_tip, line = errorLine)

      // Embedded C errors
      "C_SYNTAX" ->
        SimplifiedErrorExplanation(R.string.err_c_syntax_title, R.string.err_c_syntax_body, R.string.err_c_syntax_tip, line = errorLine)
      "C_UNDEFINED" ->
        SimplifiedErrorExplanation(R.string.err_c_undefined_title, R.string.err_c_undefined_body, R.string.err_c_undefined_tip, line = errorLine)
      "C_NULL_PTR" ->
        SimplifiedErrorExplanation(R.string.err_c_nullptr_title, R.string.err_c_nullptr_body, R.string.err_c_nullptr_tip, line = errorLine)
      "C_DIV_ZERO" ->
        SimplifiedErrorExplanation(R.string.err_c_divzero_title, R.string.err_c_divzero_body, R.string.err_c_divzero_tip, line = errorLine)
      "C_MEMORY_ERROR" ->
        SimplifiedErrorExplanation(R.string.err_c_memory_title, R.string.err_c_memory_body, R.string.err_c_memory_tip, line = errorLine)
      "C_TYPE_ERROR" ->
        SimplifiedErrorExplanation(R.string.err_c_type_title, R.string.err_c_type_body, R.string.err_c_type_tip, line = errorLine)
      "C_STACK_OVERFLOW" ->
        SimplifiedErrorExplanation(R.string.err_c_stack_title, R.string.err_c_stack_body, R.string.err_c_stack_tip, line = errorLine)
      "C_MISSING_MAIN" ->
        SimplifiedErrorExplanation(R.string.err_c_missing_main_title, R.string.err_c_missing_main_body, R.string.err_c_missing_main_tip, line = errorLine)
      "C_HEADER" ->
        SimplifiedErrorExplanation(R.string.err_c_header_title, R.string.err_c_header_body, R.string.err_c_header_tip, line = errorLine)
      "C_EXIT_CODE" ->
        SimplifiedErrorExplanation(R.string.err_c_exit_title, R.string.err_c_exit_body, R.string.err_c_exit_tip, line = errorLine)

      else ->
        SimplifiedErrorExplanation(
          titleRes = R.string.err_generic_title,
          bodyRes = R.string.err_generic_body,
          tipRes = R.string.err_generic_tip,
          genericErrorName = errorType.ifBlank { "Runtime" },
          line = errorLine,
        )
    }
  }
}
