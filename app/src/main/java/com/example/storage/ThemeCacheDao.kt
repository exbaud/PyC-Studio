package com.example.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ThemeCacheDao {
  @Query("SELECT * FROM theme_cache WHERE themeId = :themeId LIMIT 1")
  suspend fun getById(themeId: String): ThemeCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ThemeCacheEntity)

  @Query("DELETE FROM theme_cache")
  suspend fun clearAll()
}
