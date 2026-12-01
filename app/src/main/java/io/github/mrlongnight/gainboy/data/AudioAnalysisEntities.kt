package io.github.mrlongnight.gainboy.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "waveform_cache")
data class WaveformCacheEntity(
    @PrimaryKey val uri: String,
    val sourceFingerprint: String,
    @ColumnInfo(defaultValue = "144") val requestedBars: Int,
    val barCount: Int,
    val peakData: ByteArray,
    val updatedAtMillis: Long
)

@Entity(tableName = "loudness_cache")
data class LoudnessCacheEntity(
    @PrimaryKey val uri: String,
    val sourceFingerprint: String,
    val analyzable: Boolean,
    val errorMessage: String?,
    val estimatedLufs: Float?,
    val rmsDbfs: Float?,
    val peakDbfs: Float?,
    val headroomDb: Float?,
    val recommendedTrimDb: Float?,
    val samplesAnalyzed: Long?,
    val windowsAnalyzed: Int?,
    val sampledSeconds: Float?,
    val updatedAtMillis: Long
)

@Dao
interface AudioAnalysisDao {
    @Query("SELECT * FROM waveform_cache WHERE uri = :uri LIMIT 1")
    suspend fun getWaveform(uri: String): WaveformCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWaveform(entry: WaveformCacheEntity)

    @Query("SELECT * FROM loudness_cache WHERE uri = :uri LIMIT 1")
    suspend fun getLoudness(uri: String): LoudnessCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLoudness(entry: LoudnessCacheEntity)
}
