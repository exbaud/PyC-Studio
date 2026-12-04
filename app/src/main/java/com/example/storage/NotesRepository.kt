package com.example.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class NotesRepository(
  private val noteDao: NoteDao,
  private val workspaceDao: WorkspaceDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  val activeNotes: Flow<List<NoteEntity>> = noteDao.observeActiveNotes()
  val trashedNotes: Flow<List<NoteEntity>> = noteDao.observeTrashedNotes()

  suspend fun ensureStarterNotes() =
    withContext(ioDispatcher) {
      if (noteDao.countAllNotes() > 0) return@withContext
      val starterPy = workspaceDao.getFileById(1L)
      val starterC = workspaceDao.getFileById(2L)
      val now = System.currentTimeMillis()

      noteDao.insertNote(
        NoteEntity(
          title = "Bases Python & Boucles",
          markdownContent =
            """
            # Bases Python

            Points clés pour réviser :
            - Utiliser **def** pour définir une fonction claire
            - Penser à l'indentation de `4 espaces`

            > Astuce : appuie sur **Exécuter** directement sur le bloc ci-dessous !

            ```python
            carres = [n * n for n in range(1, 6)]
            print("Carrés :", carres)
            ```
            """.trimIndent(),
          tagsCsv = "python,bases,revision",
          linkedFileId = starterPy?.id,
          createdAt = now,
          updatedAt = now,
        ),
      )

      noteDao.insertNote(
        NoteEntity(
          title = "Pointeurs & Fonctions en C",
          markdownContent =
            """
            # Mémo C rapide

            Rappel sur les adresses et les pointeurs :
            - `&x` donne l'adresse de `x`
            - `*p` lit ou modifie la valeur pointée par `p`

            ```c
            #include <stdio.h>

            void doubler(int *val) {
                *val = *val * 2;
            }

            int main(void) {
                int x = 21;
                doubler(&x);
                printf("Résultat : %d\n", x);
                return 0;
            }
            ```
            """.trimIndent(),
          tagsCsv = "c,pointeurs,revision",
          linkedFileId = starterC?.id,
          createdAt = now - 1000L,
          updatedAt = now - 1000L,
        ),
      )
    }

  suspend fun createNote(
    title: String,
    markdownContent: String,
    tagsCsv: String,
    linkedFileId: Long?,
  ): NoteEntity =
    withContext(ioDispatcher) {
      val now = System.currentTimeMillis()
      val entity =
        NoteEntity(
          title = title.trim().ifEmpty { "Note" },
          markdownContent = markdownContent,
          tagsCsv = normalizeTagsCsv(tagsCsv),
          linkedFileId = linkedFileId,
          createdAt = now,
          updatedAt = now,
        )
      val id = noteDao.insertNote(entity)
      entity.copy(id = id)
    }

  suspend fun saveNote(note: NoteEntity): NoteEntity =
    withContext(ioDispatcher) {
      val updated =
        note.copy(
          tagsCsv = normalizeTagsCsv(note.tagsCsv),
          updatedAt = System.currentTimeMillis(),
        )
      noteDao.updateNote(updated)
      updated
    }

  suspend fun moveToTrash(noteId: Long) =
    withContext(ioDispatcher) {
      noteDao.moveNoteToTrash(noteId)
    }

  suspend fun restoreFromTrash(noteId: Long) =
    withContext(ioDispatcher) {
      noteDao.restoreNoteFromTrash(noteId)
    }

  suspend fun deletePermanently(noteId: Long) =
    withContext(ioDispatcher) {
      noteDao.deleteNotePermanently(noteId)
    }

  suspend fun emptyTrash() =
    withContext(ioDispatcher) {
      noteDao.emptyTrashedNotes()
    }

  companion object {
    fun normalizeTagsCsv(raw: String): String =
      raw
        .split(',')
        .map { it.trim().removePrefix("#").lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(",")
  }
}
