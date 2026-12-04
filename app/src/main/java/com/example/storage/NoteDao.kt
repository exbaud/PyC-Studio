package com.example.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
  @Query("SELECT * FROM notes WHERE isTrashed = 0 ORDER BY updatedAt DESC")
  fun observeActiveNotes(): Flow<List<NoteEntity>>

  @Query("SELECT * FROM notes WHERE isTrashed = 1 ORDER BY trashedAt DESC")
  fun observeTrashedNotes(): Flow<List<NoteEntity>>

  @Query("SELECT COUNT(*) FROM notes")
  suspend fun countAllNotes(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNote(note: NoteEntity): Long

  @Update
  suspend fun updateNote(note: NoteEntity)

  @Query("UPDATE notes SET isTrashed = 1, trashedAt = :timestamp WHERE id = :noteId")
  suspend fun moveNoteToTrash(noteId: Long, timestamp: Long = System.currentTimeMillis())

  @Query("UPDATE notes SET isTrashed = 0, trashedAt = NULL WHERE id = :noteId")
  suspend fun restoreNoteFromTrash(noteId: Long)

  @Query("DELETE FROM notes WHERE id = :noteId")
  suspend fun deleteNotePermanently(noteId: Long)

  @Query("DELETE FROM notes WHERE isTrashed = 1")
  suspend fun emptyTrashedNotes()
}
