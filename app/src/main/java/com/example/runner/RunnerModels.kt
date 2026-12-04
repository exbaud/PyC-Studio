package com.example.runner

import com.example.storage.CodeLanguage
import kotlinx.serialization.Serializable

enum class ExecutionStatus {
  IDLE,
  RUNNING,
  WAITING_INPUT,
  SUCCESS,
  STOPPED,
  TIMEOUT,
  MEMORY_LIMIT,
  ERROR,
}

@Serializable
data class RunnerConfig(
  val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
  val memoryLimitMb: Int = DEFAULT_MEMORY_LIMIT_MB,
) {
  companion object {
    const val DEFAULT_TIMEOUT_SECONDS = 15
    const val DEFAULT_MEMORY_LIMIT_MB = 128
    val TIMEOUT_OPTIONS = listOf(5, 15, 30, 60)
    val MEMORY_OPTIONS_MB = listOf(64, 128, 256)
  }
}

enum class TerminalLineKind {
  STDOUT,
  STDERR,
  STDIN_ECHO,
  SYSTEM,
}

data class TerminalLine(
  val id: Long,
  val text: String,
  val kind: TerminalLineKind,
)

@Serializable
data class RunnerExecutionResult(
  val status: ExecutionStatus,
  val errorType: String = "",
  val errorMessage: String = "",
  val errorLine: Int? = null,
  val durationMs: Long = 0L,
  val peakMemoryBytes: Long = 0L,
)

interface PythonRuntimeCallbacks {
  fun onStdout(chunk: String)

  fun onStderr(chunk: String)

  fun awaitInputLine(): String?

  fun isCancelled(): Boolean

  fun onThreadStarted(pythonThreadId: Long)
}

interface PythonRunnerEngine {
  suspend fun execute(
    fileName: String,
    code: String,
    workingDir: String,
    config: RunnerConfig,
    callbacks: PythonRuntimeCallbacks,
  ): RunnerExecutionResult

  fun requestInterrupt(pythonThreadId: Long)
}

data class PendingRunRequest(
  val fileId: Long?,
  val fileName: String,
  val language: CodeLanguage,
  val code: String,
)
