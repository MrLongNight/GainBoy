package io.github.mrlongnight.gainboy.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [WaveformCacheEntity::class, LoudnessCacheEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AudioAnalysisDatabase : RoomDatabase() {
    abstract fun audioAnalysisDao(): AudioAnalysisDao

    companion object {
        private const val DATABASE_NAME = "gainboy-audio-analysis.db"

        @Volatile
        private var instance: AudioAnalysisDatabase? = null

        fun get(context: Context): AudioAnalysisDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AudioAnalysisDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
