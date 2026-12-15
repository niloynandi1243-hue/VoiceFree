package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

sealed interface DownloadResult {
    data class SavedToDownloads(val displayPath: String) : DownloadResult
    data class RequiresSafPicker(val suggestedFileName: String, val mimeType: String) : DownloadResult
    data class Failed(val message: String) : DownloadResult
}

object AudioStorageExporter {

    fun buildSafeFileName(title: String, sourceFile: File): String {
        val ext = sourceFile.extension.ifBlank { "wav" }
        val sanitized = title
            .replace(Regex("[\\\\/:*?\"<>|\\n\\r]+"), "_")
            .trim()
            .trim('_')
            .take(48)
            .ifBlank { "VoiceCraft_Audio" }
        val suffix = (System.currentTimeMillis() % 10000L).toString().padStart(4, '0')
        return "${sanitized}_$suffix.$ext"
    }

    fun resolveMimeType(sourceFile: File): String =
        if (sourceFile.extension.equals("mp3", ignoreCase = true)) "audio/mpeg" else "audio/wav"

    suspend fun saveClipToPhoneStorage(
        context: Context,
        sourceFile: File,
        title: String
    ): DownloadResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return@withContext DownloadResult.Failed("Audio file not found on device.")
        }

        val fileName = buildSafeFileName(title, sourceFile)
        val mimeType = resolveMimeType(sourceFile)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext DownloadResult.RequiresSafPicker(fileName, mimeType)
        }

        val resolver = context.contentResolver
        val relativeDir = "${Environment.DIRECTORY_DOWNLOADS}/VoiceCraft"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativeDir)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        var insertedUri: Uri? = null
        try {
            insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext DownloadResult.Failed("Could not create file in Downloads.")

            resolver.openOutputStream(insertedUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext DownloadResult.Failed("Unable to write audio file to storage.")

            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(insertedUri, publishValues, null, null)

            DownloadResult.SavedToDownloads("Downloads/VoiceCraft/$fileName")
        } catch (e: Exception) {
            insertedUri?.let { uri ->
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
            }
            DownloadResult.Failed(e.localizedMessage ?: "Failed to save audio to Downloads.")
        }
    }

    suspend fun writeToDocumentUri(
        context: Context,
        sourceFile: File,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) {
                error("Source audio file no longer exists.")
            }
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: error("Could not open selected storage location.")
            Unit
        }
    }
}
