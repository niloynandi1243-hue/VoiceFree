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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface DownloadResult {
    data class SavedToDownloads(val displayPath: String, val savedUri: Uri? = null) : DownloadResult
    data class RequiresSafPicker(val suggestedFileName: String, val mimeType: String) : DownloadResult
    data class Failed(val message: String) : DownloadResult
}

object AudioStorageExporter {

    fun buildSafeFileName(title: String, sourceFile: File): String {
        val ext = sourceFile.extension.ifBlank { "wav" }
        val asciiSlug = title
            .replace(Regex("[^A-Za-z0-9_\\- ]+"), " ")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(28)
            .trim('_')
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return if (asciiSlug.length >= 3) {
            "VoiceCraft_${asciiSlug}_$stamp.$ext"
        } else {
            "VoiceCraft_Audio_$stamp.$ext"
        }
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

        // Tier 1: MediaStore.Downloads (Downloads/VoiceCraft)
        writeViaMediaStore(
            context = context,
            sourceFile = sourceFile,
            collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            relativePath = "${Environment.DIRECTORY_DOWNLOADS}/VoiceCraft",
            fileName = fileName,
            mimeType = mimeType,
            displayPrefix = "Downloads/VoiceCraft"
        )?.let { return@withContext it }

        // Tier 2: MediaStore.Audio.Media (Music/VoiceCraft) for OEM ROMs that restrict Downloads MIME types
        writeViaMediaStore(
            context = context,
            sourceFile = sourceFile,
            collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            relativePath = "${Environment.DIRECTORY_MUSIC}/VoiceCraft",
            fileName = fileName,
            mimeType = mimeType,
            displayPrefix = "Music/VoiceCraft"
        )?.let { return@withContext it }

        // Tier 3: Fall back to Android system "Save As" file picker so user can save anywhere
        DownloadResult.RequiresSafPicker(fileName, mimeType)
    }

    private fun writeViaMediaStore(
        context: Context,
        sourceFile: File,
        collection: Uri,
        relativePath: String,
        fileName: String,
        mimeType: String,
        displayPrefix: String
    ): DownloadResult.SavedToDownloads? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        var insertedUri: Uri? = null
        return try {
            insertedUri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(insertedUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: run {
                resolver.delete(insertedUri, null, null)
                return null
            }

            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(insertedUri, publishValues, null, null)
            DownloadResult.SavedToDownloads("$displayPrefix/$fileName", insertedUri)
        } catch (_: Exception) {
            insertedUri?.let { uri ->
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
            }
            null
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
