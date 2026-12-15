package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GeneratedClipDao {
    @Query("SELECT * FROM generated_clips ORDER BY createdAtMillis DESC")
    fun observeAllClips(): Flow<List<GeneratedClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: GeneratedClipEntity): Long

    @Query("UPDATE generated_clips SET isFavorite = :favorite WHERE id = :clipId")
    suspend fun setFavorite(clipId: Long, favorite: Boolean)

    @Query("UPDATE generated_clips SET title = :newTitle WHERE id = :clipId")
    suspend fun renameClip(clipId: Long, newTitle: String)

    @Query("DELETE FROM generated_clips WHERE id = :clipId")
    suspend fun deleteClipById(clipId: Long)
}
