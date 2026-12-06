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
        persistAndVerify(
            LoudnessCacheEntity(
                uri = uri.toString(),
                sourceFingerprint = fingerprint.cacheKey(),
                analyzable = true,
                errorMessage = null,
                loudnessApplicable = result.loudnessApplicable,
                integratedLufs = result.integratedLufs,
                maxPeakDbfs = result.maxPeakDbfs,
                durationMs = result.durationMs,
                samplesAnalyzed = result.samplesAnalyzed,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveFailure(uri: Uri, fingerprint: AudioSourceFingerprint, reason: String) {
        persistAndVerify(
            LoudnessCacheEntity(
                uri = uri.toString(),
                sourceFingerprint = fingerprint.cacheKey(),
                analyzable = false,
                errorMessage = reason.take(MAX_ERROR_LENGTH),
                loudnessApplicable = false,
                integratedLufs = null,
                maxPeakDbfs = null,
                durationMs = null,
                samplesAnalyzed = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    private suspend fun persistAndVerify(entry: LoudnessCacheEntity) {
        dao.putLoudness(entry)
        check(dao.getLoudness(entry.uri) == entry) {
            "Room loudness cache read-back verification failed"
        }
    }

    fun resultFrom(entry: LoudnessCacheEntity): SetAnalysisResult? {
        if (!entry.analyzable) return null
        val maxPeakDbfs = entry.maxPeakDbfs ?: return null
        val durationMs = entry.durationMs ?: return null
        val samplesAnalyzed = entry.samplesAnalyzed ?: return null
        val integratedLufs = entry.integratedLufs
        if (entry.loudnessApplicable && integratedLufs == null) return null
        return SetAnalysisResult(
            integratedLufs = integratedLufs,
            maxPeakDbfs = maxPeakDbfs,
            durationMs = durationMs,
            samplesAnalyzed = samplesAnalyzed,
            loudnessApplicable = entry.loudnessApplicable
        )
    }

    private companion object {
        const val MAX_ERROR_LENGTH = 256
    }
}
