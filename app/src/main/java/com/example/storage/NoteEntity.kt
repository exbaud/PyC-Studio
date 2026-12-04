package com.example.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val markdownContent: String,
  val tagsCsv: String = "",
  val linkedFileId: Long? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val isTrashed: Boolean = false,
  val trashedAt: Long? = null,
) {
  val tags: List<String>
    get() =
      tagsCsv
        .split(',')
        .map { it.trim().removePrefix("#").lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
}
