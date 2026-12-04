package com.example.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class CodeLanguage(val extension: String) {
  PYTHON("py"),
  C("c");

  companion object {
    fun fromName(raw: String?): CodeLanguage =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PYTHON
  }
}

@Entity(tableName = "project_folders")
data class ProjectFolderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val createdAt: Long = System.currentTimeMillis(),
  val isTrashed: Boolean = false,
  val trashedAt: Long? = null,
)

@Entity(tableName = "code_files")
data class CodeFileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val folderId: Long? = null,
  val name: String,
  val language: String,
  val relativePath: String,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val isTrashed: Boolean = false,
  val trashedAt: Long? = null,
) {
  val codeLanguage: CodeLanguage
    get() = CodeLanguage.fromName(language)
}
