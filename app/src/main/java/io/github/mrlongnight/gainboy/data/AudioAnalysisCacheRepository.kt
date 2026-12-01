package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult

/** Room-backed persistence for waveform peaks and set loudness measurements. */
internal class AudioAnalysisCacheRepository(context: Context) {
    private val dao = AudioAnalysisDatabase.get(context).audioAnalysisDao()

    suspend fun waveform(
        uri: Uri,
        fingerprint: AudioSourceFingerprint?,
        requestedBars: Int
    ): List<Float>? {
        if (fingerprint == null) return null
        val cached = dao.getWaveform(uri.toString()) ?: return null
        if (cached.sourceFingerprint != fingerprint.cacheKey() || cached.requestedBars != requestedBars) return null
        return WaveformPeakCodec.decode(cached.peakData, cached.barCount)
    }

    suspend fun saveWaveform(
        uri: Uri,
        fingerprint: AudioSourceFingerprint,
        requestedBars: Int,
        peaks: List<Float>
    ) {
        dao.putWaveform(
            WaveformCacheEntity(
                uri = uri.toString(),
                sourceFingerprint = fingerprint.cacheKey(),
                requestedBars = requestedBars,
                barCount = peaks.size,
                peakData = WaveformPeakCodec.encode(peaks),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun loudnessEntry(uri: Uri): LoudnessCacheEntity? = dao.getLoudness(uri.toString())

    suspend fun loudness(
        uri: Uri,
        fingerprint: AudioSourceFingerprint?
    ): LoudnessCacheEntity? {
        if (fingerprint == null) return null
        return dao.getLoudness(uri.toString())
            ?.takeIf { it.sourceFingerprint == fingerprint.cacheKey() }
    }

    suspend fun saveLoudness(uri: Uri, fingerprint: AudioSourceFingerprint, result: SetAnalysisResult) {
        dao.putLoudness(
            LoudnessCacheEntity(
                uri = uri.toString(),
                sourceFingerprint = fingerprint.cacheKey(),
                analyzable = true,
                errorMessage = null,
                estimatedLufs = result.estimatedLufs,
                rmsDbfs = result.rmsDbfs,
                peakDbfs = result.peakDbfs,
                headroomDb = result.headroomDb,
                recommendedTrimDb = result.recommendedTrimDb,
                samplesAnalyzed = result.samplesAnalyzed,
                windowsAnalyzed = result.windowsAnalyzed,
                sampledSeconds = result.sampledSeconds,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveFailure(uri: Uri, fingerprint: AudioSourceFingerprint, reason: String) {
        dao.putLoudness(
            LoudnessCacheEntity(
                uri = uri.toString(),
                sourceFingerprint = fingerprint.cacheKey(),
                analyzable = false,
                errorMessage = reason.take(MAX_ERROR_LENGTH),
                estimatedLufs = null,
                rmsDbfs = null,
                peakDbfs = null,
                headroomDb = null,
                recommendedTrimDb = null,
                samplesAnalyzed = null,
                windowsAnalyzed = null,
                sampledSeconds = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    fun resultFrom(entry: LoudnessCacheEntity): SetAnalysisResult? {
        if (!entry.analyzable) return null
        return SetAnalysisResult(
            estimatedLufs = entry.estimatedLufs ?: return null,
            rmsDbfs = entry.rmsDbfs ?: return null,
            peakDbfs = entry.peakDbfs ?: return null,
            headroomDb = entry.headroomDb ?: return null,
            recommendedTrimDb = entry.recommendedTrimDb ?: return null,
            samplesAnalyzed = entry.samplesAnalyzed ?: return null,
            windowsAnalyzed = entry.windowsAnalyzed ?: return null,
            sampledSeconds = entry.sampledSeconds ?: return null
        )
    }

    private companion object {
        const val MAX_ERROR_LENGTH = 256
    }
}
