package com.example.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
  @Query("SELECT * FROM project_folders WHERE isTrashed = 0 ORDER BY name ASC")
  fun observeActiveFolders(): Flow<List<ProjectFolderEntity>>

  @Query("SELECT * FROM project_folders WHERE isTrashed = 1 ORDER BY trashedAt DESC")
  fun observeTrashedFolders(): Flow<List<ProjectFolderEntity>>

  @Query("SELECT * FROM code_files WHERE isTrashed = 0 ORDER BY updatedAt DESC")
  fun observeActiveFiles(): Flow<List<CodeFileEntity>>

  @Query("SELECT * FROM code_files WHERE isTrashed = 1 ORDER BY trashedAt DESC")
  fun observeTrashedFiles(): Flow<List<CodeFileEntity>>

  @Query("SELECT COUNT(*) FROM code_files")
  suspend fun countAllFiles(): Int

  @Query("SELECT * FROM code_files WHERE id = :id LIMIT 1")
  suspend fun getFileById(id: Long): CodeFileEntity?

  @Query("SELECT * FROM code_files WHERE isTrashed = 1")
  suspend fun getTrashedFilesSnapshot(): List<CodeFileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFolder(folder: ProjectFolderEntity): Long

  @Query("UPDATE project_folders SET name = :newName WHERE id = :folderId")
  suspend fun renameFolder(folderId: Long, newName: String)

  @Query("UPDATE code_files SET folderId = NULL WHERE folderId = :folderId")
  suspend fun detachFilesFromFolder(folderId: Long)

  @Query("UPDATE project_folders SET isTrashed = 1, trashedAt = :timestamp WHERE id = :folderId")
  suspend fun moveFolderToTrash(folderId: Long, timestamp: Long = System.currentTimeMillis())

  @Query("UPDATE project_folders SET isTrashed = 0, trashedAt = NULL WHERE id = :folderId")
  suspend fun restoreFolderFromTrash(folderId: Long)

  @Query("DELETE FROM project_folders WHERE id = :folderId")
  suspend fun deleteFolderPermanently(folderId: Long)

  @Query("DELETE FROM project_folders WHERE isTrashed = 1")
  suspend fun emptyTrashedFolders()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFile(file: CodeFileEntity): Long

  @Update
  suspend fun updateFile(file: CodeFileEntity)

  @Query("UPDATE code_files SET isTrashed = 1, trashedAt = :timestamp WHERE id = :fileId")
  suspend fun moveFileToTrash(fileId: Long, timestamp: Long = System.currentTimeMillis())

  @Query("UPDATE code_files SET isTrashed = 0, trashedAt = NULL WHERE id = :fileId")
  suspend fun restoreFileFromTrash(fileId: Long)

  @Query("DELETE FROM code_files WHERE id = :fileId")
  suspend fun deleteFilePermanently(fileId: Long)

  @Query("DELETE FROM code_files WHERE isTrashed = 1")
  suspend fun emptyTrashedFiles()
}
