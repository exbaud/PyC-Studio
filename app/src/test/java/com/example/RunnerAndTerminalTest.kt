package com.example

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.runner.ExecutionStatus
import com.example.runner.PythonRunnerEngine
import com.example.runner.PythonRuntimeCallbacks
import com.example.runner.RunnerConfig
import com.example.runner.RunnerExecutionResult
import com.example.runner.RunnerPreferencesRepository
import com.example.runner.RunnerViewModel
import com.example.runner.TerminalLineKind
import com.example.runner.c.EmbeddedCRunner
import com.example.storage.CodeLanguage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private class FakePythonRunnerEngine(
  private val behavior: (String, String, RunnerConfig, PythonRuntimeCallbacks) -> RunnerExecutionResult,
) : PythonRunnerEngine {
  val lastInterruptThreadId = AtomicLong(0L)

  override suspend fun execute(
    fileName: String,
    code: String,
    workingDir: String,
    config: RunnerConfig,
    callbacks: PythonRuntimeCallbacks,
  ): RunnerExecutionResult =
    withContext(Dispatchers.IO) {
      behavior(fileName, code, config, callbacks)
    }

  override fun requestInterrupt(pythonThreadId: Long) {
    lastInterruptThreadId.set(pythonThreadId)
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class RunnerAndTerminalTest {

  private fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      if (predicate()) return
      Thread.sleep(15)
    }
    Shadows.shadowOf(Looper.getMainLooper()).idle()
    assertTrue("Timed out waiting for condition", predicate())
  }

  @Test
  fun runnerPreferencesPersistTimeoutAndMemoryLimit() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = RunnerPreferencesRepository(context)

    prefs.setTimeoutSeconds(30)
    prefs.setMemoryLimitMb(256)

    val loaded = prefs.config.first()
    assertEquals(30, loaded.timeoutSeconds)
    assertEquals(256, loaded.memoryLimitMb)
  }

  @Test
  fun runnerHandlesStdoutStderrAndInteractiveStdin() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = RunnerPreferencesRepository(context)
    val fakeEngine =
      FakePythonRunnerEngine { _, _, _, callbacks ->
        callbacks.onThreadStarted(42L)
        callbacks.onStdout("Nom : ")
        val line = callbacks.awaitInputLine()
        callbacks.onStdout("Bonjour ${line?.trim()}\n")
        callbacks.onStderr("Avertissement mineur\n")
        RunnerExecutionResult(
          status = ExecutionStatus.SUCCESS,
          durationMs = 24L,
          peakMemoryBytes = 128_000L,
        )
      }

    val vm = RunnerViewModel(fakeEngine, EmbeddedCRunner(), prefs, File(context.cacheDir, "ws_test"))
    vm.runCode("test.py", CodeLanguage.PYTHON, "name = input('Nom : ')")

    awaitCondition { vm.uiState.value.waitingForInput }
    assertEquals(ExecutionStatus.WAITING_INPUT, vm.uiState.value.status)
    assertTrue(vm.uiState.value.terminalLines.any { it.text == "Nom : " && it.kind == TerminalLineKind.STDOUT })

    vm.onStdinDraftChange("Lina")
    vm.submitStdinLine()

    awaitCondition { vm.uiState.value.status == ExecutionStatus.SUCCESS }
    val lines = vm.uiState.value.terminalLines
    assertTrue(lines.any { it.text == "> Lina" && it.kind == TerminalLineKind.STDIN_ECHO })
    assertTrue(lines.any { it.text == "Bonjour Lina" && it.kind == TerminalLineKind.STDOUT })
    assertTrue(lines.any { it.text == "Avertissement mineur" && it.kind == TerminalLineKind.STDERR })
    assertEquals(24L, vm.uiState.value.durationMs)
    assertEquals(128_000L, vm.uiState.value.peakMemoryBytes)
  }

  @Test
  fun stopExecutionCancelsRunningScriptAndRequestsInterrupt() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = RunnerPreferencesRepository(context)
    val startedLatch = CountDownLatch(1)

    val fakeEngine =
      FakePythonRunnerEngine { _, _, _, callbacks ->
        callbacks.onThreadStarted(99L)
        startedLatch.countDown()
        while (!callbacks.isCancelled()) {
          Thread.sleep(10)
        }
        RunnerExecutionResult(
          status = ExecutionStatus.STOPPED,
          errorType = "KeyboardInterrupt",
          durationMs = 50L,
        )
      }

    val vm = RunnerViewModel(fakeEngine, EmbeddedCRunner(), prefs, File(context.cacheDir, "ws_stop"))
    vm.runCode("loop.py", CodeLanguage.PYTHON, "while True: pass")
    awaitCondition { startedLatch.count == 0L }

    vm.stopExecution()
    awaitCondition { vm.uiState.value.status == ExecutionStatus.STOPPED }
    assertEquals(99L, fakeEngine.lastInterruptThreadId.get())
    assertFalse(vm.uiState.value.waitingForInput)
  }

  @Test
  fun cFilesExecuteViaEmbeddedInterpreterAndShowErrorsClearly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = RunnerPreferencesRepository(context)
    val fakeEngine = FakePythonRunnerEngine { _, _, _, _ -> RunnerExecutionResult(ExecutionStatus.SUCCESS) }
    val vm = RunnerViewModel(fakeEngine, EmbeddedCRunner(), prefs, File(context.cacheDir, "ws_c"))

    vm.runCode(
      "calcul.c",
      CodeLanguage.C,
      """
      #include <stdio.h>
      int carre(int x) { return x * x; }
      int main(void) {
          printf("7^2 = %d\n", carre(7));
          return 0;
      }
      """.trimIndent(),
    )
    awaitCondition { vm.uiState.value.status == ExecutionStatus.SUCCESS }
    assertTrue(vm.uiState.value.terminalLines.any { it.text == "7^2 = 49" && it.kind == TerminalLineKind.STDOUT })

    vm.runCode(
      "bad.c",
      CodeLanguage.C,
      """
      #include <stdio.h>
      int main(void) {
          int x = 10 / 0;
          return 0;
      }
      """.trimIndent(),
    )
    awaitCondition { vm.uiState.value.status == ExecutionStatus.ERROR }
    assertEquals("C_DIV_ZERO", vm.uiState.value.lastErrorType)
    assertEquals(R.string.err_c_divzero_title, vm.uiState.value.errorExplanation?.titleRes)
  }

  @Test
  fun terminalCapsBufferedLinesForLowMemoryDevices() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = RunnerPreferencesRepository(context)
    val fakeEngine =
      FakePythonRunnerEngine { _, _, _, callbacks ->
        repeat(RunnerViewModel.MAX_TERMINAL_LINES + 200) { idx ->
          callbacks.onStdout("ligne $idx\n")
        }
        RunnerExecutionResult(status = ExecutionStatus.SUCCESS, durationMs = 10L)
      }

    val vm = RunnerViewModel(fakeEngine, EmbeddedCRunner(), prefs, File(context.cacheDir, "ws_cap"))
    vm.runCode("flood.py", CodeLanguage.PYTHON, "for i in range(2000): print(i)")
    awaitCondition { vm.uiState.value.status == ExecutionStatus.SUCCESS }

    assertTrue(vm.uiState.value.outputTruncated)
    assertTrue(vm.uiState.value.terminalLines.size <= RunnerViewModel.MAX_TERMINAL_LINES)
  }
}
