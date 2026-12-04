package com.example.runner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.runner.c.CRunnerEngine
import com.example.storage.CodeLanguage
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RunnerUiState(
  val activeFileName: String = "",
  val activeLanguage: CodeLanguage = CodeLanguage.PYTHON,
  val activeCode: String = "",
  val status: ExecutionStatus = ExecutionStatus.IDLE,
  val terminalLines: List<TerminalLine> = emptyList(),
  val stdinDraft: String = "",
  val waitingForInput: Boolean = false,
  val durationMs: Long? = null,
  val peakMemoryBytes: Long? = null,
  val lastErrorType: String = "",
  val lastErrorLine: Int? = null,
  val config: RunnerConfig = RunnerConfig(),
  val outputTruncated: Boolean = false,
  val errorExplanation: SimplifiedErrorExplanation? = null,
)

private sealed interface StdinSignal {
  data class Line(val value: String) : StdinSignal

  data object Eof : StdinSignal

  data object Cancelled : StdinSignal
}

class RunnerViewModel(
  private val pythonRunner: PythonRunnerEngine,
  private val cRunner: CRunnerEngine,
  private val preferencesRepository: RunnerPreferencesRepository,
  private val workspaceRootDir: File,
) : ViewModel() {

  private val _uiState = MutableStateFlow(RunnerUiState())
  val uiState: StateFlow<RunnerUiState> = _uiState.asStateFlow()

  private val nextLineId = AtomicLong(1L)
  private val consoleLock = Any()
  private val linesBuffer = ArrayList<TerminalLine>()
  private var partialLineBuffer: String = ""
  private var partialLineKind: TerminalLineKind? = null

  private var executionJob: Job? = null
  private var watchdogJob: Job? = null
  private var cancelledFlag = AtomicBoolean(false)
  private var timedOutFlag = AtomicBoolean(false)
  private val pythonThreadId = AtomicLong(0L)
  private var stdinQueue = LinkedBlockingQueue<StdinSignal>()

  init {
    viewModelScope.launch {
      preferencesRepository.config.collect { cfg ->
        _uiState.update { it.copy(config = cfg) }
      }
    }
  }

  fun syncActiveTarget(fileName: String, language: CodeLanguage, code: String) {
    val current = _uiState.value
    if (current.status == ExecutionStatus.RUNNING || current.status == ExecutionStatus.WAITING_INPUT) {
      return
    }
    _uiState.update {
      it.copy(
        activeFileName = fileName,
        activeLanguage = language,
        activeCode = code,
      )
    }
  }

  fun onStdinDraftChange(text: String) {
    _uiState.update { it.copy(stdinDraft = text) }
  }

  fun setTimeoutSeconds(seconds: Int) {
    viewModelScope.launch {
      preferencesRepository.setTimeoutSeconds(seconds)
    }
  }

  fun setMemoryLimitMb(mb: Int) {
    viewModelScope.launch {
      preferencesRepository.setMemoryLimitMb(mb)
    }
  }

  fun clearTerminal() {
    synchronized(consoleLock) {
      linesBuffer.clear()
      partialLineBuffer = ""
      partialLineKind = null
    }
    _uiState.update {
      it.copy(
        terminalLines = emptyList(),
        outputTruncated = false,
        durationMs = null,
        peakMemoryBytes = null,
        lastErrorType = "",
        lastErrorLine = null,
        errorExplanation = null,
        status =
          if (it.status == ExecutionStatus.RUNNING || it.status == ExecutionStatus.WAITING_INPUT) {
            it.status
          } else {
            ExecutionStatus.IDLE
          },
      )
    }
  }

  fun runCode(fileName: String, language: CodeLanguage, code: String) {
    if (executionJob?.isActive == true) {
      stopExecution()
    }

    clearTerminal()
    _uiState.update {
      it.copy(
        activeFileName = fileName,
        activeLanguage = language,
        activeCode = code,
        errorExplanation = null,
      )
    }

    val currentConfig = _uiState.value.config
    cancelledFlag = AtomicBoolean(false)
    timedOutFlag = AtomicBoolean(false)
    pythonThreadId.set(0L)
    stdinQueue = LinkedBlockingQueue()

    _uiState.update {
      it.copy(
        status = ExecutionStatus.RUNNING,
        waitingForInput = false,
        durationMs = null,
        peakMemoryBytes = null,
        lastErrorType = "",
        lastErrorLine = null,
        errorExplanation = null,
      )
    }

    watchdogJob?.cancel()
    watchdogJob =
      viewModelScope.launch {
        delay((currentConfig.timeoutSeconds + 1) * 1000L)
        if (executionJob?.isActive == true) {
          timedOutFlag.set(true)
          triggerStopSignals()
        }
      }

    executionJob =
      viewModelScope.launch {
        val callbacks =
          object : PythonRuntimeCallbacks {
            override fun onStdout(chunk: String) {
              appendStreamChunk(chunk, TerminalLineKind.STDOUT)
            }

            override fun onStderr(chunk: String) {
              appendStreamChunk(chunk, TerminalLineKind.STDERR)
            }

            override fun awaitInputLine(): String? {
              flushPartialLine()
              _uiState.update {
                it.copy(waitingForInput = true, status = ExecutionStatus.WAITING_INPUT)
              }
              return when (val signal = stdinQueue.take()) {
                is StdinSignal.Line -> {
                  _uiState.update {
                    it.copy(waitingForInput = false, status = ExecutionStatus.RUNNING)
                  }
                  signal.value
                }
                StdinSignal.Eof -> {
                  _uiState.update {
                    it.copy(waitingForInput = false, status = ExecutionStatus.RUNNING)
                  }
                  null
                }
                StdinSignal.Cancelled -> {
                  _uiState.update { it.copy(waitingForInput = false) }
                  null
                }
              }
            }

            override fun isCancelled(): Boolean = cancelledFlag.get()

            override fun onThreadStarted(pythonThreadId: Long) {
              this@RunnerViewModel.pythonThreadId.set(pythonThreadId)
            }
          }

        val result =
          try {
            when (language) {
              CodeLanguage.PYTHON ->
                pythonRunner.execute(
                  fileName = fileName.ifBlank { "script.py" },
                  code = code,
                  workingDir = workspaceRootDir.apply { mkdirs() }.absolutePath,
                  config = currentConfig,
                  callbacks = callbacks,
                )
              CodeLanguage.C ->
                cRunner.execute(
                  fileName = fileName.ifBlank { "main.c" },
                  code = code,
                  config = currentConfig,
                  callbacks = callbacks,
                )
            }
          } catch (t: Throwable) {
            appendStreamChunk(
              chunk = (t.message ?: t::class.java.simpleName) + "\n",
              kind = TerminalLineKind.STDERR,
            )
            RunnerExecutionResult(
              status = ExecutionStatus.ERROR,
              errorType = t::class.java.simpleName,
              errorMessage = t.message.orEmpty(),
            )
          }

        watchdogJob?.cancel()
        flushPartialLine()

        val finalStatus =
          if (timedOutFlag.get() && result.status == ExecutionStatus.STOPPED) {
            ExecutionStatus.TIMEOUT
          } else {
            result.status
          }

        val explanation =
          ErrorExplanationEngine.explain(
            status = finalStatus,
            errorType = result.errorType,
            errorLine = result.errorLine,
          )

        _uiState.update {
          it.copy(
            status = finalStatus,
            waitingForInput = false,
            durationMs = result.durationMs,
            peakMemoryBytes = result.peakMemoryBytes.takeIf { bytes -> bytes > 0L },
            lastErrorType = result.errorType,
            lastErrorLine = result.errorLine,
            errorExplanation = explanation,
          )
        }
      }
  }

  fun submitStdinLine() {
    val state = _uiState.value
    if (state.status != ExecutionStatus.RUNNING && state.status != ExecutionStatus.WAITING_INPUT) {
      return
    }
    val text = state.stdinDraft
    _uiState.update { it.copy(stdinDraft = "") }
    appendCompleteLine("> $text", TerminalLineKind.STDIN_ECHO)
    stdinQueue.offer(StdinSignal.Line("$text\n"))
  }

  fun sendEof() {
    val state = _uiState.value
    if (state.status != ExecutionStatus.RUNNING && state.status != ExecutionStatus.WAITING_INPUT) {
      return
    }
    appendCompleteLine("^D (EOF)", TerminalLineKind.SYSTEM)
    stdinQueue.offer(StdinSignal.Eof)
  }

  fun stopExecution() {
    if (executionJob?.isActive != true) return
    timedOutFlag.set(false)
    triggerStopSignals()
  }

  private fun triggerStopSignals() {
    cancelledFlag.set(true)
    stdinQueue.offer(StdinSignal.Cancelled)
    val tid = pythonThreadId.get()
    if (tid != 0L) {
      pythonRunner.requestInterrupt(tid)
    }
  }

  private fun appendStreamChunk(chunk: String, kind: TerminalLineKind) {
    if (chunk.isEmpty()) return
    val normalized = chunk.replace("\r\n", "\n").replace('\r', '\n')
    var truncated = false
    val snapshot: List<TerminalLine>

    synchronized(consoleLock) {
      if (partialLineKind != null && partialLineKind != kind && partialLineBuffer.isNotEmpty()) {
        addLineLocked(partialLineBuffer, partialLineKind!!)
        partialLineBuffer = ""
      }
      partialLineKind = kind

      var start = 0
      for (i in normalized.indices) {
        if (normalized[i] == '\n') {
          val piece = partialLineBuffer + normalized.substring(start, i)
          partialLineBuffer = ""
          addLineLocked(piece, kind)
          start = i + 1
        }
      }
      if (start < normalized.length) {
        partialLineBuffer += normalized.substring(start)
      }

      if (linesBuffer.size > MAX_TERMINAL_LINES) {
        val dropCount = linesBuffer.size - MAX_TERMINAL_LINES
        linesBuffer.subList(0, dropCount).clear()
        truncated = true
      }

      snapshot =
        if (partialLineBuffer.isNotEmpty()) {
          linesBuffer +
            TerminalLine(
              id = -1L,
              text = partialLineBuffer,
              kind = partialLineKind ?: kind,
            )
        } else {
          linesBuffer.toList()
        }
    }

    _uiState.update { state ->
      state.copy(
        terminalLines = snapshot,
        outputTruncated = state.outputTruncated || truncated,
      )
    }
  }

  private fun flushPartialLine() {
    val snapshot: List<TerminalLine>
    synchronized(consoleLock) {
      if (partialLineBuffer.isNotEmpty() && partialLineKind != null) {
        addLineLocked(partialLineBuffer, partialLineKind!!)
        partialLineBuffer = ""
        partialLineKind = null
      }
      snapshot = linesBuffer.toList()
    }
    _uiState.update { it.copy(terminalLines = snapshot) }
  }

  private fun appendCompleteLine(text: String, kind: TerminalLineKind) {
    appendStreamChunk("$text\n", kind)
  }

  private fun addLineLocked(text: String, kind: TerminalLineKind) {
    val trimmedText =
      if (text.length > MAX_LINE_LENGTH) text.take(MAX_LINE_LENGTH) + "…" else text
    linesBuffer.add(
      TerminalLine(
        id = nextLineId.getAndIncrement(),
        text = trimmedText,
        kind = kind,
      ),
    )
  }

  override fun onCleared() {
    watchdogJob?.cancel()
    triggerStopSignals()
    super.onCleared()
  }

  class Factory(
    private val pythonRunner: PythonRunnerEngine,
    private val cRunner: CRunnerEngine,
    private val preferencesRepository: RunnerPreferencesRepository,
    private val workspaceRootDir: File,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return RunnerViewModel(pythonRunner, cRunner, preferencesRepository, workspaceRootDir) as T
    }
  }

  companion object {
    const val MAX_TERMINAL_LINES = 1500
    const val MAX_LINE_LENGTH = 2000
  }
}
