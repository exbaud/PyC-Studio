package com.example.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [ThemeCacheEntity::class, ProjectFolderEntity::class, CodeFileEntity::class, NoteEntity::class],
  version = 3,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun themeCacheDao(): ThemeCacheDao

  abstract fun workspaceDao(): WorkspaceDao

  abstract fun noteDao(): NoteDao

  companion object {
    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `project_folders` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `isTrashed` INTEGER NOT NULL,
              `trashedAt` INTEGER
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `code_files` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `folderId` INTEGER,
              `name` TEXT NOT NULL,
              `language` TEXT NOT NULL,
              `relativePath` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isTrashed` INTEGER NOT NULL,
              `trashedAt` INTEGER
            )
            """.trimIndent(),
          )
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `notes` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `title` TEXT NOT NULL,
              `markdownContent` TEXT NOT NULL,
              `tagsCsv` TEXT NOT NULL,
              `linkedFileId` INTEGER,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `isTrashed` INTEGER NOT NULL,
              `trashedAt` INTEGER
            )
            """.trimIndent(),
          )
        }
      }

    @Volatile private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
              context.applicationContext,
              AppDatabase::class.java,
              "pyc_studio.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
        }
  }
}
