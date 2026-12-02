package io.github.mrlongnight.gainboy.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WaveformCacheEntity::class, LoudnessCacheEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AudioAnalysisDatabase : RoomDatabase() {
    abstract fun audioAnalysisDao(): AudioAnalysisDao

    companion object {
        private const val DATABASE_NAME = "gainboy-audio-analysis.db"
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE waveform_cache ADD COLUMN requestedBars INTEGER NOT NULL DEFAULT 144"
                )
            }
        }

        @Volatile
        private var instance: AudioAnalysisDatabase? = null

        fun get(context: Context): AudioAnalysisDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AudioAnalysisDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
