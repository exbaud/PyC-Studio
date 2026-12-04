package com.example.runner

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class PythonRunnerJsonPayload(
  val status: String = "ERROR",
  val errorType: String = "",
  val errorMessage: String = "",
  val errorLine: Int? = null,
  val durationMs: Long = 0L,
  val peakMemoryBytes: Long = 0L,
)

/**
 * Bridge exposed directly to `pyc_runner.py` inside Chaquopy.
 * Method names and signatures must match `pyc_runner.py` calls.
 */
class ChaquopyBridgeAdapter(
  private val callbacks: PythonRuntimeCallbacks,
) {
  fun onStdout(text: String) {
    callbacks.onStdout(text)
  }

  fun onStderr(text: String) {
    callbacks.onStderr(text)
  }

  fun readInputLine(): String? = callbacks.awaitInputLine()

  fun isCancelled(): Boolean = callbacks.isCancelled()

  fun onThreadStarted(threadId: Long) {
    callbacks.onThreadStarted(threadId)
  }
}

class ChaquopyPythonRunner(
  private val appContext: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PythonRunnerEngine {

  private val json = Json { ignoreUnknownKeys = true }

  private fun ensurePythonStarted(): Python {
    synchronized(ChaquopyPythonRunner::class.java) {
      if (!Python.isStarted()) {
        Python.start(AndroidPlatform(appContext))
      }
    }
    return Python.getInstance()
  }

  override suspend fun execute(
    fileName: String,
    code: String,
    workingDir: String,
    config: RunnerConfig,
    callbacks: PythonRuntimeCallbacks,
  ): RunnerExecutionResult =
    withContext(ioDispatcher) {
      val python = ensurePythonStarted()
      val runnerModule = python.getModule("pyc_runner")
      val bridge = ChaquopyBridgeAdapter(callbacks)
      val rawJson =
        runnerModule
          .callAttr(
            "execute_script",
            fileName,
            code,
            workingDir,
            config.timeoutSeconds,
            config.memoryLimitMb,
            bridge,
          )
          .toString()

      val payload =
        runCatching { json.decodeFromString<PythonRunnerJsonPayload>(rawJson) }
          .getOrElse {
            PythonRunnerJsonPayload(
              status = "ERROR",
              errorType = "BridgeError",
              errorMessage = it.message ?: "Invalid runner response",
            )
          }

      val mappedStatus =
        when (payload.status) {
          "SUCCESS" -> ExecutionStatus.SUCCESS
          "STOPPED" -> ExecutionStatus.STOPPED
          "TIMEOUT" -> ExecutionStatus.TIMEOUT
          "MEMORY_LIMIT" -> ExecutionStatus.MEMORY_LIMIT
          else -> ExecutionStatus.ERROR
        }

      RunnerExecutionResult(
        status = mappedStatus,
        errorType = payload.errorType,
        errorMessage = payload.errorMessage,
        errorLine = payload.errorLine,
        durationMs = payload.durationMs,
        peakMemoryBytes = payload.peakMemoryBytes,
      )
    }

  override fun requestInterrupt(pythonThreadId: Long) {
    if (pythonThreadId == 0L || !Python.isStarted()) return
    runCatching {
      val py = Python.getInstance()
      py.getModule("pyc_runner").callAttr("interrupt_thread", pythonThreadId)
    }
  }
}
