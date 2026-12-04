package com.example.editor

import androidx.annotation.StringRes
import com.example.R
import com.example.storage.CodeLanguage

data class CodeSnippet(
  val id: String,
  val language: CodeLanguage,
  @param:StringRes val titleRes: Int,
  val code: String,
)

object SnippetsCatalog {
  val allSnippets: List<CodeSnippet> =
    listOf(
      CodeSnippet(
        id = "py_main",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_main_title,
        code =
          """
          def main():
              nom = input("Nom : ")
              print(f"Bonjour {nom} !")

          if __name__ == "__main__":
              main()
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "py_for",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_for_title,
        code =
          """
          for i in range(10):
              print(i)
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "py_while",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_while_title,
        code =
          """
          compteur = 0
          while compteur < 5:
              print(compteur)
              compteur += 1
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "py_def",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_def_title,
        code =
          """
          def calculer(a, b):
              return a + b
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "py_listcomp",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_listcomp_title,
        code = "carres = [x * x for x in range(1, 11)]\nprint(carres)\n",
      ),
      CodeSnippet(
        id = "py_try",
        language = CodeLanguage.PYTHON,
        titleRes = R.string.snippet_py_try_title,
        code =
          """
          try:
              valeur = int(input("Nombre : "))
              print(100 / valeur)
          except ValueError:
              print("Entier attendu.")
          except ZeroDivisionError:
              print("Division par zéro impossible.")
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_main",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_main_title,
        code =
          """
          #include <stdio.h>

          int main(void) {
              printf("Bonjour !\n");
              return 0;
          }
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_for",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_for_title,
        code =
          """
          for (int i = 0; i < 10; i++) {
              printf("%d\n", i);
          }
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_scanf",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_scanf_title,
        code =
          """
          int n = 0;
          printf("Nombre : ");
          scanf("%d", &n);
          printf("Lu : %d\n", n);
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_func",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_func_title,
        code =
          """
          int somme(int a, int b) {
              return a + b;
          }
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_struct",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_struct_title,
        code =
          """
          typedef struct {
              char nom[32];
              double note;
          } Etudiant;
          """.trimIndent() + "\n",
      ),
      CodeSnippet(
        id = "c_malloc",
        language = CodeLanguage.C,
        titleRes = R.string.snippet_c_array_title,
        code =
          """
          int *tab = (int *)malloc(5 * sizeof(int));
          if (tab != NULL) {
              for (int i = 0; i < 5; i++) tab[i] = i * 2;
              free(tab);
          }
          """.trimIndent() + "\n",
      ),
    )

  fun forLanguage(language: CodeLanguage): List<CodeSnippet> =
    allSnippets.filter { it.language == language }
}
