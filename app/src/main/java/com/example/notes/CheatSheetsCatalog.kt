package com.example.notes

import androidx.annotation.StringRes
import com.example.R
import com.example.storage.CodeLanguage

data class CheatSheetItem(
  val id: String,
  val language: CodeLanguage,
  @param:StringRes val titleRes: Int,
  @param:StringRes val summaryRes: Int,
  val code: String,
)

object CheatSheetsCatalog {
  val items: List<CheatSheetItem> =
    listOf(
      CheatSheetItem(
        id = "py_vars",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.cs_py_vars_title,
        summaryRes = R.string.cs_py_vars_summary,
        code =
          """
          nom = "Ada"
          age = 20
          moyenne = 16.5
          print(f"{nom} ({age} ans) : {moyenne}/20")
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "py_loops",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.cs_py_loops_title,
        summaryRes = R.string.cs_py_loops_summary,
        code =
          """
          for i in range(1, 5):
              print("Tour", i)

          notes = [14, 17, 19]
          print("Somme =", sum(notes))
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "py_funcs",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.cs_py_funcs_title,
        summaryRes = R.string.cs_py_funcs_summary,
        code =
          """
          def factorielle(n):
              return 1 if n <= 1 else n * factorielle(n - 1)

          print("5! =", factorielle(5))
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "py_dicts",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.cs_py_dicts_title,
        summaryRes = R.string.cs_py_dicts_summary,
        code =
          """
          coeffs = {"Algo": 4, "C": 3}
          for matiere, c in coeffs.items():
              print(matiere, "->", c)
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "c_io",
        language = CodeLanguage.C,
        titleRes = R.string.cs_c_io_title,
        summaryRes = R.string.cs_c_io_summary,
        code =
          """
          #include <stdio.h>

          int main(void) {
              int age = 20;
              double note = 16.5;
              printf("Age=%d Note=%.1f\n", age, note);
              return 0;
          }
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "c_loops",
        language = CodeLanguage.C,
        titleRes = R.string.cs_c_loops_title,
        summaryRes = R.string.cs_c_loops_summary,
        code =
          """
          #include <stdio.h>

          int main(void) {
              int s = 0;
              for (int i = 1; i <= 5; i++) s += i;
              printf("Somme = %d\n", s);
              return 0;
          }
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "c_pointers",
        language = CodeLanguage.C,
        titleRes = R.string.cs_c_pointers_title,
        summaryRes = R.string.cs_c_pointers_summary,
        code =
          """
          #include <stdio.h>

          void echanger(int *a, int *b) {
              int t = *a;
              *a = *b;
              *b = t;
          }

          int main(void) {
              int x = 4, y = 9;
              echanger(&x, &y);
              printf("x=%d y=%d\n", x, y);
              return 0;
          }
          """.trimIndent(),
      ),
      CheatSheetItem(
        id = "c_malloc",
        language = CodeLanguage.C,
        titleRes = R.string.cs_c_malloc_title,
        summaryRes = R.string.cs_c_malloc_summary,
        code =
          """
          #include <stdio.h>
          #include <stdlib.h>

          int main(void) {
              int *t = (int *)malloc(4 * sizeof(int));
              for (int i = 0; i < 4; i++) t[i] = i * 3;
              printf("t[3] = %d\n", t[3]);
              free(t);
              return 0;
          }
          """.trimIndent(),
      ),
    )

  fun filter(language: CodeLanguage?): List<CheatSheetItem> =
    if (language == null) items else items.filter { it.language == language }
}
