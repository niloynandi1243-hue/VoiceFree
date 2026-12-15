package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [GeneratedClipEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VoiceCraftDatabase : RoomDatabase() {
    abstract fun generatedClipDao(): GeneratedClipDao

    companion object {
        @Volatile
        private var instance: VoiceCraftDatabase? = null

        fun getInstance(context: Context): VoiceCraftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoiceCraftDatabase::class.java,
                    "voicecraft_local.db"
                ).build().also { instance = it }
            }
        }
    }
}
