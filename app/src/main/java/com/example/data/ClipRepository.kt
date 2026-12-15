package com.example.data

import android.content.Context
import com.example.data.local.GeneratedClipDao
import com.example.data.local.GeneratedClipEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class ClipRepository(
    context: Context,
    private val dao: GeneratedClipDao
) {
    val audioOutputDir: File = File(context.applicationContext.filesDir, "generated_audio")

    val allClips: Flow<List<GeneratedClipEntity>> = dao.observeAllClips()

    suspend fun saveClip(clip: GeneratedClipEntity): GeneratedClipEntity = withContext(Dispatchers.IO) {
        val insertedId = dao.insertClip(clip)
        clip.copy(id = insertedId)
    }

    suspend fun toggleFavorite(clipId: Long, currentFavorite: Boolean) {
        dao.setFavorite(clipId, !currentFavorite)
    }

    suspend fun renameClip(clipId: Long, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) {
            dao.renameClip(clipId, trimmed)
        }
    }

    suspend fun deleteClip(clip: GeneratedClipEntity) = withContext(Dispatchers.IO) {
        dao.deleteClipById(clip.id)
        try {
            val file = File(clip.filePath)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
        }
    }
}
