package com.example.storage

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class WorkspaceRepository(
  private val appContext: Context,
  private val workspaceDao: WorkspaceDao,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val workspaceRoot: File
    get() = File(appContext.filesDir, "workspace").apply { mkdirs() }

  val activeFolders: Flow<List<ProjectFolderEntity>> = workspaceDao.observeActiveFolders()
  val trashedFolders: Flow<List<ProjectFolderEntity>> = workspaceDao.observeTrashedFolders()
  val activeFiles: Flow<List<CodeFileEntity>> = workspaceDao.observeActiveFiles()
  val trashedFiles: Flow<List<CodeFileEntity>> = workspaceDao.observeTrashedFiles()

  suspend fun ensureStarterWorkspace() =
    withContext(ioDispatcher) {
      if (workspaceDao.countAllFiles() > 0) return@withContext

      val pyFolderId = workspaceDao.insertFolder(ProjectFolderEntity(name = "Python"))
      val cFolderId = workspaceDao.insertFolder(ProjectFolderEntity(name = "C"))

      createFileInternal(
        folderId = pyFolderId,
        rawName = "bonjour.py",
        language = CodeLanguage.PYTHON,
        initialContent =
          """
          # Premier script Python
          def saluer(nom):
              return f"Bonjour {nom} !"

          for i in range(1, 4):
              print(i, saluer("Étudiante"))
          """.trimIndent() + "\n",
      )

      createFileInternal(
        folderId = cFolderId,
        rawName = "calcul.c",
        language = CodeLanguage.C,
        initialContent =
          """
          #include <stdio.h>

          int carre(int x) {
              return x * x;
          }

          int main(void) {
              printf("7^2 = %d\n", carre(7));
              return 0;
          }
          """.trimIndent() + "\n",
      )
    }

  suspend fun createFolder(name: String): Long =
    withContext(ioDispatcher) {
      val clean = name.trim().ifEmpty { "Projet" }
      workspaceDao.insertFolder(ProjectFolderEntity(name = clean))
    }

  suspend fun renameFolder(folderId: Long, newName: String) =
    withContext(ioDispatcher) {
      val clean = newName.trim()
      if (clean.isNotEmpty()) {
        workspaceDao.renameFolder(folderId, clean)
      }
    }

  suspend fun moveFolderToTrash(folderId: Long) =
    withContext(ioDispatcher) {
      workspaceDao.detachFilesFromFolder(folderId)
      workspaceDao.moveFolderToTrash(folderId)
    }

  suspend fun restoreFolderFromTrash(folderId: Long) =
    withContext(ioDispatcher) {
      workspaceDao.restoreFolderFromTrash(folderId)
    }

  suspend fun deleteFolderPermanently(folderId: Long) =
    withContext(ioDispatcher) {
      workspaceDao.detachFilesFromFolder(folderId)
      workspaceDao.deleteFolderPermanently(folderId)
    }

  suspend fun createFile(
    folderId: Long?,
    rawName: String,
    language: CodeLanguage,
    initialContent: String? = null,
  ): CodeFileEntity =
    withContext(ioDispatcher) {
      val content = initialContent ?: defaultTemplate(language)
      createFileInternal(folderId, rawName, language, content)
    }

  private suspend fun createFileInternal(
    folderId: Long?,
    rawName: String,
    language: CodeLanguage,
    initialContent: String,
  ): CodeFileEntity {
    val sanitizedBase =
      rawName.trim()
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .ifEmpty { "script" }
    val normalizedName =
      if (sanitizedBase.endsWith(".${language.extension}", ignoreCase = true)) {
        sanitizedBase
      } else {
        "$sanitizedBase.${language.extension}"
      }
    val uniqueRelativePath = "${UUID.randomUUID()}_$normalizedName"
    val targetFile = File(workspaceRoot, uniqueRelativePath)
    targetFile.writeText(initialContent, Charsets.UTF_8)

    val now = System.currentTimeMillis()
    val entity =
      CodeFileEntity(
        folderId = folderId,
        name = normalizedName,
        language = language.name,
        relativePath = uniqueRelativePath,
        createdAt = now,
        updatedAt = now,
      )
    val id = workspaceDao.insertFile(entity)
    return entity.copy(id = id)
  }

  suspend fun readContent(file: CodeFileEntity): String =
    withContext(ioDispatcher) {
      val diskFile = File(workspaceRoot, file.relativePath)
      if (diskFile.exists()) {
        diskFile.readText(Charsets.UTF_8)
      } else {
        ""
      }
    }

  suspend fun saveContent(file: CodeFileEntity, content: String): CodeFileEntity =
    withContext(ioDispatcher) {
      val diskFile = File(workspaceRoot, file.relativePath)
      diskFile.parentFile?.mkdirs()
      diskFile.writeText(content, Charsets.UTF_8)
      val updated = file.copy(updatedAt = System.currentTimeMillis())
      workspaceDao.updateFile(updated)
      updated
    }

  suspend fun moveToTrash(fileId: Long) =
    withContext(ioDispatcher) {
      workspaceDao.moveFileToTrash(fileId)
    }

  suspend fun restoreFromTrash(fileId: Long) =
    withContext(ioDispatcher) {
      workspaceDao.restoreFileFromTrash(fileId)
    }

  suspend fun deletePermanently(file: CodeFileEntity) =
    withContext(ioDispatcher) {
      val diskFile = File(workspaceRoot, file.relativePath)
      if (diskFile.exists()) diskFile.delete()
      workspaceDao.deleteFilePermanently(file.id)
    }

  suspend fun emptyTrash() =
    withContext(ioDispatcher) {
      workspaceDao.getTrashedFilesSnapshot().forEach { file ->
        val diskFile = File(workspaceRoot, file.relativePath)
        if (diskFile.exists()) diskFile.delete()
      }
      workspaceDao.emptyTrashedFiles()
      workspaceDao.emptyTrashedFolders()
    }

  private fun defaultTemplate(language: CodeLanguage): String =
    when (language) {
      CodeLanguage.PYTHON -> "print(\"Bonjour!\")\n"
      CodeLanguage.C ->
        """
        #include <stdio.h>

        int main(void) {
            printf("Bonjour!\n");
            return 0;
        }
        """.trimIndent() + "\n"
    }
}
