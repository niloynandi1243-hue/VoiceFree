package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "generated_clips")
data class GeneratedClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val scriptText: String,
    val voiceId: String,
    val voiceDisplayName: String,
    val engineType: String,
    val styleLabel: String,
    val languageLabel: String,
    val filePath: String,
    val durationMs: Long,
    val waveformCsv: String,
    val isFavorite: Boolean = false,
    val isMultiSpeaker: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
