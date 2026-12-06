package io.github.mrlongnight.gainboy.dsp

/** Sparse PCM16 hot-path timings; only one frame in each 4096-frame interval is sampled. */
internal class PcmAccumulationProfiler(
    private val sampleIntervalFrames: Long = DEFAULT_SAMPLE_INTERVAL_FRAMES
) {
    private var nextSampleFrame = 0L
    private var sampledFrames = 0L
    private var filterNanos = 0L
    private var energyNanos = 0L

    init {
        require(sampleIntervalFrames > 0L)
    }

    fun shouldSample(frameIndex: Long): Boolean {
        if (frameIndex < nextSampleFrame) return false
        nextSampleFrame = frameIndex + sampleIntervalFrames
        sampledFrames++
        return true
    }

    fun recordFilter(elapsedNanos: Long) {
        filterNanos += elapsedNanos.coerceAtLeast(0L)
    }

    fun recordEnergy(elapsedNanos: Long) {
        energyNanos += elapsedNanos.coerceAtLeast(0L)
    }

    fun snapshot() = PcmAccumulationProfileSnapshot(
        sampledFrames = sampledFrames,
        filterNanos = filterNanos,
        energyNanos = energyNanos
    )

    private companion object {
        const val DEFAULT_SAMPLE_INTERVAL_FRAMES = 4_096L
    }
}

internal data class PcmAccumulationProfileSnapshot(
    val sampledFrames: Long,
    val filterNanos: Long,
    val energyNanos: Long
)
