package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.i18n.AppLanguage
import com.example.i18n.LanguageRepository
import com.example.runner.ErrorExplanationEngine
import com.example.runner.ExecutionStatus
import com.example.runner.PythonRuntimeCallbacks
import com.example.runner.RunnerConfig
import com.example.runner.c.EmbeddedCRunner
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CInterpreterTest {

  private fun runC(
    code: String,
    stdinLines: List<String> = emptyList(),
    cancelled: AtomicBoolean = AtomicBoolean(false),
    config: RunnerConfig = RunnerConfig(),
  ): Triple<com.example.runner.RunnerExecutionResult, String, String> = runBlocking {
    val stdout = StringBuilder()
    val stderr = StringBuilder()
    val inputs = ArrayDeque(stdinLines)
    val callbacks =
      object : PythonRuntimeCallbacks {
        override fun onStdout(chunk: String) {
          stdout.append(chunk)
        }

        override fun onStderr(chunk: String) {
          stderr.append(chunk)
        }

        override fun awaitInputLine(): String? = inputs.removeFirstOrNull()?.let { "$it\n" }

        override fun isCancelled(): Boolean = cancelled.get()

        override fun onThreadStarted(pythonThreadId: Long) = Unit
      }
    val res = EmbeddedCRunner().execute("test.c", code, config, callbacks)
    Triple(res, stdout.toString(), stderr.toString())
  }

  @Test
  fun executesPointersStructsRecursionAndStdlib() {
    val code =
      """
      #include <stdio.h>
      #include <stdlib.h>
      #include <string.h>
      #include <math.h>
      #define MULT 2

      typedef struct {
          char nom[32];
          double note;
      } Etudiant;

      void swap(int *a, int *b) {
          int tmp = *a;
          *a = *b;
          *b = tmp;
      }

      int fact(int n) {
          if (n <= 1) return 1;
          return n * fact(n - 1);
      }

      int main(void) {
          int x = 3, y = 9;
          swap(&x, &y);
          Etudiant e;
          strcpy(e.nom, "Lina");
          e.note = sqrt(16.0) * MULT;
          int *arr = (int *)malloc(3 * sizeof(int));
          for (int i = 0; i < 3; i++) arr[i] = (i + 1) * 10;
          printf("%d-%d|%s=%.1f|f=%d|a2=%d\n", x, y, e.nom, e.note, fact(5), arr[2]);
          free(arr);
          return 0;
      }
      """.trimIndent()

    val (res, stdout, stderr) = runC(code)
    assertEquals("", stderr)
    assertEquals(ExecutionStatus.SUCCESS, res.status)
    assertEquals("9-3|Lina=8.0|f=120|a2=30\n", stdout)
  }

  @Test
  fun executesScanfAndControlFlow() {
    val code =
      """
      #include <stdio.h>
      int main(void) {
          int n = 0;
          scanf("%d", &n);
          int sum = 0;
          for (int i = 1; i <= n; i++) {
              if (i == 3) continue;
              sum += i;
          }
          printf("sum=%d\n", sum);
          return 0;
      }
      """.trimIndent()

    val (res, stdout, _) = runC(code, stdinLines = listOf("5"))
    assertEquals(ExecutionStatus.SUCCESS, res.status)
    assertEquals("sum=12\n", stdout)
  }

  @Test
  fun catchesNullDereferenceSyntaxAndMissingMain() {
    val (nullRes, _, _) =
      runC(
        """
        int main(void) {
            int *p = NULL;
            *p = 5;
            return 0;
        }
        """.trimIndent(),
      )
    assertEquals(ExecutionStatus.ERROR, nullRes.status)
    assertEquals("C_NULL_PTR", nullRes.errorType)

    val (syntaxRes, _, _) =
      runC(
        """
        int main(void) {
            int x = 1
            return 0;
        }
        """.trimIndent(),
      )
    assertEquals(ExecutionStatus.ERROR, syntaxRes.status)
    assertEquals("C_SYNTAX", syntaxRes.errorType)

    val (noMainRes, _, _) = runC("int helper(void) { return 1; }")
    assertEquals(ExecutionStatus.ERROR, noMainRes.status)
    assertEquals("C_MISSING_MAIN", noMainRes.errorType)
  }

  @Test
  fun errorExplanationEngineResolvesInFrenchAndEnglish() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val langRepo = LanguageRepository(base)
    val fr = langRepo.createLocalizedContext(base, AppLanguage.FR)
    val en = langRepo.createLocalizedContext(base, AppLanguage.EN)

    val pyZero = ErrorExplanationEngine.explain(ExecutionStatus.ERROR, "ZeroDivisionError", 4)
    assertNotNull(pyZero)
    assertTrue(fr.getString(pyZero!!.titleRes).contains("zéro", ignoreCase = true))
    assertTrue(en.getString(pyZero.titleRes).contains("Zero", ignoreCase = true))

    val cNull = ErrorExplanationEngine.explain(ExecutionStatus.ERROR, "C_NULL_PTR", 7)
    assertNotNull(cNull)
    assertTrue(fr.getString(cNull!!.titleRes).contains("NULL"))
    assertTrue(en.getString(cNull.titleRes).contains("NULL"))
  }
}
